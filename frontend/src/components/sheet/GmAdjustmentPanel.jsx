import { useEffect, useState } from 'react';
import { listConsumables, listEquipment, listTraits, listWeapons } from '../../api/catalog';
import { ITEM_LOCATION } from '../ui/gear';
import { gmAdjust } from '../../api/characterSheets';
import { parseApiError } from '../../api/parseApiError';
import { useToast } from '../../contexts/ToastContext';
import { ATTRS } from './sheetRules';
import { BODY_PART_LABELS } from './BodyMap';
import { RARITY, compareTraits } from '../ui/rarity';

const RESOURCES = ['HP', 'SP', 'KP'];
const FATIGUES = [['PHYSICAL', 'Física'], ['MENTAL', 'Mental']];
export const SEVERITIES = [['MINOR', 'Leve'], ['MODERATE', 'Moderado'], ['SEVERE', 'Grave'], ['LETHAL', 'Letal']];
export const INJURY_TYPES = [['CUTTING', 'Corte'], ['PIERCING', 'Perfuração'], ['BLUNT', 'Contusão']];

// kind: number (value), select (field), injury, item, target (targetId)
export const ACTIONS = {
  GRANT_FIGHT_EXPERIENCE: { label: 'Conceder EL', value: 'Quantidade (> 0)' },
  ADJUST_OVERCOME_POINTS: { label: 'Ajustar PS', value: 'Delta' },
  SET_RESOURCE: { label: 'Definir recurso atual', field: RESOURCES.map((r) => [r, r]), value: 'Novo valor' },
  SET_MAX: { label: 'Definir recurso máximo', field: RESOURCES.map((r) => [r, r]), value: 'Novo máximo (≥ 1)' },
  SET_ATTRIBUTE: { label: 'Definir atributo', field: ATTRS.map((a) => [a.enumName, a.label]), value: 'Novo valor' },
  SET_SOCIAL: { label: 'Definir Fama / Calor',
    field: [['FAME', 'Fama (nível 0–4)'], ['FAME_ADJ', 'Ajuste de Fama'], ['UNDERWORLD_FAME', 'Fama do submundo (nível 0–4)'],
      ['UNDERWORLD_FAME_ADJ', 'Ajuste da Fama do submundo'], ['HEAT', 'Calor'], ['HEAT_ADJ', 'Ajuste de Calor']],
    value: 'Novo valor (níveis: 0 Desconhecido … 4 Mundial)' },
  ADJUST_LIMITER: { label: 'Ajustar limitador', value: 'Delta (+ aumenta, − diminui)',
    field: [...ATTRS.filter((a) => a.enumName !== 'TAL').map((a) => [a.enumName, a.label]), ['HP', 'HP'], ['SP', 'SP'], ['KP', 'PQ']] },
  SET_OPEN_WOUNDS: { label: 'Definir Feridas abertas', value: 'Quantidade' },
  ADD_INJURY: { label: 'Adicionar ferimento', injury: true },
  TREAT_INJURY: { label: 'Tratar ferimento', target: 'ID do ferimento' },
  REMOVE_INJURY: { label: 'Remover ferimento', target: 'ID do ferimento' },
  ADJUST_FATIGUE: { label: 'Ajustar Desgaste', field: FATIGUES, value: 'Delta' },
  ADJUST_MONEY: { label: 'Ajustar dinheiro', value: 'Delta' },
  ADD_ITEM: { label: 'Adicionar item', item: true },
  UPDATE_ITEM: { label: 'Atualizar item', item: true, target: 'ID do item' },
  REMOVE_ITEM: { label: 'Remover item', target: 'ID do item' },
  ADD_TRAIT: { label: 'Adicionar traço', trait: 'catalog' },
  REMOVE_TRAIT: { label: 'Remover traço', trait: 'sheet' },
};

/** `only` trava numa ação (atalho de aba, ex.: ADD_ITEM no Inventário) e já preenche o motivo. */
/** `onSubmit(body)` (opcional) troca o envio direto por devolver o ajuste montado — usado nos pedidos do jogador. */
export default function GmAdjustmentPanel({ sheet, campaignId, onDone, only, onSubmit }) {
  const toast = useToast();
  const [action, setAction] = useState(only ?? 'GRANT_FIGHT_EXPERIENCE');
  const [field, setField] = useState('');
  const [value, setValue] = useState('');
  const [targetId, setTargetId] = useState('');
  const defaultReason = only ? `${ACTIONS[only].label} pela ficha` : '';
  const [reason, setReason] = useState(defaultReason);
  const [injury, setInjury] = useState({ type: 'CUTTING', region: '', severity: 'MINOR', damage: '', affectedAttribute: '', bodyPart: '' });
  const [item, setItem] = useState({ name: '', quantity: 1, description: '', weightKg: '', weaponKey: '', equipmentKey: '', consumableKey: '', location: '' });
  const [weapons, setWeapons] = useState([]);
  const [equipment, setEquipment] = useState([]);
  const [consumables, setConsumables] = useState([]);
  const [busy, setBusy] = useState(false);

  const [catalog, setCatalog] = useState([]);
  useEffect(() => {
    if (action !== 'ADD_TRAIT' || catalog.length) return undefined;
    let active = true;
    listTraits(campaignId ?? sheet.campaignId)
      .then((d) => active && setCatalog(d))
      .catch((e) => active && toast(parseApiError(e).message, 'error'));
    return () => { active = false; };
  }, [action, campaignId, sheet.campaignId, catalog.length, toast]);

  useEffect(() => {
    if (!ACTIONS[action].item || weapons.length) return undefined;
    let active = true;
    const cid = campaignId ?? sheet.campaignId;
    listWeapons(cid).then((w) => active && setWeapons(w.filter((x) => !x.hidden))).catch(() => {});
    listEquipment(cid).then((q) => active && setEquipment(q)).catch(() => {});
    listConsumables(cid).then((q) => active && setConsumables(q)).catch(() => {});
    return () => { active = false; };
  }, [action, weapons.length, campaignId, sheet.campaignId]);

  const cfg = ACTIONS[action];
  const reset = () => { setField(''); setValue(''); setTargetId(''); };

  async function submit(e) {
    e.preventDefault();
    const body = { action, reason: reason.trim() };
    if (cfg.field) body.field = field || cfg.field[0][0];
    if (cfg.value) body.value = Number(value);
    if (cfg.trait) body.targetId = targetId;
    if (cfg.target) body.targetId = targetId.trim();
    if (cfg.injury) {
      body.injury = {
        type: injury.type,
        region: injury.region,
        severity: injury.severity,
        damage: injury.damage === '' ? null : Number(injury.damage),
        affectedAttribute: injury.affectedAttribute || null,
        bodyPart: injury.bodyPart || null,
      };
    }
    if (cfg.item) body.item = { ...item, quantity: Number(item.quantity), description: item.description || null,
      weightKg: item.weightKg === '' ? null : Number(item.weightKg), weaponKey: item.weaponKey || null,
      equipmentKey: item.equipmentKey || null, consumableKey: item.consumableKey || null,
      location: item.location || null };
    setBusy(true);
    try {
      const updated = onSubmit ? await onSubmit(body) : await gmAdjust(sheet.id, body);
      if (!onSubmit) toast('Ajuste aplicado.');
      setReason(defaultReason);
      reset();
      if (cfg.item) setItem({ name: '', quantity: 1, description: '', weightKg: '', weaponKey: '', equipmentKey: '', consumableKey: '', location: '' });
      onDone?.(updated);
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    } finally {
      setBusy(false);
    }
  }

  const Sel = ({ id, lbl, val, set, opts, blank }) => (
    <label className="label">
      {lbl}
      <select id={id} className="field mt-1 w-full" value={val} onChange={(e) => set(e.target.value)}>
        {blank && <option value="">—</option>}
        {opts.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
      </select>
    </label>
  );

  return (
    <form onSubmit={submit} className="flex flex-col gap-3">
      <div className="grid gap-2 sm:grid-cols-2">
        {!only && <Sel lbl="Ação" val={action} set={(v) => { setAction(v); reset(); }}
          opts={Object.entries(ACTIONS).map(([k, a]) => [k, a.label])} />}
        {cfg.field && <Sel lbl="Campo" val={field || cfg.field[0][0]} set={setField} opts={cfg.field} />}
        {cfg.value && (
          <label className="label">
            {cfg.value}
            <input type="number" required className="field mt-1 w-full" value={value} onChange={(e) => setValue(e.target.value)} />
          </label>
        )}
        {cfg.trait && (
          <label className="label">
            Traço
            <select required className="field mt-1 w-full" value={targetId} onChange={(e) => setTargetId(e.target.value)}>
              <option value="">—</option>
              {cfg.trait === 'sheet'
                ? (sheet.traits ?? []).map((t) => <option key={t.id} value={t.id}>{t.name}</option>)
                : Object.entries(RARITY).map(([k, r]) => {
                  const list = catalog.filter((t) => t.rarity === k).sort(compareTraits);
                  return list.length > 0 && (
                    <optgroup key={k} label={r.label}>
                      {list.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
                    </optgroup>
                  );
                })}
            </select>
          </label>
        )}
        {cfg.target && (cfg.item || action === 'REMOVE_ITEM') && sheet.inventory?.length > 0 ? (
          <label className="label">
            Item
            <select required className="field mt-1 w-full" value={targetId} onChange={(e) => {
              setTargetId(e.target.value);
              const it = sheet.inventory.find((x) => x.id === e.target.value);
              if (it && cfg.item) {
                setItem({ name: it.name, quantity: it.quantity, description: it.description ?? '', weightKg: it.weightKg || '',
                  weaponKey: it.weaponKey ?? '', equipmentKey: it.equipmentKey ?? '',
                  consumableKey: it.consumableKey ?? '', location: it.location ?? '' });
              }
            }}>
              <option value="">Escolha…</option>
              {sheet.inventory.map((it) => <option key={it.id} value={it.id}>{it.quantity}× {it.name}</option>)}
            </select>
          </label>
        ) : cfg.target && (
          <label className="label">
            {cfg.target}
            <input required className="field mt-1 w-full" value={targetId} onChange={(e) => setTargetId(e.target.value)} />
          </label>
        )}
      </div>
      {cfg.injury && (
        <div className="grid gap-2 sm:grid-cols-2">
          <Sel lbl="Tipo" val={injury.type} set={(v) => setInjury({ ...injury, type: v })} opts={INJURY_TYPES} />
          <Sel lbl="Gravidade" val={injury.severity} set={(v) => setInjury({ ...injury, severity: v })} opts={SEVERITIES} />
          <Sel lbl="Parte do corpo" blank val={injury.bodyPart}
            set={(v) => setInjury({ ...injury, bodyPart: v })} opts={Object.entries(BODY_PART_LABELS)} />
          <label className="label">
            Região
            <input required maxLength={100} className="field mt-1 w-full" value={injury.region}
              onChange={(e) => setInjury({ ...injury, region: e.target.value })} />
          </label>
          <label className="label">
            Dano (só contusão)
            <input type="number" min={0} className="field mt-1 w-full" value={injury.damage}
              onChange={(e) => setInjury({ ...injury, damage: e.target.value })} />
          </label>
          <Sel lbl="Atributo afetado" blank val={injury.affectedAttribute}
            set={(v) => setInjury({ ...injury, affectedAttribute: v })} opts={ATTRS.map((a) => [a.enumName, a.label])} />
        </div>
      )}
      {cfg.item && (
        <div className="grid gap-2 sm:grid-cols-2">
          <label className="label">
            Item
            <input required maxLength={100} className="field mt-1 w-full" value={item.name}
              onChange={(e) => setItem({ ...item, name: e.target.value })} />
          </label>
          <label className="label">
            Quantidade
            <input type="number" min={0} required className="field mt-1 w-full" value={item.quantity}
              onChange={(e) => setItem({ ...item, quantity: e.target.value })} />
          </label>
          <label className="label">
            Peso unitário (kg)
            <input type="number" min={0} max={9999} step="0.1" className="field mt-1 w-full" value={item.weightKg}
              onChange={(e) => setItem({ ...item, weightKg: e.target.value })} />
          </label>
          <label className="label">
            Descrição
            <textarea rows={2} maxLength={2000} className="field mt-1 w-full" value={item.description}
              onChange={(e) => setItem({ ...item, description: e.target.value })} />
          </label>
          <label className="label">
            Arma do catálogo
            <select className="field mt-1 w-full" value={item.weaponKey}
              onChange={(e) => {
                const w = weapons.find((x) => x.key === e.target.value);
                setItem({ ...item, weaponKey: e.target.value, name: item.name || (w?.name ?? '') });
              }}>
              <option value="">— item comum —</option>
              {weapons.map((w) => (
                <option key={w.key} value={w.key}>{w.name}{w.dice ? ` · ${w.dice}` : w.bonus ? ` · +${w.bonus}` : ''}</option>
              ))}
            </select>
          </label>
          <label className="label">
            Equipamento do catálogo
            <select className="field mt-1 w-full" value={item.equipmentKey}
              onChange={(e) => {
                const q = equipment.find((x) => x.key === e.target.value);
                setItem({ ...item, equipmentKey: e.target.value, name: item.name || (q?.name ?? ''),
                  weightKg: item.weightKg || (q?.weightKg ?? ''), location: item.location || (q?.protection || q?.effects ? 'WORN' : '') });
              }}>
              <option value="">— nenhum —</option>
              {equipment.map((q) => <option key={q.key} value={q.key} title={q.text ?? undefined}>{q.name}</option>)}
            </select>
          </label>
          <label className="label">
            Consumível do catálogo
            <select className="field mt-1 w-full" value={item.consumableKey}
              onChange={(e) => {
                const q = consumables.find((x) => x.key === e.target.value);
                setItem({ ...item, consumableKey: e.target.value, name: item.name || (q?.name ?? '') });
              }}>
              <option value="">— nenhum —</option>
              {consumables.map((q) => <option key={q.key} value={q.key} title={q.text ?? undefined}>{q.name}</option>)}
            </select>
          </label>
          <label className="label">
            Onde está
            <select className="field mt-1 w-full" value={item.location} onChange={(e) => setItem({ ...item, location: e.target.value })}>
              <option value="">{action === 'ADD_ITEM' ? 'Mochila (padrão)' : 'Manter'}</option>
              {Object.entries(ITEM_LOCATION).map(([k, l]) => <option key={k} value={k}>{l}</option>)}
            </select>
          </label>
        </div>
      )}
      <label className="label">
        Motivo (obrigatório)
        <input required maxLength={500} className="field mt-1 w-full" value={reason} onChange={(e) => setReason(e.target.value)} />
      </label>
      <button type="submit" className="btn-primary self-start" disabled={busy || !reason.trim()}>
        {busy ? 'Aplicando…' : onSubmit ? 'Adicionar ao pedido' : only ? ACTIONS[only].label : 'Aplicar ajuste'}
      </button>
    </form>
  );
}
