import { useEffect, useMemo, useState } from 'react';
import { createCustomItem, deleteCustomItem, listKnowledge, listSpecs, updateCustomItem } from '../../api/catalog';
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

/** Spec criada pelo Mestre na campanha: só texto, sem efeito automático. */
function SpecForm({ campaignId, spec, onDone, onCancel }) {
  const toast = useToast();
  const [f, setF] = useState({ name: spec?.name ?? '', rarity: spec?.rarity ?? 'COMMON', description: spec?.description ?? '', effect: spec?.effect ?? '' });
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  async function save(e) {
    e.preventDefault();
    setBusy(true);
    try {
      if (spec) await updateCustomItem(campaignId, spec.id, 'SPEC', f);
      else await createCustomItem(campaignId, 'SPEC', f);
      toast(spec ? 'Spec atualizada.' : 'Spec criada.');
      onDone();
    } catch (err) {
      toast(parseApiError(err).message, 'error');
      setBusy(false);
    }
  }

  return (
    <form className="panel flex flex-col gap-3 p-3" onSubmit={save}>
      <strong className="panel-title">{spec ? 'Editar Spec' : 'Nova Spec'}</strong>
      <div className="grid gap-3 sm:grid-cols-2">
        <label className="label flex flex-col gap-1">Nome<input className="field" required maxLength={100} value={f.name} onChange={set('name')} /></label>
        <label className="label flex flex-col gap-1">Raridade
          <select className="field" value={f.rarity} onChange={set('rarity')}>
            {['GENERIC', 'COMMON', 'RARE', 'EPIC', 'LEGENDARY', 'MYTHIC', 'DIVINE'].map((r) => <option key={r} value={r}>{RARITY[r]?.label ?? r}</option>)}
          </select>
        </label>
      </div>
      <label className="label flex flex-col gap-1">Descrição<textarea className="field" rows={3} maxLength={2000} value={f.description} onChange={set('description')} /></label>
      <label className="label flex flex-col gap-1">Efeito<textarea className="field" rows={3} required maxLength={2000} value={f.effect} onChange={set('effect')} /></label>
      <div className="flex gap-2">
        <button type="submit" className="btn-primary" disabled={busy}>{spec ? 'Salvar' : 'Criar Spec'}</button>
        <button type="button" className="btn-secondary" onClick={onCancel}>Cancelar</button>
      </div>
    </form>
  );
}

function SpecCard({ s, onEdit, onDelete }) {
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
        {s.custom && onEdit && (
          <div className="flex gap-2">
            <button type="button" className="btn-ghost" onClick={() => onEdit(s)}>Editar</button>
            <button type="button" className="btn-ghost" onClick={() => onDelete(s)}>Excluir</button>
          </div>
        )}
      </div>
    </details>
  );
}

/** Texto completo de um Conhecimento; `current` (BASIC…) destaca o nível que a ficha tem. */
export function KnowledgeDetail({ k, current }) {
  return (
    <>
      {k.description && <RichText text={k.description} />}
      {Object.entries(LEVEL_LABEL).map(([lv, label]) => k.levels?.[lv] && (
        <div key={lv} className={current === lv ? 'bubble p-2' : undefined}>
          <span className="label">{label} ({BONUS[lv]})</span>{current === lv && <span className="tag-accent tag ml-2">nível atual</span>}
          <RichText text={k.levels[lv]} />
        </div>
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
    </>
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
        <KnowledgeDetail k={k} />
      </div>
    </details>
  );
}

/** Catálogo (leitura) de Specs ou Conhecimentos. `kind` = 'spec' | 'knowledge'. */
export default function SpecsKnowledgeCatalog({ kind, campaignId, isMaster }) {
  const toast = useToast();
  const [rows, setRows] = useState(null);
  const [q, setQ] = useState('');
  const [group, setGroup] = useState('');
  const spec = kind === 'spec';
  const canCreate = spec && isMaster && !!campaignId;
  const [editing, setEditing] = useState(null); // null fechado, {} nova, Spec em edição
  const [rev, setRev] = useState(0);

  async function remove(s) {
    if (!window.confirm(`Excluir a Spec "${s.name}" do catálogo? Fichas que já a têm ficam com o nome e a descrição, sem o texto do efeito.`)) return;
    try {
      await deleteCustomItem(campaignId, s.id);
      setRev((r) => r + 1);
    } catch (e) {
      toast(parseApiError(e).message, 'error');
    }
  }

  useEffect(() => {
    let active = true;
    (spec ? listSpecs(campaignId) : listKnowledge()).then((d) => active && setRows(d))
      .catch((e) => toast(parseApiError(e).message, 'error'));
    return () => { active = false; };
  }, [spec, campaignId, rev, toast]);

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
        {canCreate && <button type="button" className="btn-primary ml-auto" onClick={() => setEditing({})}>Nova Spec</button>}
      </div>
      {canCreate && editing && <SpecForm key={editing.id ?? 'nova'} campaignId={campaignId} spec={editing.id ? editing : undefined}
        onDone={() => { setEditing(null); setRev((r) => r + 1); }} onCancel={() => setEditing(null)} />}
      <div className="flex flex-col gap-2">
        {shown.map((r) => (spec ? <SpecCard key={r.key} s={r} onEdit={canCreate ? setEditing : null} onDelete={remove} /> : <KnowledgeCard key={r.key} k={r} />))}
      </div>
    </div>
  );
}
