import { useEffect, useState } from 'react';
import { listKnowledge, listSpecs } from '../../api/catalog';
import { gmAdjust } from '../../api/characterSheets';
import { parseApiError } from '../../api/parseApiError';
import { useToast } from '../../contexts/ToastContext';
import { AreaOptions, RarityOptions } from '../ui/GroupedOptions';
import { RARITY, compareTraits, rarityTagStyle } from '../ui/rarity';
import RichText from '../ui/RichText';
import { LEVEL_LABEL } from '../catalog/SpecsKnowledgeCatalog';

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
  return (
    <li className={`${ed ? 'flex items-start gap-2' : ''}${removed ? ' edit-changed' : ''}`}>
      <details className={`bubble min-w-0 flex-1 p-2 text-sm${removed ? ' edit-removed' : ''}`}>
        <summary className="flex cursor-pointer flex-wrap items-center gap-2">
          <strong className="panel-title">{t.name}</strong>
          <span className="tag" style={rarityTagStyle(t.rarity)}>{RARITY[t.rarity]?.label ?? t.rarity}</span>
          {def?.type && <span className="tag">{def.type}</span>}
        </summary>
        <div className="mt-2 flex flex-col gap-2">
          {(def?.description ?? t.description) && <RichText text={def?.description ?? t.description} />}
          {def?.effects?.map((e, i) => (
            <div key={i}>{e.name && <strong className="panel-title">{e.name}</strong>}<RichText text={e.text} /></div>
          ))}
          {def?.requirements && <p className="hint"><strong>Requisitos:</strong> {def.requirements}</p>}
          {def?.evolvesTo?.length > 0 && <p className="hint"><strong>Evolui para:</strong> {def.evolvesTo.join(', ')}</p>}
          {canRemove && <button type="button" className="btn-ghost self-start" onClick={() => onRemove(t)}>Remover Spec</button>}
        </div>
      </details>
      {ed && !ed.readOnly && (
        <button type="button" className="btn-ghost shrink-0" onClick={() => ed.toggleRemove(t.id)}>
          {removed ? 'Manter' : 'Remover'}
        </button>
      )}
      {removed && ed.readOnly && <span className="tag-accent tag shrink-0 m-1">será removida</span>}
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

export function KnowledgeList({ items, canEdit, onSet, onRemove }) {
  if (!items.length) return <p className="text-sm">Nenhum conhecimento.</p>;
  const areas = {};
  items.forEach((k) => { (areas[k.area || 'Sem área'] = areas[k.area || 'Sem área'] ?? []).push(k); });
  return (
    <div className="flex flex-col gap-3">
      {Object.entries(areas).sort(([x], [y]) => x.localeCompare(y, 'pt-BR')).map(([area, list]) => (
        <div key={area} className="flex flex-col gap-2">
          <GroupHead label={area} />
          <ul className="flex flex-col gap-2">
            {list.sort((x, y) => x.name.localeCompare(y.name, 'pt-BR')).map((k) => (
              <KnowledgeRow key={k.id} k={k} canEdit={canEdit} onSet={onSet} onRemove={onRemove} />
            ))}
          </ul>
        </div>
      ))}
    </div>
  );
}

function KnowledgeRow({ k, canEdit, onSet, onRemove }) {
  return (
        <li className="bubble flex flex-wrap items-center gap-2 p-2 text-sm">
      <strong className="panel-title">{k.name}</strong>
      <span className="tag">{k.level > 0 ? `${LEVEL_LABEL[['', 'BASIC', 'INTERMEDIATE', 'ADVANCED', 'EXPERT'][k.level]]} (+${k.bonus})` : 'Estudando'}</span>
      {k.restricted && <span className="tag-accent tag" title="Conhecimento Restrito">R</span>}
                {k.cost != null && (
        <span className="ml-auto flex items-center gap-2" title="Pontos de estudo para o próximo nível">
          <span className="meter w-24" role="meter" aria-label={`Estudo de ${k.name}`} aria-valuenow={k.points} aria-valuemin={0} aria-valuemax={k.cost}>
            <span className="meter-fill" style={{ width: `${Math.min(100, (k.points / k.cost) * 100)}%` }} />
          </span>
          <span className="tag">{k.points}/{k.cost}</span>
        </span>
      )}
      {canEdit && (
        <span className="flex items-center gap-2">
          <select className="field !mt-0 !w-auto" aria-label={`Nível de ${k.name}`} value={k.level}
            onChange={(e) => onSet(k.key, Number(e.target.value))}>
            {LEVELS.map((l, i) => <option key={l} value={i}>{l}</option>)}
          </select>
          <button type="button" className="btn-ghost" onClick={() => onRemove(k)}>Remover</button>
        </span>
      )}
    </li>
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
