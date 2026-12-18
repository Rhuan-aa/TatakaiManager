import { useCallback, useEffect, useState } from 'react';
import { getTraining, getMartial, getTraitTraining, evolveTrait } from '../../api/characterTechniques';
import { parseApiError } from '../../api/parseApiError';
import { useToast } from '../../contexts/ToastContext';

const TARGETS = {
  STR: 'Força', DEX: 'Destreza', CON: 'Constituição', INT: 'Inteligência', CHA: 'Carisma', MEN: 'Mental',
  HP: 'HP máx.', SP: 'SP máx.', KP: 'PQ máx.', TECHNIQUE: 'Técnica', GRADUATION: 'Graduação', TRAIT: 'Traço/Spec',
};
const STATUS = { PENDING: 'Pendente', CONSOLIDATED: 'Consolidado', APPLIED: 'Aplicado', LOST: 'Perdido', AWAITING: 'Aguardando o Mestre' };
const RARITY = { COMMON: 'Comum', RARE: 'Raro', EPIC: 'Épico', LEGENDARY: 'Lendário', DIVINE: 'Divino' };

function Progress({ label, sub, value, max, ready, aside }) {
  const pct = max > 0 ? Math.min(100, Math.round((value / max) * 100)) : 0;
  return (
    <li className="flex flex-col gap-1">
      <div className="flex flex-wrap items-baseline gap-2">
        <strong>{label}</strong>
        {sub && <span className="hint">{sub}</span>}
        <span className="ml-auto tabular-nums">{value}/{max}</span>
        {ready && <span className="tag-accent tag">Pronto</span>}
        {aside}
      </div>
      <div className="meter" style={{ height: 12 }} role="meter" aria-label={label} aria-valuenow={value} aria-valuemin={0} aria-valuemax={max}>
        <div className="meter-fill" style={{ width: `${pct}%`, '--meter-color': ready ? 'var(--accent)' : 'var(--line)' }} />
      </div>
    </li>
  );
}

function Group({ title, empty, children, count }) {
  return (
    <section className="well flex flex-col gap-2">
      <h4 className="label">{title}</h4>
      {count === 0 ? <p className="hint">{empty}</p> : <ul className="flex flex-col gap-3 text-sm">{children}</ul>}
    </section>
  );
}

/** Aba Treinos: o que está sendo treinado (técnicas, bases, graduações, traços/Specs, atributos) e o livro de treinos. */
export default function TrainingPanel({ sheetId, isMaster, refreshKey }) {
  const toast = useToast();
  const [entries, setEntries] = useState(null);
  const [martial, setMartial] = useState(null);
  const [traits, setTraits] = useState([]);
  const [tick, setTick] = useState(0);

  useEffect(() => {
    let active = true;
    // Cada fonte falha sozinha: o painel mostra o que carregou e avisa do resto
    Promise.allSettled([getTraining(sheetId), getMartial(sheetId), getTraitTraining(sheetId)]).then(([e, m, t]) => {
      if (!active) return;
      setEntries(e.status === 'fulfilled' ? e.value : []);
      setMartial(m.status === 'fulfilled' ? m.value : { arts: [], techniques: [] });
      setTraits(t.status === 'fulfilled' ? t.value : []);
      const failed = [e, m, t].find((r) => r.status === 'rejected');
      if (failed) toast(parseApiError(failed.reason).message, 'error');
    });
    return () => { active = false; };
  }, [sheetId, refreshKey, tick, toast]);

  const evolve = useCallback(async (id) => {
    try { await evolveTrait(sheetId, id); toast('Evolução confirmada.', 'success'); setTick((n) => n + 1); }
    catch (err) { toast(parseApiError(err).message, 'error'); }
  }, [sheetId, toast]);

  if (!entries || !martial) return <div className="skeleton h-12 w-full" />;

  const artName = Object.fromEntries(martial.arts.map((a) => [a.id, a.artName]));
  const learning = martial.techniques.filter((t) => t.state === 'IN_TRAINING');
  const arts = martial.arts.filter((a) => a.status === 'ACTIVE' && a.graduationCost != null);
  const pending = entries.filter((e) => e.status === 'PENDING');
  const pendingByTarget = pending.reduce((acc, e) => ({ ...acc, [e.target]: (acc[e.target] ?? 0) + e.gain }), {});

  return (
    <div className="flex flex-col gap-4">
      <div className="grid gap-3 lg:grid-cols-2">
        <Group title="Técnicas e bases em treino" count={learning.length} empty="Nenhuma técnica ou base sendo aprendida.">
          {learning.map((t) => (
            <Progress key={t.id} label={t.name} value={t.trainingProgress} max={t.trainingPoints}
              sub={`${t.kind === 'BASE' ? 'Base' : 'Técnica'} · ${artName[t.characterArtId] ?? 'Avulsa'}`}
              ready={t.trainingProgress >= t.trainingPoints} />
          ))}
        </Group>
        <Group title="Graduação das artes" count={arts.length} empty="Nenhuma arte ativa com graduação a treinar.">
          {arts.map((a) => (
            <Progress key={a.id} label={a.artName} sub="Próxima graduação" value={a.graduationPoints} max={a.graduationCost}
              ready={a.graduationPoints >= a.graduationCost} />
          ))}
        </Group>
        <Group title="Traços e Specs" count={traits.length} empty="Nenhum traço ou Spec em treino. Agende um treino de Traço/Spec na Agenda.">
          {traits.map((t) => (
            <Progress key={t.id} label={t.name}
              sub={t.fromRarity ? `${RARITY[t.fromRarity]} → próxima raridade` : 'Aquisição'}
              value={t.points} max={t.cost ?? t.points} ready={t.ready}
              aside={isMaster && t.ready && (
                <button type="button" className="btn-primary px-2 py-1 text-xs" onClick={() => evolve(t.id)}
                  title="Confirma que o Requisito de Evolução foi cumprido">Confirmar evolução</button>
              )} />
          ))}
        </Group>
        <Group title="Atributos e recursos (até o Repouso)" count={Object.keys(pendingByTarget).length}
          empty="Nada pendente: os ganhos entram no próximo Repouso.">
          {Object.entries(pendingByTarget).map(([k, v]) => (
            <li key={k} className="flex items-center gap-2"><strong>{TARGETS[k] ?? k}</strong><span className="tag-accent tag">+{v}</span></li>
          ))}
        </Group>
      </div>
      <details>
        <summary className="label cursor-pointer">Livro de treinos ({entries.length})</summary>
        {entries.length === 0
          ? <p className="hint mt-2">Nenhum treino ainda. Agende Treino e Repouso na Agenda do TimeSkip.</p>
          : (
            <ul className="mt-2 flex flex-col gap-1 text-sm">
              {[...entries].reverse().slice(0, 40).map((e) => (
                <li key={e.id} className="flex flex-wrap items-center gap-2">
                  <span className="tag">Dia {e.dayNumber}</span>
                  <strong>{TARGETS[e.target] ?? e.target}</strong>
                  <span>+{e.gain}</span>
                  {!e.full && <span className="tag">Parcial</span>}
                  <span className={e.status === 'PENDING' ? 'tag-accent tag' : 'tag'}>{STATUS[e.status]}</span>
                  {e.note && <span className="text-fine opacity-70">{e.note}</span>}
                </li>
              ))}
            </ul>
          )}
      </details>
    </div>
  );
}
