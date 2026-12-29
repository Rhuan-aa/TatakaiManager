import { useEffect, useState } from 'react';
import { listKnowledge, listSpecs } from '../../api/catalog';
import { gmAdjust } from '../../api/characterSheets';
import { parseApiError } from '../../api/parseApiError';
import { useToast } from '../../contexts/ToastContext';
import { AreaOptions, RarityOptions } from '../ui/GroupedOptions';
import { RARITY, compareTraits, rarityTagStyle } from '../ui/rarity';
import RichText from '../ui/RichText';
import DetailCard from '../ui/DetailCard';
import { KnowledgeDetail } from '../catalog/SpecsKnowledgeCatalog';

const LEVELS = ['Sem nível (estudando)', 'Básico', 'Intermediário', 'Avançado', 'Especialista'];

/** Cabeçalho de grupo das listas (mesmo traço colorido dos seletores de traço). */
function GroupHead({ label, color }) {
  return <div className="label pb-1" style={color ? { color, borderBottom: `3px solid ${color}` } : { borderBottom: '3px solid var(--line)' }}>{label}</div>;
}

/** Lista agrupada por raridade (da mais baixa para a mais alta); `render(item)` devolve o <li>. */
export function RarityGroups({ items, render }) {
  const sorted = [...items].sort(compareTraits);
  const groups = [];
  sorted.forEach((t) => {
    const last = groups[groups.length - 1];
    if (last && last.rarity === t.rarity) last.list.push(t); else groups.push({ rarity: t.rarity, list: [t] });
  });
  return (
    <div className="flex flex-col gap-3">
      {groups.map((g) => (
        <div key={g.rarity ?? 'x'} className="flex flex-col gap-2">
          <GroupHead label={RARITY[g.rarity]?.label ?? 'Sem raridade'} color={RARITY[g.rarity]?.color} />
          <ul className="sheet-traits">{g.list.map(render)}</ul>
        </div>
      ))}
    </div>
  );
}

/** Uma Spec da ficha: nome, raridade e o efeito do catálogo (a ficha guarda só nome/descrição). */
export function SpecItem({ t, specs, canRemove, onRemove, ed }) {
  const def = specs?.find((s) => s.name === t.name);
  const removed = ed?.draft.remove.includes(t.id);
  const text = def?.description ?? t.description;
  return (
    <li className={`flex items-stretch gap-2${removed ? ' edit-changed' : ''}`}>
      <DetailCard title={t.name} color={RARITY[t.rarity]?.color} preview={text} className={removed ? 'edit-removed' : ''}
        tags={<>
          <span className="tag" style={rarityTagStyle(t.rarity)}>{RARITY[t.rarity]?.label ?? t.rarity}</span>
          {def?.type && <span className="tag">{def.type}</span>}
        </>}
        actions={canRemove ? (close) => <button type="button" className="btn-ghost" onClick={() => { close(); onRemove(t); }}>Remover Spec</button> : undefined}>
        <div className="flex flex-col gap-2">
          {text && <RichText text={text} />}
          {def?.effects?.map((e, i) => (
            <div key={i}>{e.name && <strong className="panel-title">{e.name}</strong>}<RichText text={e.text} /></div>
          ))}
          {def?.requirements && <p className="hint"><strong>Requisitos:</strong> {def.requirements}</p>}
          {def?.evolvesTo?.length > 0 && <p className="hint"><strong>Evolui para:</strong> {def.evolvesTo.join(', ')}</p>}
        </div>
      </DetailCard>
      {ed && !ed.readOnly && (
        <button type="button" className="btn-ghost shrink-0" onClick={() => ed.toggleRemove(t.id)}>
          {removed ? 'Manter' : 'Remover'}
        </button>
      )}
      {removed && ed.readOnly && <span className="tag-accent tag shrink-0 self-start m-1">será removida</span>}
    </li>
  );
}

/** Carrega os catálogos uma vez por montagem. */
export function useRefCatalogs(campaignId) {
  const [data, setData] = useState({ specs: null, knowledge: null });
  useEffect(() => {
    let active = true;
    Promise.all([listSpecs(campaignId), listKnowledge()]).then(([specs, knowledge]) => active && setData({ specs, knowledge }))
      .catch(() => {});
    return () => { active = false; };
  }, [campaignId]);
  return data;
}

const levelText = (level, bonus) => (level > 0 ? `${LEVELS[level]}${bonus == null ? '' : ` (+${bonus})`}` : 'Estudando');

export function KnowledgeList({ items, defs, canEdit, onSet, onRemove, ed }) {
  if (!items.length) return <p className="text-sm">Nenhum conhecimento.</p>;
  const areas = {};
  items.forEach((k) => { (areas[k.area || 'Sem área'] = areas[k.area || 'Sem área'] ?? []).push(k); });
  return (
    <div className="flex flex-col gap-3">
      {Object.entries(areas).sort(([x], [y]) => x.localeCompare(y, 'pt-BR')).map(([area, list]) => (
        <div key={area} className="flex flex-col gap-2">
          <GroupHead label={area} />
          <ul className="sheet-traits">
            {list.sort((x, y) => x.name.localeCompare(y.name, 'pt-BR')).map((k) => (
              <KnowledgeRow key={k.id} k={k} def={defs?.find((d) => d.key === k.key)} canEdit={canEdit} onSet={onSet} onRemove={onRemove} ed={ed} />
            ))}
          </ul>
        </div>
      ))}
    </div>
  );
}

function KnowledgeRow({ k, def, canEdit, onSet, onRemove, ed }) {
  const asked = ed?.draft.knowledge[k.key];
  const removed = asked && asked.level == null;
  const changed = asked && asked.level !== k.level;
  const shown = asked?.level ?? k.level;
  return (
    <li className={`flex flex-col gap-1${changed ? ' edit-changed p-1' : ''}`}>
      <DetailCard title={k.name} preview={def?.description} className={removed ? 'edit-removed' : ''}
        tags={<>
          <span className="tag">{levelText(k.level, k.bonus)}</span>
          {k.restricted && <span className="tag-accent tag" title="Conhecimento Restrito">Restrito</span>}
        </>}
        extra={k.cost != null && (
          <span className="flex w-full items-center gap-2" title="Pontos de estudo para o próximo nível">
            <span className="meter flex-1" role="meter" aria-label={`Estudo de ${k.name}`} aria-valuenow={k.points} aria-valuemin={0} aria-valuemax={k.cost}>
              <span className="meter-fill" style={{ width: `${Math.min(100, (k.points / k.cost) * 100)}%` }} />
            </span>
            <span className="tag">{k.points}/{k.cost}</span>
          </span>
        )}
        actions={canEdit ? (close) => (
          <>
            <label className="label flex items-center gap-2">Nível
              <select className="field !mt-0 !w-auto" value={k.level} onChange={(e) => onSet(k.key, Number(e.target.value))}>
                {LEVELS.map((l, i) => <option key={l} value={i}>{l}</option>)}
              </select>
            </label>
            <button type="button" className="btn-ghost ml-auto" onClick={() => { close(); onRemove(k); }}>Remover</button>
          </>
        ) : undefined}>
        {def ? <KnowledgeDetail k={def} current={['', 'BASIC', 'INTERMEDIATE', 'ADVANCED', 'EXPERT'][k.level]} />
          : <p>Conhecimento fora do catálogo: não há texto cadastrado.</p>}
      </DetailCard>
      {ed && !ed.readOnly && (
        <div className="flex items-center gap-2">
          <select className="field !mt-0 flex-1" aria-label={`Pedir nível de ${k.name}`} value={removed ? k.level : shown}
            disabled={removed}
            onChange={(e) => (Number(e.target.value) === k.level ? ed.dropKnowledge(k.key) : ed.setKnowledge(k.key, Number(e.target.value), k.name))}>
            {LEVELS.map((l, i) => <option key={l} value={i}>{l}</option>)}
          </select>
          <button type="button" className="btn-ghost shrink-0" onClick={() => (removed ? ed.dropKnowledge(k.key) : ed.setKnowledge(k.key, null, k.name))}>
            {removed ? 'Manter' : 'Remover'}
          </button>
        </div>
      )}
      {changed && ed.readOnly && <span className="tag-accent tag self-start">{removed ? 'será removido' : `pedido: ${levelText(asked.level)}`}</span>}
    </li>
  );
}

/** Conhecimentos novos pedidos (e, no Modo edição, escolha do catálogo). */
export function KnowledgeAdder({ ctl, knowledge, have }) {
  const free = (knowledge ?? []).filter((k) => !have.has(k.key) && !ctl.draft.knowledge[k.key]);
  const added = Object.entries(ctl.draft.knowledge).filter(([key]) => !have.has(key));
  return (
    <div className="flex flex-col gap-2">
      {!ctl.readOnly && (
        <label className="label flex flex-col gap-1">+ Adicionar Conhecimento (pede ao Mestre)
          <select className="field" value="" onChange={(e) => {
            const k = free.find((x) => x.key === e.target.value);
            if (k) ctl.setKnowledge(k.key, 1, k.name);
          }}>
            <option value="">Escolha…</option>
            <AreaOptions items={free} />
          </select>
        </label>
      )}
      {added.map(([key, v]) => {
        const name = knowledge?.find((k) => k.key === key)?.name ?? v.name;
        return (
          <div key={key} className="edit-changed flex flex-wrap items-center gap-2 p-2 text-sm">
            <strong>{name}</strong> <span className="tag-accent tag">novo</span>
            {ctl.readOnly ? <span className="tag">{levelText(v.level)}</span> : (
              <>
                <select className="field !mt-0 !w-auto" aria-label={`Nível de ${name}`} value={v.level}
                  onChange={(e) => ctl.setKnowledge(key, Number(e.target.value), name)}>
                  {LEVELS.map((l, i) => <option key={l} value={i}>{l}</option>)}
                </select>
                <button type="button" className="btn-ghost ml-auto" onClick={() => ctl.dropKnowledge(key)}>Desfazer</button>
              </>
            )}
          </div>
        );
      })}
    </div>
  );
}

/** Mestre: escolhe Spec ou Conhecimento do catálogo e aplica por ajuste da ficha (motivo registrado). */
export function SpecKnowledgeAdder({ sheetId, specs, knowledge, have, onChange, traits }) {
  const toast = useToast();
  const [trait, setTrait] = useState('');
  const [free, setFree] = useState({ kind: 'SPEC', name: '', text: '', level: 1 });
  const [spec, setSpec] = useState('');
  const [know, setKnow] = useState('');
  const [level, setLevel] = useState(1);

  async function apply(body, ok) {
    try {
      onChange?.(await gmAdjust(sheetId, { reason: 'Ajuste do Mestre', ...body }));
      toast(ok, 'success');
    } catch (err) { toast(parseApiError(err).message, 'error'); }
  }
  const freeSpecs = (specs ?? []).filter((s) => !have.specs.has(s.name));
  const freeK = (knowledge ?? []).filter((k) => !have.knowledge.has(k.key));
  function addFree() {
    const base = { field: free.name.trim(), free: true, text: free.text.trim() || null };
    const body = free.kind === 'KNOWLEDGE' ? { action: 'SET_KNOWLEDGE', ...base, value: free.level }
      : { action: free.kind === 'TRAIT' ? 'ADD_TRAIT' : 'ADD_SPEC', ...base };
    apply(body, 'Adicionado').then(() => setFree((f) => ({ ...f, name: '', text: '' })));
  }
  return (
    <div className="flex flex-col gap-3">
    <div className="flex flex-wrap items-end gap-3">
      {traits && (
        <>
          <label className="flex flex-col gap-1 text-xs uppercase">Adicionar traço
            <select className="field" value={trait} onChange={(e) => setTrait(e.target.value)}>
              <option value="">Escolha…</option>
              <RarityOptions items={traits.filter((t) => !have.traitIds?.has(t.id))} />
            </select>
          </label>
          <button type="button" className="btn-secondary" disabled={!trait}
            onClick={() => apply({ action: 'ADD_TRAIT', targetId: trait }, 'Traço adicionado').then(() => setTrait(''))}>Adicionar</button>
        </>
      )}
      <label className="flex flex-col gap-1 text-xs uppercase">Adicionar Spec
        <select className="field" value={spec} onChange={(e) => setSpec(e.target.value)}>
          <option value="">Escolha…</option>
          <RarityOptions items={freeSpecs} value={(s) => s.key} />
        </select>
      </label>
      <button type="button" className="btn-secondary" disabled={!spec}
        onClick={() => apply({ action: 'ADD_SPEC', field: spec }, 'Spec adicionada').then(() => setSpec(''))}>Adicionar</button>
      <label className="flex flex-col gap-1 text-xs uppercase">Conhecimento
        <select className="field" value={know} onChange={(e) => setKnow(e.target.value)}>
          <option value="">Escolha…</option>
          <AreaOptions items={freeK} />
        </select>
      </label>
      <label className="flex flex-col gap-1 text-xs uppercase">Nível
        <select className="field" value={level} onChange={(e) => setLevel(Number(e.target.value))}>
          {LEVELS.map((l, i) => <option key={l} value={i}>{l}</option>)}
        </select>
      </label>
      <button type="button" className="btn-secondary" disabled={!know}
        onClick={() => apply({ action: 'SET_KNOWLEDGE', field: know, value: level }, 'Conhecimento definido').then(() => setKnow(''))}>
        Definir
      </button>
    </div>
    <div className="well flex flex-wrap items-end gap-3">
      <label className="flex flex-col gap-1 text-xs uppercase">Fora do catálogo (texto)
        <select className="field" value={free.kind} onChange={(e) => setFree((f) => ({ ...f, kind: e.target.value }))}>
          <option value="SPEC">Spec</option><option value="TRAIT">Traço</option><option value="KNOWLEDGE">Conhecimento</option>
        </select>
      </label>
      <input className="field" maxLength={100} placeholder="Nome" value={free.name} onChange={(e) => setFree((f) => ({ ...f, name: e.target.value }))} />
      {free.kind === 'KNOWLEDGE' ? (
        <select className="field" value={free.level} onChange={(e) => setFree((f) => ({ ...f, level: Number(e.target.value) }))}>
          {LEVELS.map((l, i) => <option key={l} value={i}>{l}</option>)}
        </select>
      ) : (
        <input className="field min-w-48 flex-1" maxLength={2000} placeholder="Descrição (opcional)" value={free.text}
          onChange={(e) => setFree((f) => ({ ...f, text: e.target.value }))} />
      )}
      <button type="button" className="btn-secondary" disabled={!free.name.trim()} onClick={addFree}>Adicionar em texto</button>
    </div>
    </div>
  );
}
