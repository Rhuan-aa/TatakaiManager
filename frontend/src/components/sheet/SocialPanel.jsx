import { useCallback, useEffect, useState } from 'react';
import * as api from '../../api/progression';
import { listCampaignNpcs } from '../../api/npcs';
import { parseApiError } from '../../api/parseApiError';
import { useToast } from '../../contexts/ToastContext';
import Collapse from '../ui/Collapse';
import { EditField, FAME_LEVELS, socialBefore } from './SheetEditMode';

const FAME_LABEL = { UNKNOWN: 'Desconhecido', LOCAL: 'Local', REGIONAL: 'Regional', NATIONAL: 'Nacional', WORLD: 'Mundial' };
const FAME_REACH = { UNKNOWN: '—', LOCAL: 'A cidade', REGIONAL: 'O estado ou a região', NATIONAL: 'O país', WORLD: 'O mundo' };
const HEAT_LABEL = { FRIO: 'Frio', VISADO: 'Visado', PROCURADO: 'Procurado', CACADO: 'Caçado' };
const small = 'text-fine';
const signed = (n) => (n > 0 ? `+${n}` : String(n));

/** Rival: lutas e Leitura (0–3); dono/Mestre anotam arte e técnicas conhecidas. */
function RivalRow({ r, canEdit, isMaster, run }) {
  const [editing, setEditing] = useState(false);
  const [art, setArt] = useState(r.art ?? '');
  const [known, setKnown] = useState(r.knownTechniques.join(', '));
  async function save() {
    const knownTechniques = known.split(',').map((x) => x.trim()).filter(Boolean);
    if (await run(api.updateRival, r.id, { art: art.trim() || null, knownTechniques })) setEditing(false);
  }
  return (
    <li className="card-round flex flex-col gap-1 text-sm">
      <div className="flex flex-wrap items-center gap-2">
        <strong className="panel-title flex-1 text-base">{r.name}</strong>
        {r.art && <span className="tag">{r.art}</span>}
        <span className="tag">{r.fights} {r.fights === 1 ? 'luta' : 'lutas'}</span>
        <span className="tag-accent tag">Leitura +{r.readBonus}</span>
        {canEdit && !editing && <button type="button" className="btn-ghost px-1 text-xs" onClick={() => setEditing(true)}>Editar</button>}
        {isMaster && <button type="button" className="btn-ghost px-1 text-xs" onClick={() => run(api.removeRival, r.id)}>Remover</button>}
      </div>
      {editing ? (
        <div className="flex flex-col gap-2">
          <input className="field m-0" maxLength={100} placeholder="Arte do rival" value={art} onChange={(e) => setArt(e.target.value)} />
          <input className="field m-0" placeholder="Técnicas conhecidas, separadas por vírgula" value={known} onChange={(e) => setKnown(e.target.value)} />
          <div className="flex gap-2">
            <button type="button" className="btn-secondary px-2 text-xs" onClick={save}>Salvar</button>
            <button type="button" className="btn-ghost px-2 text-xs" onClick={() => setEditing(false)}>Cancelar</button>
          </div>
        </div>
      ) : r.knownTechniques.length > 0 && <p className="text-fine">Técnicas conhecidas: {r.knownTechniques.join(', ')}</p>}
    </li>
  );
}


function FameCard({ title, hint, levelKey, adjKey, fame, sheet, ctl }) {
  const draft = ctl?.draft.social ?? {};
  const level = FAME_LEVELS[draft[levelKey] ?? socialBefore(sheet, levelKey)];
  const adj = draft[adjKey] ?? fame.adjustment;
  const base = { UNKNOWN: 0, LOCAL: 1, REGIONAL: 2, NATIONAL: 3, WORLD: 5 }[level];
  return (
    <div className="well flex flex-col gap-2">
      <strong className="panel-title text-base">{title}</strong>
      <p className="hint">{hint}</p>
      {ctl && !ctl.readOnly ? (
        <select className="field m-0" aria-label={`Nível: ${title}`} value={level}
          onChange={(e) => ctl.setSocial(levelKey, FAME_LEVELS.indexOf(e.target.value))}>
          {FAME_LEVELS.map((l) => <option key={l} value={l}>{FAME_LABEL[l]}</option>)}
        </select>
      ) : <span className="tag">{FAME_LABEL[level]}</span>}
      <span className="text-fine">Alcance: {FAME_REACH[level]}</span>
      <div className="flex flex-wrap items-center gap-3 text-sm">
        <span>Base {signed(base)}</span>
        <span className="flex items-center gap-1">Ajuste
          {ctl ? <EditField label={`Ajuste: ${title}`} min={-20} before={fame.adjustment} after={adj}
            onChange={(n) => ctl.setSocial(adjKey, n)} readOnly={ctl.readOnly} /> : <strong>{signed(adj)}</strong>}
        </span>
        <span className="tag-accent tag">Modificador {signed(base + adj)}</span>
      </div>
    </div>
  );
}

/** Aba Social: Fama (legal e do submundo), Calor, Rivais e NPCs conhecidos com anotação privada. */
export default function SocialPanel({ sheet, ctl, campaignId, isMaster, isOwner, refreshKey }) {
  const toast = useToast();
  const [data, setData] = useState(null);
  const [npcs, setNpcs] = useState([]);
  const [pick, setPick] = useState('');
  const [note, setNote] = useState('');
  const canAct = isOwner || isMaster;
  const s = sheet.social;

  const load = useCallback(async () => {
    try { setData(await api.getProgression(sheet.id)); } catch (err) { toast(parseApiError(err).message, 'error'); }
  }, [sheet.id, toast]);
  useEffect(() => { load(); }, [load, refreshKey]);
  useEffect(() => {
    let active = true;
    listCampaignNpcs(campaignId).then((d) => active && setNpcs(d)).catch(() => {});
    return () => { active = false; };
  }, [campaignId]);

  async function run(fn, ...args) {
    try { setData(await fn(sheet.id, ...args)); return true; } catch (err) { toast(parseApiError(err).message, 'error'); return false; }
  }

  if (!data) return <div className="skeleton h-16 w-full" />;
  const nameOf = (id) => npcs.find((n) => n.id === id)?.name ?? 'NPC indisponível';
  const known = new Set(data.knownNpcs.map((k) => k.npcId));
  const heatDraft = ctl?.draft.social ?? {};
  const heat = heatDraft.HEAT ?? s?.heat ?? 0;
  const heatAdj = heatDraft.HEAT_ADJ ?? s?.heatAdjustment ?? 0;

  return (
    <div className="flex flex-col gap-4">
      {s && (
        <div className="grid gap-3 md:grid-cols-3">
          <FameCard title="Fama" hint="Maior circuito legal com 3 vitórias. Vale para Cachê, Captação e Crime."
            levelKey="FAME" adjKey="FAME_ADJ" fame={s.fame} sheet={sheet} ctl={ctl} />
          <FameCard title="Fama do submundo" hint="Lutas clandestinas. Vale no submundo, não para patrocínio nem dojo legal."
            levelKey="UNDERWORLD_FAME" adjKey="UNDERWORLD_FAME_ADJ" fame={s.underworldFame} sheet={sheet} ctl={ctl} />
          <div className="well flex flex-col gap-2">
            <strong className="panel-title text-base">Calor</strong>
            <p className="hint">Cai 1 por semana sem crimes. Visado em diante sobe os NDs de crime em +2.</p>
            <div className="flex flex-wrap items-center gap-3 text-sm">
              {ctl ? <EditField label="Calor" min={0} before={s.heat} after={heat} onChange={(n) => ctl.setSocial('HEAT', n)} readOnly={ctl.readOnly} />
                : <strong>{heat}</strong>}
              <span className="tag">{HEAT_LABEL[s.heatStatus]}</span>
            </div>
            <div className="flex flex-wrap items-center gap-3 text-sm">
              <span className="flex items-center gap-1">Ajuste
                {ctl ? <EditField label="Ajuste de Calor" min={-20} before={s.heatAdjustment} after={heatAdj}
                  onChange={(n) => ctl.setSocial('HEAT_ADJ', n)} readOnly={ctl.readOnly} /> : <strong>{signed(heatAdj)}</strong>}
              </span>
              <span className="tag-accent tag">Modificador {signed((heat >= 3 ? 2 : 0) + heatAdj)}</span>
            </div>
          </div>
        </div>
      )}

      <Collapse title="Rivais">
        {data.rivals.length === 0 ? <span className={small}>Nenhum rival — o Mestre indica o oponente ao fechar a luta</span> : (
          <ul className="flex flex-col gap-2">
            {data.rivals.map((r) => <RivalRow key={r.id} r={r} canEdit={canAct} isMaster={isMaster} run={run} />)}
          </ul>
        )}
      </Collapse>

      <Collapse title="NPCs conhecidos">
        <p className="hint">Suas anotações só você e o Mestre veem.</p>
        {data.knownNpcs.length === 0 && <span className={small}>Nenhum NPC anotado</span>}
        <ul className="flex flex-col gap-2">
          {data.knownNpcs.map((k) => <KnownRow key={k.id} k={k} name={nameOf(k.npcId)} run={run} />)}
        </ul>
        {canAct && (
          <div className="well mt-2 flex flex-col gap-2">
            <select className="field m-0" aria-label="NPC conhecido" value={pick} onChange={(e) => setPick(e.target.value)}>
              <option value="">Escolha um NPC…</option>
              {npcs.filter((n) => !known.has(n.id)).map((n) => <option key={n.id} value={n.id}>{n.name}</option>)}
            </select>
            <textarea className="field m-0" rows={2} maxLength={2000} placeholder="Anotação (opcional)" value={note}
              onChange={(e) => setNote(e.target.value)} />
            <button type="button" className="btn-secondary self-start px-3 text-xs" disabled={!pick}
              onClick={async () => { if (await run(api.addKnownNpc, { npcId: pick, note: note.trim() || null })) { setPick(''); setNote(''); } }}>
              Adicionar
            </button>
          </div>
        )}
      </Collapse>
    </div>
  );
}

function KnownRow({ k, name, run }) {
  const [text, setText] = useState(k.note ?? '');
  return (
    <li className="card-round flex flex-col gap-1 text-sm">
      <div className="flex items-center gap-2">
        <strong className="panel-title flex-1 text-base">{name}</strong>
        <button type="button" className="btn-ghost px-1 text-xs" onClick={() => run(api.removeKnownNpc, k.id)}>Remover</button>
      </div>
      <textarea className="field m-0" rows={2} maxLength={2000} value={text} onChange={(e) => setText(e.target.value)} aria-label={`Anotação sobre ${name}`} />
      <button type="button" className="btn-ghost self-start px-2 text-xs" disabled={text === (k.note ?? '')}
        onClick={() => run(api.updateKnownNpc, k.id, { note: text.trim() || null })}>Salvar anotação</button>
    </li>
  );
}
