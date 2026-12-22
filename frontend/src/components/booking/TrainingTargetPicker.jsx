import { useEffect, useMemo, useRef, useState } from 'react';
import { listArts, getArt, listKnowledge, listSpecs, listTraits } from '../../api/catalog';
import { learnMove, learnLoose, requestArt } from '../../api/characterTechniques';
import { parseApiError } from '../../api/parseApiError';
import { useToast } from '../../contexts/ToastContext';

const GRAD_ORDER = { BEGINNER: 0, INTERMEDIATE: 1, MASTER: 2 };
const GRAD_LABEL = { BEGINNER: 'Iniciante', INTERMEDIATE: 'Intermediário', MASTER: 'Mestre' };
const MASTERY_LABEL = { SKETCH: 'Esboço', UNCORRECTED: 'Não Corrigida', STANDARD: 'Padrão', IMPROVED: 'Melhorada', SPECIALIZED: 'Especializada', MASTERED: 'Masterizada' };
const norm = (s) => (s ?? '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();

/**
 * Pop-up do alvo de treino solo, com itens do CATÁLOGO (não só o que a ficha já tem).
 * area: ARTS (arte → técnica/base ou graduação), TRAITS (traço do catálogo) ou SPEC (texto livre).
 * Escolher algo que a ficha ainda não tem cria o pedido de aprendizado (o Mestre libera; o treino só rende depois).
 * onPick recebe { trainingTarget, techniqueId?, characterArtId?, characterTraitId?, description?, label }.
 */
export default function TrainingTargetPicker({ area, open, onClose, onPick, campaignId, sheetId, mySheetArts, myTechniques, myTraits }) {
  const toast = useToast();
  const ref = useRef(null);
  const [q, setQ] = useState('');
  const [arts, setArts] = useState([]);
  const [traits, setTraits] = useState([]);
  const [art, setArt] = useState(null); // arte do catálogo aberta (detalhe)
  const [spec, setSpec] = useState('');
  const [specs, setSpecs] = useState([]);
  const [knowledge, setKnowledge] = useState([]);
  const [kn, setKn] = useState(null); // conhecimento escolhido, aguardando o material
  const [material, setMaterial] = useState('1');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    const d = ref.current;
    if (!d) return;
    if (open && !d.open) d.showModal();
    if (!open && d.open) d.close();
  }, [open]);

  useEffect(() => {
    if (!open) return;
    setQ(''); setArt(null); setSpec(''); setError(''); setKn(null);
    const load = area === 'ARTS' ? listArts(campaignId).then(setArts) : area === 'TRAITS' ? listTraits(campaignId).then(setTraits)
      : area === 'SPEC' ? listSpecs(campaignId).then(setSpecs) : area === 'KNOWLEDGE' ? listKnowledge().then(setKnowledge) : Promise.resolve();
    load.catch((e) => setError(parseApiError(e).message));
  }, [open, area, campaignId]);

  const mineByCatalogId = useMemo(() => Object.fromEntries((mySheetArts ?? []).map((a) => [a.artId, a])), [mySheetArts]);
  const filter = (list, key = 'name') => list.filter((x) => !q || norm(x[key]).includes(norm(q)));

  async function openArt(a) {
    setError(''); setQ('');
    try { setArt(await getArt(a.id)); } catch (e) { setError(parseApiError(e).message); }
  }

  const done = (pick) => { onPick(pick); onClose(); };

  async function pickMove(kind, m) {
    const mine = mineByCatalogId[art.id];
    const have = (myTechniques ?? []).find((t) => t.name === m.name && t.kind === kind
      && (mine ? t.characterArtId === mine.id : !t.characterArtId));
    const label = `${kind === 'BASE' ? 'Base' : 'Técnica'}: ${m.name} (${art.name})`;
    if (have) return done({ trainingTarget: 'TECHNIQUE', techniqueId: have.id, label });
    setBusy(true); setError('');
    try {
      // Ainda não tem: cria o pedido de aprendizado (Mestre libera). Com a arte ativa vai pela arte; senão como avulsa.
      const res = mine?.status === 'ACTIVE'
        ? await learnMove(sheetId, { characterArtId: mine.id, kind, name: m.name })
        : await learnLoose(sheetId, { artId: art.id, kind, name: m.name });
      const created = res.techniques.find((t) => t.name === m.name && t.kind === kind
        && (mine?.status === 'ACTIVE' ? t.characterArtId === mine.id : !t.characterArtId));
      if (!created) throw new Error('pedido não encontrado');
      toast('Pedido de aprendizado enviado ao Mestre. O treino rende quando ele liberar.', 'info');
      done({ trainingTarget: 'TECHNIQUE', techniqueId: created.id, label: `${label} (pedido)` });
    } catch (e) {
      setError(e.response ? parseApiError(e).message : 'Não foi possível pedir o aprendizado.');
    } finally { setBusy(false); }
  }

  // Aprendizagem: 6 treinos no dojo; se a ficha ainda não tem a arte, o pedido nasce junto com a reserva.
  async function learnArt() {
    const label = `Aprendizagem: ${art.name}`;
    if (mine) return done({ trainingTarget: 'ART', characterArtId: mine.id, label: mine.status === 'REQUESTED' ? `${label} (pedido)` : label });
    setBusy(true); setError('');
    try {
      const res = await requestArt(sheetId, art.id, true);
      const created = res.arts.find((a) => a.artId === art.id);
      if (!created) throw new Error('pedido não encontrado');
      toast('Pedido da arte enviado ao Mestre. O treino rende quando ele liberar.', 'info');
      done({ trainingTarget: 'ART', characterArtId: created.id, label: `${label} (pedido)` });
    } catch (e) {
      setError(e.response ? parseApiError(e).message : 'Não foi possível pedir a arte.');
    } finally { setBusy(false); }
  }

  const mine = art ? mineByCatalogId[art.id] : null;
  const items = art ? [
    ...(art.bases ?? []).map((b) => ({ ...b, kind: 'BASE' })),
    ...(art.techniques ?? []).map((t) => ({ ...t, kind: 'TECHNIQUE' })),
    ...(art.borrowed ?? []).map((t) => ({ ...t, kind: 'TECHNIQUE', borrowedFrom: t.art })),
  ].sort((a, b) => (GRAD_ORDER[a.graduation] ?? 9) - (GRAD_ORDER[b.graduation] ?? 9)) : [];

  const title = area === 'ARTS' ? (art ? art.name : 'Escolha a arte marcial') : area === 'TRAITS' ? 'Escolha o traço' : 'Spec a treinar';

  return (
    <dialog ref={ref} className="pick-dialog panel m-auto w-[min(640px,calc(100vw-32px))] p-0 text-[var(--text)] backdrop:bg-black/70"
      onCancel={(e) => { e.preventDefault(); onClose(); }}>
      <div className="flex max-h-[80vh] flex-col gap-3 p-4">
        <div className="flex items-center justify-between gap-2">
          <h3 className="pick-title">{title}</h3>
          <div className="flex gap-2">
            {art && <button type="button" className="btn-secondary px-2 py-1 text-xs" onClick={() => { setArt(null); setQ(''); }}>Voltar</button>}
            <button type="button" className="btn-secondary px-2 py-1 text-xs" onClick={onClose}>Fechar</button>
          </div>
        </div>
        {error && <p className="pick-note" role="alert">{error}</p>}

        {area !== 'SPEC' && (
          <input type="search" value={q} onChange={(e) => setQ(e.target.value)} className="field text-sm"
            placeholder={art ? 'Buscar técnica ou base…' : 'Buscar…'} aria-label="Buscar" />
        )}

        {area === 'ARTS' && !art && (
          <ul className="flex flex-col gap-1 overflow-y-auto">
            {filter(arts).map((a, i) => {
              const m = mineByCatalogId[a.id];
              return (
                <li key={a.id}>
                  <button type="button" style={{ '--i': i }} className="pick-item" onClick={() => openArt(a)}>
                    <span>{a.name}</span>
                    <span className="pick-tag">{m ? (m.status === 'ACTIVE' ? `na ficha · ${GRAD_LABEL[m.graduation] ?? ''}` : m.status === 'LEARNING' ? 'aprendendo' : 'pedida') : 'não adquirida'}</span>
                  </button>
                </li>
              );
            })}
            {!arts.length && <li className="hint">Nenhuma arte no catálogo.</li>}
          </ul>
        )}

        {area === 'ARTS' && art && (
          <div className="flex min-h-0 flex-col gap-2">
            {mine?.status === 'ACTIVE' && mine.graduationCost != null && (
              <button type="button" className="pick-item"
                onClick={() => done({ trainingTarget: 'GRADUATION', characterArtId: mine.id, label: `Graduação: ${art.name}` })}>
                <span>Treino de graduação</span>
                <span className="pick-tag">{mine.graduationPoints}/{mine.graduationCost} pts</span>
              </button>
            )}
            {(!mine || mine.status !== 'ACTIVE') && (
              <button type="button" disabled={busy} className="pick-item" onClick={learnArt}>
                <span>{mine ? 'Treino de aprendizagem' : 'Aprender esta arte (pedido ao Mestre)'}</span>
                <span className="pick-tag">{mine ? (mine.status === 'REQUESTED' ? 'pedida' : 'aprendendo') : '6 treinos no dojo'}</span>
              </button>
            )}
            <ul className="flex flex-col gap-1 overflow-y-auto">
              {filter(items).map((m, i) => {
                const have = (myTechniques ?? []).find((t) => t.name === m.name && t.kind === m.kind
                  && (mine ? t.characterArtId === mine.id : !t.characterArtId));
                return (
                  <li key={`${m.kind}:${m.name}:${m.graduation}`}>
                    <button type="button" disabled={busy} style={{ '--i': i }} className="pick-item"
                      onClick={() => pickMove(m.kind, m)}>
                      <span>{m.kind === 'BASE' ? 'Base' : 'Técnica'} · {m.name}{m.borrowedFrom ? ` (de ${m.borrowedFrom})` : ''}</span>
                      <span className="pick-tag">
                        {GRAD_LABEL[m.graduation] ?? ''} · {have ? (have.state === 'REQUESTED' ? 'pedida' : have.state === 'IN_TRAINING' ? `aprendendo ${have.trainingProgress}/${have.trainingPoints}` : `maestria ${MASTERY_LABEL[have.mastery] ?? have.mastery}`) : 'pedir aprendizado'}
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
          </div>
        )}

        {area === 'TRAITS' && (
          <ul className="flex flex-col gap-1 overflow-y-auto">
            {filter(traits).sort((a, b) => Number(!!myTraits?.find((t) => t.name === b.name)) - Number(!!myTraits?.find((t) => t.name === a.name))).map((t, idx) => {
              const have = (myTraits ?? []).find((x) => x.name === t.name);
              return (
                <li key={t.id}>
                  <button type="button" style={{ '--i': idx }} className="pick-item"
                    onClick={() => done(have
                      ? { trainingTarget: 'TRAIT', characterTraitId: have.id, label: `Traço: ${t.name}` }
                      : { trainingTarget: 'TRAIT', description: t.name, label: `Traço: ${t.name} (pedido)` })}>
                    <span>{t.name}</span>
                    <span className="pick-tag">{have ? 'na ficha' : 'não adquirido'}</span>
                  </button>
                </li>
              );
            })}
          </ul>
        )}

        {area === 'KNOWLEDGE' && !kn && (
          <ul className="flex flex-col gap-1 overflow-y-auto">
            {filter(knowledge).map((k, i) => (
              <li key={k.key}>
                <button type="button" style={{ '--i': i }} className="pick-item" onClick={() => setKn(k)}>
                  <span>{k.name}{k.restricted ? ' (R)' : ''}</span>
                  <span className="pick-tag">{k.area}</span>
                </button>
              </li>
            ))}
          </ul>
        )}

        {area === 'KNOWLEDGE' && kn && (
          <div className="flex flex-col gap-2">
            <strong className="panel-title">{kn.name}</strong>
            <label className="label" htmlFor="kn-material">Material de estudo (nível)</label>
            <select id="kn-material" className="field text-sm" value={material} onChange={(e) => setMaterial(e.target.value)}>
              <option value="1">Básico</option><option value="2">Intermediário</option>
              <option value="3">Avançado</option><option value="4">Especialista</option>
            </select>
            <p className="pick-note">Sozinho você estuda por material (1 ponto se for do nível a alcançar ou maior). Com um professor, escolha a interação dele na Agenda.</p>
            <button type="button" className="btn-primary self-start px-3 py-1 text-xs"
              onClick={() => done({ trainingTarget: 'KNOWLEDGE', knowledgeKey: kn.key, materialLevel: Number(material), label: `Estudo: ${kn.name}` })}>
              Estudar
            </button>
          </div>
        )}

        {area === 'SPEC' && (
          <ul className="flex max-h-60 flex-col gap-1 overflow-y-auto">
            {filter(specs).map((sp, idx) => {
              const have = (myTraits ?? []).find((x) => x.kind === 'SPEC' && x.name === sp.name);
              return (
                <li key={sp.key}>
                  <button type="button" style={{ '--i': idx }} className="pick-item"
                    onClick={() => done(have
                      ? { trainingTarget: 'TRAIT', characterTraitId: have.id, label: `Spec: ${sp.name}` }
                      : { trainingTarget: 'TRAIT', description: sp.name, label: `Spec: ${sp.name} (pedido)` })}>
                    <span>{sp.name}</span><span className="pick-tag">{have ? 'na ficha' : 'não adquirida'}</span>
                  </button>
                </li>
              );
            })}
          </ul>
        )}

        {area === 'SPEC' && (
          <div className="flex flex-col gap-2">
            <label className="label" htmlFor="spec-name">Nome da Spec</label>
            <input id="spec-name" className="field text-sm" maxLength={90} value={spec} onChange={(e) => setSpec(e.target.value)} />
            <p className="pick-note">Fora do catálogo? Escreva o nome. O Mestre confere ao evoluir.</p>
            <button type="button" className="btn-primary self-start px-3 py-1 text-xs" disabled={!spec.trim()}
              onClick={() => done({ trainingTarget: 'TRAIT', description: spec.trim(), label: `Spec: ${spec.trim()}` })}>
              Usar esta Spec
            </button>
          </div>
        )}
      </div>
    </dialog>
  );
}
