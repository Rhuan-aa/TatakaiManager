import { useCallback, useEffect, useState } from 'react';
import { listAffinities, setAffinity, setAffinityVisible } from '../../api/npcs';
import { listMembers } from '../../api/campaigns';
import { parseApiError } from '../../api/parseApiError';
import { useToast } from '../../contexts/ToastContext';

function Bar({ level }) {
  return (
    <div className="meter" style={{ height: 14 }} role="meter" aria-valuenow={level} aria-valuemin={0} aria-valuemax={10}>
      <div className="meter-fill" style={{ width: `${level * 10}%`, '--meter-color': 'var(--accent)' }} />
    </div>
  );
}

/** Afinidade 0–10 com o NPC: o Mestre ajusta por jogador e libera a barra; o jogador vê só a própria (se liberada). */
export default function AffinityBar({ campaignId, npcId, isMaster, userId }) {
  const toast = useToast();
  const [data, setData] = useState(null);
  const [players, setPlayers] = useState([]);

  const load = useCallback(async () => {
    try { setData(await listAffinities(campaignId)); } catch (err) { toast(parseApiError(err).message, 'error'); }
  }, [campaignId, toast]);
  useEffect(() => { load(); }, [load]);
  useEffect(() => {
    if (!isMaster) return undefined;
    let active = true;
    listMembers(campaignId).then((m) => active && setPlayers(m.filter((x) => x.role === 'PLAYER'))).catch(() => {});
    return () => { active = false; };
  }, [campaignId, isMaster]);

  async function run(fn) {
    try { setData(await fn()); } catch (err) { toast(parseApiError(err).message, 'error'); }
  }

  if (!data) return null;
  const shown = data.visibleNpcIds.includes(npcId);
  const levelOf = (uid) => data.rows.find((r) => r.npcId === npcId && r.userId === uid)?.level ?? 0;

  if (!isMaster) {
    if (!shown) return <p className="hint">O Mestre ainda não liberou a afinidade com este NPC.</p>;
    return (
      <section className="panel p-4">
        <h3 className="panel-title mb-2">Afinidade</h3>
        <Bar level={levelOf(userId)} />
        <p className="hint mt-1">{levelOf(userId)} / 10</p>
      </section>
    );
  }
  return (
    <section className="panel p-4">
      <div className="mb-2 flex items-center gap-3">
        <h3 className="panel-title flex-1">Afinidade</h3>
        <label className="flex items-center gap-1 text-xs">
          <input type="checkbox" checked={shown} onChange={(e) => run(() => setAffinityVisible(campaignId, npcId, e.target.checked))} />
          Jogadores veem a própria barra
        </label>
      </div>
      {players.length === 0 && <span className="text-fine">Sem jogadores na campanha</span>}
      <ul className="flex flex-col gap-2">
        {players.map((p) => (
          <li key={p.userId} className="flex items-center gap-2 text-sm">
            <span className="w-28 truncate font-bold">{p.name}</span>
            <div className="flex-1"><Bar level={levelOf(p.userId)} /></div>
            <input type="number" min={0} max={10} aria-label={`Afinidade de ${p.name}`} className="field m-0 w-16 px-1 py-0"
              value={levelOf(p.userId)}
              onChange={(e) => run(() => setAffinity(campaignId, npcId, p.userId, Math.max(0, Math.min(10, Number(e.target.value) || 0))))} />
          </li>
        ))}
      </ul>
      <p className="hint mt-1">Sem efeito de regra: serve para o Mestre acompanhar a relação.</p>
    </section>
  );
}
