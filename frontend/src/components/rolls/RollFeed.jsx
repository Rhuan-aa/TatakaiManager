import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  clearRollHistory, createRollChannel, deleteRollChannel, editRoll, gmRoll, listCampaignRolls, listRollChannels, revealRoll, updateRollChannel,
} from '../../api/rolls';
import { listMembers } from '../../api/campaigns';
import { parseApiError } from '../../api/parseApiError';
import { useToast } from '../../contexts/ToastContext';
import { useAuth } from '../../contexts/AuthContext';
import { useCampaignTopic, useStompDestination } from '../../hooks/useWebSocket';
import { diceOk } from '../sheet/sheetRules';
import DiceOptions from './DiceOptions';
import { RollRow } from './RollCard';
import RollReveal from './RollReveal';
import { useConfirm } from '../ui/ConfirmDialog';

const upsert = (list = [], r) => [r, ...list.filter((x) => x.id !== r.id)].slice(0, 100);

function GmRollForm({ campaignId, tab }) {
  const toast = useToast();
  const [expression, setExpression] = useState('1d20');
  const [purpose, setPurpose] = useState('');
  const [busy, setBusy] = useState(false);
  const [adv, setAdv] = useState(0);
  const [separate, setSeparate] = useState(false);
  const ok = diceOk(expression) && purpose.trim() && !busy;
  const channel = tab === 'PUBLIC' || tab === 'GM_PRIVATE' ? tab : 'CUSTOM';

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    try {
      await gmRoll(campaignId, {
        expression: expression.trim(), purpose: purpose.trim(), channel, advantage: adv, separate,
        customChannelId: channel === 'CUSTOM' ? tab : undefined,
      });
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    } finally {
      // §51.5: segura o botão até a animação da rolagem acabar (a resposta chega pelo WS)
      setTimeout(() => setBusy(false), 2000);
    }
  }

  return (
    <form onSubmit={submit} className="panel grid gap-2 p-3 sm:grid-cols-[10rem_1fr_auto] sm:items-end">
      <label className="label">Expressão
        <input className="field mt-1 w-full" value={expression} onChange={(e) => setExpression(e.target.value)} />
      </label>
      <label className="label">Propósito
        <input className="field mt-1 w-full" value={purpose} maxLength={200} onChange={(e) => setPurpose(e.target.value)} />
      </label>
      <button type="submit" className="btn-primary" disabled={!ok}>{busy ? 'Rolando…' : 'Rolar'}</button>
      <div className="sm:col-span-3"><DiceOptions adv={adv} onAdv={setAdv} separate={separate} onSeparate={setSeparate} /></div>
    </form>
  );
}

/** Criar/editar canal: nome + jogadores da campanha. */
function ChannelForm({ campaignId, channel, onDone, onCancel }) {
  const toast = useToast();
  const [name, setName] = useState(channel?.name ?? '');
  const [ids, setIds] = useState(new Set(channel?.memberIds ?? []));
  const [players, setPlayers] = useState([]);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let active = true;
    listMembers(campaignId).then((members) => {
      if (active) setPlayers(members.filter((m) => m.role === 'PLAYER').map((m) => ({ id: m.userId, name: m.name })));
    }).catch(() => {});
    return () => { active = false; };
  }, [campaignId]);

  const toggle = (id) => setIds((s) => { const n = new Set(s); if (n.has(id)) n.delete(id); else n.add(id); return n; });

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    try {
      const body = { name: name.trim(), memberIds: [...ids] };
      onDone(channel ? await updateRollChannel(campaignId, channel.id, body) : await createRollChannel(campaignId, body));
    } catch (err) {
      toast(parseApiError(err).message, 'error');
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className="panel flex flex-col gap-2 p-3">
      <label className="label">Nome do canal
        <input className="field mt-1 w-full max-w-sm" value={name} maxLength={50} pattern="[^<>]*" onChange={(e) => setName(e.target.value)} />
      </label>
      <fieldset className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
        <legend className="label">Jogadores</legend>
        {players.length === 0 && <span className="caption">Nenhum jogador na campanha.</span>}
        {players.map((p) => (
          <label key={p.id}><input type="checkbox" checked={ids.has(p.id)} onChange={() => toggle(p.id)} /> {p.name}</label>
        ))}
      </fieldset>
      <div className="flex gap-2">
        <button type="submit" className="btn-primary" disabled={!name.trim() || busy}>{channel ? 'Salvar' : 'Criar canal'}</button>
        <button type="button" className="btn-ghost" onClick={onCancel}>Cancelar</button>
      </div>
    </form>
  );
}

/** Corrigir uma rolagem: troca uma parcela (ou cria uma) e informa o motivo; o histórico mostra "editado". */
function EditRollForm({ campaignId, roll, onDone, onCancel }) {
  const toast = useToast();
  const parts = (roll.breakdown ?? []).filter((p) => !p.dice && p.part !== 'DISCARDED');
  const [source, setSource] = useState(parts[0]?.source ?? '');
  const [custom, setCustom] = useState(parts.length === 0);
  const [value, setValue] = useState(parts[0]?.value ?? 0);
  const [reason, setReason] = useState('');
  const ok = source.trim() && reason.trim();

  async function submit(e) {
    e.preventDefault();
    try {
      onDone(await editRoll(campaignId, roll.id, { source: source.trim(), value: Number(value), reason: reason.trim() }));
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    }
  }

  return (
    <form onSubmit={submit} className="panel grid gap-2 p-3 sm:grid-cols-[1fr_6rem] sm:items-end">
      <label className="label">Parcela
        {custom ? (
          <input className="field mt-1 w-full" value={source} maxLength={100} placeholder="Nome da parcela nova"
            onChange={(e) => setSource(e.target.value)} />
        ) : (
          <select className="field mt-1 w-full" value={source}
            onChange={(e) => { setSource(e.target.value); setValue(parts.find((p) => p.source === e.target.value)?.value ?? 0); }}>
            {parts.map((p) => <option key={p.source} value={p.source}>{p.source} ({p.value >= 0 ? '+' : ''}{p.value})</option>)}
          </select>
        )}
      </label>
      <label className="label">Novo valor
        <input type="number" className="field mt-1 w-full" min={-999} max={999} value={value} onChange={(e) => setValue(e.target.value)} />
      </label>
      <label className="label sm:col-span-2">Motivo (obrigatório)
        <input className="field mt-1 w-full" maxLength={200} value={reason} onChange={(e) => setReason(e.target.value)} />
      </label>
      <div className="flex gap-2 sm:col-span-2">
        <button type="submit" className="btn-primary" disabled={!ok}>Corrigir rolagem</button>
        {parts.length > 0 && (
          <button type="button" className="btn-ghost" onClick={() => { setCustom(!custom); setSource(custom ? parts[0].source : ''); }}>
            {custom ? 'Escolher parcela existente' : 'Nova parcela'}
          </button>
        )}
        <button type="button" className="btn-ghost" onClick={onCancel}>Cancelar</button>
      </div>
    </form>
  );
}

export default function RollFeed({ campaignId, isMaster }) {
  const toast = useToast();
  const { user } = useAuth();
  const [ask, confirmNode] = useConfirm();
  const [editing, setEditing] = useState(null); // id da rolagem em correção
  const [channels, setChannels] = useState([]);
  const [tab, setTab] = useState('PUBLIC');
  const [rolls, setRolls] = useState({});
  const [showHistory, setShowHistory] = useState(false);
  const [filter, setFilter] = useState('');
  const [form, setForm] = useState(null); // null | 'new' | channel
  const histIds = useRef(new Set()); // ids vindos do histórico: nunca animam

  useEffect(() => {
    let active = true;
    listRollChannels(campaignId).then((d) => active && setChannels(d)).catch(() => {});
    return () => { active = false; };
  }, [campaignId]);

  // Carrega o histórico da aba ao selecioná-la (uma vez).
  useEffect(() => {
    if (rolls[tab]) return;
    let active = true;
    const custom = tab !== 'PUBLIC' && tab !== 'GM_PRIVATE';
    listCampaignRolls(campaignId, custom ? 'CUSTOM' : tab, custom ? tab : undefined)
      .then((d) => { if (!active) return; d.forEach((r) => histIds.current.add(r.id)); setRolls((m) => ({ ...m, [tab]: m[tab] ? m[tab] : d })); })
      .catch((e) => toast(parseApiError(e).message, 'error'));
    return () => { active = false; };
  }, [campaignId, tab, rolls, toast]);

  const add = useCallback((key, r) => setRolls((m) => ({ ...m, [key]: upsert(m[key], r) })), []);
  const onPublic = useCallback((r) => add('PUBLIC', r), [add]);
  const onPrivate = useCallback((r) => add('GM_PRIVATE', r), [add]);
  const onCustom = useCallback((r) => r.customChannelId && add(r.customChannelId, r), [add]);
  useCampaignTopic(campaignId, 'rolls', onPublic);
  useStompDestination('/user/queue/gm-rolls', onPrivate, isMaster);
  useStompDestination('/user/queue/rolls', onCustom, isMaster || channels.length > 0);

  async function reveal(r) {
    try {
      const res = await revealRoll(campaignId, r.id);
      add(tab, { ...r, ...res, revealed: true });
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    }
  }

  async function clearHistory() {
    const where = tab === 'PUBLIC' ? 'Público' : tab === 'GM_PRIVATE' ? 'Privado do Mestre' : current?.name;
    if (!(await ask({ title: 'Limpar histórico', confirmLabel: 'Apagar tudo', message: `Apagar TODO o histórico do canal "${where}"? Não dá para desfazer.` }))) return;
    try {
      const custom = tab !== 'PUBLIC' && tab !== 'GM_PRIVATE';
      await clearRollHistory(campaignId, custom ? 'CUSTOM' : tab, custom ? tab : undefined);
      setRolls((m) => ({ ...m, [tab]: [] }));
      toast('Histórico apagado', 'success');
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    }
  }

  const canEdit = (r) => isMaster || r.actorId === user?.userId;
  const edited = (r) => { add(tab, r); setEditing(null); };

  async function remove(c) {
    if (!(await ask({ title: 'Apagar canal', confirmLabel: 'Apagar', message: `Apagar o canal "${c.name}" e todas as suas rolagens?` }))) return;
    try {
      await deleteRollChannel(campaignId, c.id);
      setChannels((l) => l.filter((x) => x.id !== c.id));
      setTab('PUBLIC');
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    }
  }

  function saved(c) {
    setChannels((l) => (l.some((x) => x.id === c.id) ? l.map((x) => (x.id === c.id ? c : x)) : [...l, c]));
    setForm(null);
    setTab(c.id);
  }

  const q = filter.trim().toLowerCase();
  const match = useMemo(
    () => (r) => !q || `${r.purpose ?? ''} ${r.characterName ?? ''} ${r.actorName ?? ''} ${r.sourceName ?? ''}`.toLowerCase().includes(q),
    [q],
  );
  const list = (rolls[tab] ?? []).filter(match);
  const [latest, ...history] = list;
  const current = channels.find((c) => c.id === tab);
  const canReveal = isMaster && tab !== 'PUBLIC';
  const tabs = [['PUBLIC', 'Público'], ...(isMaster ? [['GM_PRIVATE', 'Privado do Mestre']] : []), ...channels.map((c) => [c.id, c.name])];

  return (
    <div className="flex flex-col gap-4">
      {confirmNode}
      <div role="tablist" aria-label="Canais de rolagem" className="flex flex-wrap items-center gap-2">
        {tabs.map(([k, l]) => (
          <button key={k} type="button" role="tab" aria-selected={tab === k} onClick={() => { setTab(k); setShowHistory(false); }}
            className={tab === k ? 'btn-primary text-xs' : 'btn-ghost text-xs'}>{l}</button>
        ))}
        {isMaster && <button type="button" className="btn-secondary text-xs" onClick={() => setForm('new')}>+ Canal</button>}
      </div>

      {form && (
        <ChannelForm key={form.id ?? 'new'} campaignId={campaignId} channel={form === 'new' ? undefined : form}
          onDone={saved} onCancel={() => setForm(null)} />
      )}
      {isMaster && current && !form && (
        <div className="flex gap-2">
          <button type="button" className="btn-ghost text-xs" onClick={() => setForm(current)}>Editar canal</button>
          <button type="button" className="btn-ghost text-xs" onClick={() => remove(current)}>Apagar canal</button>
        </div>
      )}

      <GmRollForm campaignId={campaignId} tab={tab} />
      <input className="field w-full max-w-sm" placeholder="Filtrar por propósito ou personagem" value={filter}
        onChange={(e) => setFilter(e.target.value)} aria-label="Filtrar rolagens" />

      {isMaster && (rolls[tab]?.length ?? 0) > 0 && (
        <button type="button" className="btn-ghost self-start text-xs" onClick={clearHistory}>Limpar histórico</button>
      )}
      {!latest && <p className="caption">Nenhuma rolagem.</p>}
      {latest && (
        <RollReveal key={latest.id} roll={latest} fresh={!histIds.current.has(latest.id)} onReveal={canReveal && !latest.revealed ? () => reveal(latest) : undefined} />
      )}
      {latest && canEdit(latest) && editing !== latest.id && (
        <button type="button" className="btn-ghost self-start text-xs" onClick={() => setEditing(latest.id)}>Corrigir esta rolagem</button>
      )}
      {latest && editing === latest.id && (
        <EditRollForm campaignId={campaignId} roll={latest} onDone={edited} onCancel={() => setEditing(null)} />
      )}
      {history.length > 0 && (
        <div>
          <button type="button" className="btn-secondary px-3 py-1 text-xs" aria-expanded={showHistory} onClick={() => setShowHistory((s) => !s)}>
            Histórico ({history.length})
          </button>
          {showHistory && (
            <ul className="mt-2 flex flex-col">
              {history.map((r) => (
                <div key={r.id}>
                  <RollRow roll={r} onReveal={canReveal && !r.revealed ? () => reveal(r) : undefined} />
                  {canEdit(r) && editing !== r.id && (
                    <button type="button" className="btn-ghost text-xs" onClick={() => setEditing(r.id)}>Corrigir</button>
                  )}
                  {editing === r.id && <EditRollForm campaignId={campaignId} roll={r} onDone={edited} onCancel={() => setEditing(null)} />}
                </div>
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
