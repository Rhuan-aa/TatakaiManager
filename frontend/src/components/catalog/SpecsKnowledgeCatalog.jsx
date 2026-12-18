import { useEffect, useMemo, useState } from 'react';
import { listKnowledge, listSpecs } from '../../api/catalog';
import { parseApiError } from '../../api/parseApiError';
import { useToast } from '../../contexts/ToastContext';
import { RARITY, rarityTagStyle } from '../ui/rarity';
import RichText from '../ui/RichText';

export const LEVEL_LABEL = { BASIC: 'Básico', INTERMEDIATE: 'Intermediário', ADVANCED: 'Avançado', EXPERT: 'Especialista' };
const BONUS = { BASIC: '+1', INTERMEDIATE: '+2', ADVANCED: '+3', EXPERT: '+4' };

function Effects({ effects }) {
  return (effects ?? []).map((e, i) => (
    <div key={i} className="flex flex-col gap-1">
      {e.name && <strong className="panel-title">{e.name}</strong>}
      <RichText text={e.text} />
    </div>
  ));
}

function SpecCard({ s }) {
  return (
    <details className="bubble p-2 text-sm">
      <summary className="flex cursor-pointer flex-wrap items-center gap-2">
        <strong className="panel-title">{s.name}</strong>
        <span className="tag" style={rarityTagStyle(s.rarity)}>{RARITY[s.rarity]?.label ?? s.rarity}</span>
        {s.type && <span className="tag">{s.type}</span>}
      </summary>
      <div className="mt-2 flex flex-col gap-2">
        {s.description && <RichText text={s.description} />}
        <Effects effects={s.effects} />
        {s.requirements && <p className="hint"><strong>Requisitos:</strong> {s.requirements}</p>}
        {s.evolvesTo?.length > 0 && <p className="hint"><strong>Evolui para:</strong> {s.evolvesTo.join(', ')}</p>}
      </div>
    </details>
  );
}

function KnowledgeCard({ k }) {
  return (
    <details className="bubble p-2 text-sm">
      <summary className="flex cursor-pointer flex-wrap items-center gap-2">
        <strong className="panel-title">{k.name}</strong>
        {k.restricted && <span className="tag-accent tag" title="Conhecimento Restrito">Restrito</span>}
      </summary>
      <div className="mt-2 flex flex-col gap-2">
        {k.description && <RichText text={k.description} />}
        {Object.entries(LEVEL_LABEL).map(([lv, label]) => k.levels?.[lv] && (
          <div key={lv}><span className="label">{label} ({BONUS[lv]})</span><RichText text={k.levels[lv]} /></div>
        ))}
        {k.applications?.length > 0 && <span className="label">Aplicações</span>}
        {k.applications?.map((a) => (
          <div key={a.name}>
            <strong>{a.name}</strong>{' '}
            <span className="tag">{LEVEL_LABEL[a.level] ?? '—'}{a.scope ? ` · ${a.scope}` : ''}</span>
            <RichText text={a.text} />
          </div>
        ))}
        {k.system && <RichText text={k.system} />}
        {k.jobs && <p className="hint"><strong>Profissões:</strong> {k.jobs}</p>}
        {k.sources && <p className="hint"><strong>Fontes:</strong> {k.sources}</p>}
      </div>
    </details>
  );
}

/** Catálogo (leitura) de Specs ou Conhecimentos. `kind` = 'spec' | 'knowledge'. */
export default function SpecsKnowledgeCatalog({ kind }) {
  const toast = useToast();
  const [rows, setRows] = useState(null);
  const [q, setQ] = useState('');
  const [group, setGroup] = useState('');
  const spec = kind === 'spec';

  useEffect(() => {
    let active = true;
    (spec ? listSpecs() : listKnowledge()).then((d) => active && setRows(d))
      .catch((e) => toast(parseApiError(e).message, 'error'));
    return () => { active = false; };
  }, [spec, toast]);

  const groups = useMemo(() => [...new Set((rows ?? []).map((r) => (spec ? r.rarity : r.area)))], [rows, spec]);
  const shown = (rows ?? []).filter((r) => (!group || (spec ? r.rarity : r.area) === group)
    && r.name.toLowerCase().includes(q.trim().toLowerCase()));

  if (!rows) return <div className="skeleton h-40 w-full" />;
  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-wrap gap-2">
        <input className="field !mt-0 !w-auto" placeholder="Buscar pelo nome" aria-label="Buscar" value={q}
          onChange={(e) => setQ(e.target.value)} />
        <select className="field !mt-0 !w-auto" aria-label={spec ? 'Raridade' : 'Área'} value={group}
          onChange={(e) => setGroup(e.target.value)}>
          <option value="">{spec ? 'Todas as raridades' : 'Todas as áreas'}</option>
          {groups.map((g) => <option key={g} value={g}>{spec ? RARITY[g]?.label ?? g : g}</option>)}
        </select>
        <span className="caption self-center">{shown.length} de {rows.length}</span>
      </div>
      <div className="flex flex-col gap-2">
        {shown.map((r) => (spec ? <SpecCard key={r.key} s={r} /> : <KnowledgeCard key={r.key} k={r} />))}
      </div>
    </div>
  );
}
