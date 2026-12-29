import { useCallback, useEffect, useRef, useState } from 'react';
import { getCampaignNpcSheet, updateResources } from '../../api/characterSheets';
import { useCampaignTopic } from '../../hooks/useWebSocket';
import { ATTRS, FATIGUE_LABELS } from '../sheet/sheetRules';
import { NpcPortrait } from './NpcSection';
import { useToast } from '../../contexts/ToastContext';
import { parseApiError } from '../../api/parseApiError';

const pct = (value, max) => (max > 0 ? Math.max(0, Math.min(100, Math.round((value / max) * 100))) : 0);
const signed = (m) => (m == null ? '—' : m > 0 ? `+${m}` : String(m));

/** Alinha o painel ao card, sem passar do fim da faixa. */
function place(e) {
  const li = e.currentTarget;
  const pop = li.lastElementChild;
  pop.style.top = `${Math.max(0, Math.min(li.offsetTop, li.offsetParent.clientHeight - pop.offsetHeight))}px`;
}

/** Barra com edição: −/+ de um em um, ou digite o valor novo, "-7" (tirar) ou "+3" (devolver). */
function Bar({ name, value, max, color, note, onSet }) {
  const set = (n) => {
    const v = Math.max(0, Math.min(max, n));
    if (v !== value) onSet(v);
  };
  const commit = (input) => {
    const t = input.value.trim();
    input.value = value;
    if (/^[+-]?\d+$/.test(t)) set(/^[+-]/.test(t) ? value + Number(t) : Number(t));
  };
  return (
    <div>
      <div className="flex items-center justify-between gap-2">
        <span className="min-w-0 text-xs font-bold uppercase">{name}{note && <span className="font-normal normal-case opacity-70"> · {note}</span>}</span>
        <span className="flex items-center gap-1">
          <button type="button" className="npc-step" aria-label={`Diminuir ${name}`} onClick={() => set(value - 1)}>−</button>
          <input key={value} defaultValue={value} className="npc-value panel-title" aria-label={`${name} atual`} title='Valor novo, "-7" ou "+3"'
            onFocus={(e) => e.target.select()} onBlur={(e) => commit(e.target)}
            onKeyDown={(e) => { if (e.key === 'Enter') commit(e.target); }} />
          <span className="panel-title w-8 text-sm opacity-60">/{max}</span>
          <button type="button" className="npc-step" aria-label={`Aumentar ${name}`} onClick={() => set(value + 1)}>+</button>
        </span>
      </div>
      <div className="meter" role="meter" aria-label={name} aria-valuenow={value} aria-valuemin={0} aria-valuemax={max}>
        <div className="meter-fill" style={{ width: `${pct(value, max)}%`, '--meter-color': color }} />
      </div>
    </div>
  );
}

function Body({ sheet, error, onSet }) {
  if (!sheet) return <p className="text-sm">{error ?? 'Carregando…'}</p>;
  const r = sheet.combatReady ? sheet.resources : null;
  const f = sheet.npcTracking ? sheet.fatigue : null;
  const attrs = ATTRS.filter((a) => sheet.combatReady || sheet.attributes?.[a.enumName] > 0);
  return (
    <div className="flex flex-col gap-3">
      {error && <p className="hint" role="alert">{error}</p>}
      {r ? (
        <>
          <Bar name="HP" onSet={(n) => onSet('currentHp', n)} value={r.currentHp} max={r.effectiveHpMax} color="var(--meter-hp)" />
          <Bar name="SP" onSet={(n) => onSet('currentSp', n)} value={r.currentSp} max={r.spMax} color="var(--meter-sp)" />
          <Bar name="PQ" onSet={(n) => onSet('currentKp', n)} value={r.currentKp} max={r.kpMax} color="var(--meter-kp)" />
          {r.openWounds > 0 && <p className="tag tag-accent self-start">Feridas abertas: {r.openWounds}</p>}
        </>
      ) : <p className="hint">Ficha simples: sem recursos.</p>}
      {f && (
        <>
          <Bar name="Desg. físico" value={f.physical} max={12} onSet={(n) => onSet('physicalFatigue', n)} color="var(--fatigue-physical-to)" note={FATIGUE_LABELS[f.physicalBand]} />
          <Bar name="Desg. mental" value={f.mental} max={12} onSet={(n) => onSet('mentalFatigue', n)} color="var(--fatigue-mental-to)" note={FATIGUE_LABELS[f.mentalBand]} />
        </>
      )}
      {sheet.attributes && attrs.length > 0 && (
        <dl className="npc-pop-attrs">
          {attrs.map((a) => (
            <div key={a.key}>
              <dt>{a.label}</dt>
              <dd className="panel-title">{sheet.attributes[a.enumName]}</dd>
              {sheet.combatReady && <dd className="npc-pop-mod">{signed(sheet.derived?.mods?.[a.enumName])}</dd>}
            </div>
          ))}
        </dl>
      )}
    </div>
  );
}

/** Cards dos NPCs fixados na lateral direita: passar o mouse (ou focar) mostra os números; clicar abre a ficha. */
export default function NpcPins({ campaignId, npcs, active, raised, onOpen, onUnpin }) {
  const [data, setData] = useState({}); // npcId -> { sheet, error }
  const live = active && npcs.length > 0;
  const ids = live ? npcs.map((n) => n.id).join(',') : '';
  const ref = useRef({ ids, data });
  ref.current = { ids, data };

  const load = useCallback((id) => {
    getCampaignNpcSheet(campaignId, id)
      .then((sheet) => setData((d) => ({ ...d, [id]: { sheet } })))
      .catch((e) => setData((d) => ({
        ...d,
        // 404 = sem ficha; outra falha mantém os últimos números na tela
        [id]: e.response?.status === 404 ? { error: 'Sem ficha.' } : { sheet: d[id]?.sheet, error: 'Não foi possível atualizar.' },
      })));
  }, [campaignId]);
  const loadAll = useCallback(() => ref.current.ids.split(',').filter(Boolean).forEach(load), [load]);

  // recarrega ao fixar e ao voltar de uma aba onde os cards não aparecem (avisos perdidos)
  useEffect(() => { loadAll(); }, [ids, loadAll]);

  const onSheet = useCallback((msg) => {
    if (msg?.event === 'ROLL') return;
    const { ids: list, data: cur } = ref.current;
    list.split(',').filter(Boolean)
      .filter((id) => !cur[id]?.sheet || cur[id].sheet.id === msg?.sheetId)
      .forEach(load);
  }, [load]);
  useCampaignTopic(live ? campaignId : null, 'sheets', onSheet);

  // combate não publica no canal de fichas; várias mensagens seguidas viram uma recarga
  const timer = useRef(null);
  const onCombat = useCallback(() => {
    clearTimeout(timer.current);
    timer.current = setTimeout(loadAll, 400);
  }, [loadAll]);
  useEffect(() => () => clearTimeout(timer.current), []);
  useCampaignTopic(live ? campaignId : null, 'combat', onCombat);

  // um envio por vez por NPC: cada clique parte do valor que o servidor devolveu
  const toast = useToast();
  const saving = useRef(new Set());
  async function save(npcId, sheetId, field, value) {
    if (saving.current.has(npcId)) return;
    saving.current.add(npcId);
    try {
      const sheet = await updateResources(sheetId, { [field]: value });
      setData((d) => ({ ...d, [npcId]: { sheet } }));
    } catch (e) {
      toast(parseApiError(e).message, 'error');
      load(npcId);
    } finally {
      saving.current.delete(npcId);
    }
  }

  if (!live) return null;
  return (
    <section className={`npc-pins no-print${raised ? ' is-raised' : ''}`} aria-label="NPCs fixados">
      <ul>
        {npcs.map((n) => {
          const { sheet, error } = data[n.id] ?? {};
          const r = sheet?.combatReady ? sheet.resources : null;
          return (
            <li key={n.id} className="npc-pin" onMouseEnter={place} onFocus={place}>
              <button type="button" className="npc-pin-card" onClick={() => onOpen(n.id)} aria-label={`Abrir ficha de ${n.name}`}>
                <span className="npc-pin-img">
                  <NpcPortrait campaignId={campaignId} npcId={n.id} hasImage={n.hasImage} name={n.name} className="text-2xl" />
                </span>
                <span className="npc-pin-hp" aria-hidden="true">
                  {r && <span style={{ width: `${pct(r.currentHp, r.effectiveHpMax)}%` }} />}
                </span>
              </button>
              <div className="npc-pop">
                <div className="flex items-start gap-2">
                  <h3 className="panel-title min-w-0 flex-1 text-2xl leading-tight [overflow-wrap:anywhere]">{n.name}</h3>
                  {!n.visible && <span className="tag">Oculto</span>}
                </div>
                <Body sheet={sheet} error={error} onSet={(field, value) => save(n.id, sheet.id, field, value)} />
                <button type="button" className="btn-ghost self-start text-xs" onClick={() => onUnpin(n.id)}>Desafixar</button>
              </div>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
