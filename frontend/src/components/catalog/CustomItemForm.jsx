import { useState } from 'react';
import { createCustomItem, updateCustomItem } from '../../api/catalog';
import { parseApiError } from '../../api/parseApiError';
import { useToast } from '../../contexts/ToastContext';

const WEAPON_GROUPS = { MELEE: 'Corpo a corpo', ACADEMY: 'De academia', IMPROVISED: 'Improvisada', THROWN: 'De arremesso', RANGED: 'De disparo', FIREARM: 'De fogo', AUGMENT: 'Implemento' };
const DAMAGE = { BLUNT: 'Contundente', SLASH: 'Cortante', PIERCE: 'Perfurante', FIRE: 'Flamejante' };
const REACH = { CURTO: 'Curto', MEDIO: 'Médio', LONGO: 'Longo', ARREMESSO: 'Arremesso', DISPARO: 'Disparo' };
const FLAGS = [['light', 'Leve'], ['twoHands', 'Duas mãos'], ['large', 'Grande'], ['compact', 'Compacta'], ['small', 'Pequena'],
  ['defensive', 'Defensiva'], ['flexible', 'Flexível'], ['fragile', 'Frágil'], ['entangle', 'Enreda'], ['returning', 'Retorna'],
  ['dispersion', 'Dispersão'], ['incendiary', 'Incendiária'], ['smoke', 'Fumaça'], ['slowCock', 'Engatilhar lento'], ['selfWound', 'Fere o usuário']];
const EQUIP_KINDS = { PROTECTION: 'Proteção', COMPETITION: 'De competição', ACADEMY: 'De academia', CLOTHING: 'Roupa', TOOL: 'Ferramenta' };
const ARMOR = { LIGHT: 'Leve', MEDIUM: 'Média', HEAVY: 'Pesada' };
const REGION = { CABECA: 'Cabeça', TRONCO: 'Tronco', BRACOS: 'Braços', PERNAS: 'Pernas' };
const PROT = { BLUNT: 'Contundente', SLASH: 'Cortante', PIERCE: 'Perfurante', FIRE: 'Flamejante', FIREARM: 'Fogo (bala)', DEFAULT: 'Demais' };
const CONS_GROUPS = { MEDICAL: 'Médico', STIMULANT: 'Estimulante', SUPPLEMENT: 'Suplemento', FOOD: 'Comida', TACTICAL: 'Tático', BOMB: 'Bomba' };
const USES = { SELF: 'Em si (Ação Menor)', ALLY: 'Em aliado (Ação Maior)', MAJOR: 'Ação Maior (si ou aliado)', OFFENSIVE: 'Ofensivo (num alvo)', NONE: 'Fora de combate' };

const DEFAULTS = {
  weapon: { group: 'MELEE', reach: 'MEDIO', damageType: 'SLASH', dice: '1d8' },
  equipment: { kind: 'PROTECTION', category: 'LIGHT', cover: [], protection: {} },
  consumable: { group: 'MEDICAL', use: 'SELF' },
};
const NUMERIC = ['impact', 'rangeM', 'throwM', 'capacity', 'burst', 'unstable', 'bonus', 'heavyStr', 'explosiveRadius', 'weightKg'];

/** Campos que mudam com o tipo do item; o resto do formulário é igual. */
function Field({ label, children }) {
  return <label className="label flex flex-col gap-1">{label}{children}</label>;
}

/** Cria (ou edita, com `item`) um item do catálogo da campanha. Os campos dependem do tipo: arma, equipamento ou consumível. */
export default function CustomItemForm({ kind, campaignId, item, onDone, onCancel }) {
  const toast = useToast();
  const [f, setF] = useState(() => ({ ...DEFAULTS[kind], ...(item?.def ?? item ?? {}) }));
  const [busy, setBusy] = useState(false);
  const set = (k, v) => setF((x) => ({ ...x, [k]: v }));
  const text = (k, props = {}) => <input className="field" value={f[k] ?? ''} onChange={(e) => set(k, e.target.value)} {...props} />;
  const num = (k) => <input className="field" type="number" min="0" step="any" value={f[k] ?? ''} onChange={(e) => set(k, e.target.value)} />;
  const sel = (k, opts) => (
    <select className="field" value={f[k] ?? ''} onChange={(e) => set(k, e.target.value)}>
      {Object.entries(opts).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
    </select>
  );
  const shooter = f.group === 'RANGED' || f.group === 'FIREARM';

  async function save(e) {
    e.preventDefault();
    const def = { ...f };
    NUMERIC.forEach((k) => { if (def[k] === '' || def[k] == null) delete def[k]; else def[k] = Number(def[k]); });
    if (kind === 'equipment') def.protection = Object.fromEntries(Object.entries(def.protection ?? {}).filter(([, v]) => v !== '' && v != null).map(([t, v]) => [t, Number(v)]));
    setBusy(true);
    try {
      if (item?.id) await updateCustomItem(campaignId, item.id, kind.toUpperCase(), def);
      else await createCustomItem(campaignId, kind.toUpperCase(), def);
      toast(item?.id ? 'Item atualizado.' : 'Item criado.');
      onDone();
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="panel flex flex-col gap-3 p-3" onSubmit={save}>
      <strong className="panel-title">{item?.id ? 'Editar item' : 'Novo item'} · {{ weapon: 'arma', equipment: 'equipamento', consumable: 'consumível' }[kind]}</strong>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Nome">{text('name', { maxLength: 100, required: true })}</Field>
        {kind === 'weapon' && <Field label="Tipo de arma">{sel('group', WEAPON_GROUPS)}</Field>}
        {kind === 'equipment' && <Field label="Tipo">{sel('kind', EQUIP_KINDS)}</Field>}
        {kind === 'consumable' && <Field label="Tipo">{sel('group', CONS_GROUPS)}</Field>}
      </div>

      {kind === 'weapon' && (
        <>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Dano (ex.: 2d6+3+DES)">{text('dice')}</Field>
            <Field label="Dano a duas mãos (opcional)">{text('diceTwoHands')}</Field>
            <Field label="Tipo de dano">{sel('damageType', DAMAGE)}</Field>
            <Field label="Alcance">{sel('reach', REACH)}</Field>
            <Field label="Classe marcial (ex.: Espadas)">{text('weaponClass')}</Field>
            <Field label="Impacto">{num('impact')}</Field>
            {f.group === 'THROWN' && <Field label="Arremesso (m)">{num('throwM')}</Field>}
            {shooter && <>
              <Field label="Alcance (m)">{num('rangeM')}</Field>
              <Field label="Capacidade">{num('capacity')}</Field>
              <Field label="Recarga">{sel('reload', { FAST: 'Rápida', NORMAL: 'Normal', SLOW: 'Lenta' })}</Field>
              <Field label="Rajada (tiros)">{num('burst')}</Field>
            </>}
            {f.group === 'FIREARM' && <Field label="Explosão (m, se explosiva)">{num('explosiveRadius')}</Field>}
          </div>
          <p className="hint">Dano aceita dados, números e FOR, DES, CON, INT, CAR, MEN, TAL, PESO. Citando um atributo, ele substitui o automático (FOR ou DES).</p>
          <fieldset className="well flex flex-wrap gap-x-4 gap-y-1">
            <legend className="label">Propriedades</legend>
            {FLAGS.map(([k, l]) => (
              <label key={k} className="flex items-center gap-1 text-xs">
                <input type="checkbox" checked={!!f[k]} onChange={(e) => set(k, e.target.checked)} />{l}
              </label>
            ))}
          </fieldset>
          <Field label="Propriedades em texto (efeitos próprios)">
            <textarea className="field" rows={3} maxLength={2000} value={f.notes ?? ''} onChange={(e) => set('notes', e.target.value)} />
          </Field>
        </>
      )}

      {kind === 'equipment' && (
        <>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Categoria">{sel('category', ARMOR)}</Field>
            <Field label="Peso (kg)">{num('weightKg')}</Field>
          </div>
          <fieldset className="well flex flex-wrap gap-3">
            <legend className="label">Redução de dano por tipo</legend>
            {Object.entries(PROT).map(([t, l]) => (
              <label key={t} className="flex w-28 flex-col gap-1 text-xs">{l}
                <input className="field" type="number" min="0" max="99" value={f.protection?.[t] ?? ''}
                  onChange={(e) => set('protection', { ...f.protection, [t]: e.target.value })} />
              </label>
            ))}
          </fieldset>
          <fieldset className="well flex flex-wrap gap-x-4">
            <legend className="label">Cobre</legend>
            {Object.entries(REGION).map(([r, l]) => (
              <label key={r} className="flex items-center gap-1 text-xs">
                <input type="checkbox" checked={(f.cover ?? []).includes(r)}
                  onChange={(e) => set('cover', e.target.checked ? [...(f.cover ?? []), r] : (f.cover ?? []).filter((x) => x !== r))} />{l}
              </label>
            ))}
          </fieldset>
          <Field label="Texto / efeitos">
            <textarea className="field" rows={3} maxLength={2000} value={f.text ?? ''} onChange={(e) => set('text', e.target.value)} />
          </Field>
        </>
      )}

      {kind === 'consumable' && (
        <>
          <Field label="Como se usa">{sel('use', USES)}</Field>
          <label className="flex items-center gap-1 text-xs">
            <input type="checkbox" checked={!!f.dose} onChange={(e) => set('dose', e.target.checked)} />É uma Dose (Colateral no Repouso)
          </label>
          <Field label="Efeito (texto; o Mestre aplica)">
            <textarea className="field" rows={3} maxLength={2000} value={f.text ?? ''} onChange={(e) => set('text', e.target.value)} />
          </Field>
        </>
      )}

      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Preço">{text('price', { placeholder: '—' })}</Field>
        <Field label="Acesso">{text('access', { placeholder: 'Definido pelo Mestre' })}</Field>
      </div>
      <div className="flex gap-2">
        <button type="submit" className="btn-primary" disabled={busy}>{item?.id ? 'Salvar' : 'Criar item'}</button>
        <button type="button" className="btn-secondary" onClick={onCancel}>Cancelar</button>
      </div>
    </form>
  );
}
