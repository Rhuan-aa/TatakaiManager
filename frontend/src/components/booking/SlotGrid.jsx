import { DIDACTICS_LABEL } from '../npc/DidacticsFields';
import { useCallback, useEffect, useState } from 'react';
import { listBookings, createBooking, cancelBooking } from '../../api/bookings';
import { listSheets, getSheet } from '../../api/characterSheets';
import { getArt, listKnowledge } from '../../api/catalog';
import { AreaOptions } from '../ui/GroupedOptions';
import { getMartial, learnMove } from '../../api/characterTechniques';
import { listTimeSkipActivities } from '../../api/timeSkipActivities';
import { parseApiError } from '../../api/parseApiError';
import { useAuth } from '../../contexts/AuthContext';
import { listSubmissions, submitTimeSkip, reopenSubmission } from '../../api/timeskips';
import { useWebSocket, useCampaignTopic } from '../../hooks/useWebSocket';
import { EmptyState } from '../../components/layout/AppShell';
import { useToast } from '../../contexts/ToastContext';
import Icon from '../ui/Icon';
import TrainingTargetPicker from './TrainingTargetPicker';

const SLOTS = [1, 2, 3, 4];
const SLOTS_PER_DAY = 4;
// Slot extra do dia: ações de custo zero, uma por jogador por dia (no Período Ocioso, só conversa rápida com NPC)
const EXTRA_SLOT = 5;
const COLUMNS = [...SLOTS, EXTRA_SLOT];

const SOLO_TYPES = [
  { value: 'TREINO', label: 'Treino' },
  { value: 'ESTUDO', label: 'Estudo' },
  { value: 'ACAO_GERAL', label: 'Ação geral' },
  { value: 'REPOUSO', label: 'Repouso' },
  { value: 'FORJA', label: 'Forja' },
];

// Treino (F4a): alvo de atributo/recurso ou técnica da ficha; Repouso: qualidade.
const TRAINING_TARGETS = [
  ['STR', 'Força'], ['DEX', 'Destreza'], ['CON', 'Constituição'], ['INT', 'Inteligência'], ['CHA', 'Carisma'],
  ['MEN', 'Mental'], ['HP', 'HP máx.'], ['SP', 'SP máx.'], ['KP', 'PQ máx.'],
];
const REST_QUALITIES = [
  ['PRECARIOUS', 'Precário (d6)'], ['SIMPLE', 'Simples (d8)'], ['COMFORTABLE', 'Confortável (d10)'], ['TREATED', 'Tratado (d12)'],
];
const targetLabel = (t) => TRAINING_TARGETS.find(([k]) => k === t)?.[1] ?? ({ TECHNIQUE: 'Técnica', GRADUATION: 'Graduação', TRAIT: 'Traço/Spec', ART: 'Aprendizagem', KNOWLEDGE: 'Estudo' }[t] ?? t);
const emptySoloForm = () => ({ option: 'fixed:TREINO', description: '', target: 'STR', quality: 'SIMPLE', pick: null });

const soloLabel = (type) => SOLO_TYPES.find((t) => t.value === type)?.label ?? type;

// Rótulo de um agendamento solo: atividade customizada do TimeSkip (se houver) ou
// um dos tipos fixos (Treino/Estudo/Ação geral).
const bookingSoloLabel = (b) => b.activityName
  ?? (b.trainingTarget ? `Treino · ${targetLabel(b.trainingTarget)}`
    : b.restQuality ? `Repouso · ${REST_QUALITIES.find(([k]) => k === b.restQuality)?.[1] ?? ''}`
      : soloLabel(b.soloActivityType));

const FIXED_OPTION_PREFIX = 'fixed:';
const CUSTOM_OPTION_PREFIX = 'custom:';

// Alvo de treino da interação: o ligado a ela ou o implícito pelo tipo (Aula = técnica, Sensei = graduação).
function itTarget(it) {
  return it.trainingTarget || (it.type === 'Aula' ? 'TECHNIQUE' : it.type === 'Sensei' ? 'GRADUATION' : null);
}

const TRAIT_NEW = 'NEW';
const targetLabelFull = (t) => { const l = TRAINING_TARGETS.find(([k]) => k === t)?.[1]; return l ? `Atributo/recurso: ${l}` : null; };

// Submenu de golpes por arte (técnicas e bases que o lutador tem ou está aprendendo); sem arte = avulsas.
const GRADUATIONS = ['BEGINNER', 'INTERMEDIATE', 'MASTER'];
const NEW_TECH_PREFIX = 'NEW:';

function TechniqueOptions({ techniques, artNames, prefix = '' }) {
  const groups = {};
  techniques.forEach((t) => {
    const g = artNames[t.characterArtId] ?? 'Avulsas';
    (groups[g] = groups[g] ?? []).push(t);
  });
  return Object.entries(groups).map(([g, list]) => (
    <optgroup key={g} label={g}>
      {list.map((t) => (
        <option key={t.id} value={`${prefix}${t.id}`}>
          {t.kind === 'BASE' ? 'Base' : 'Técnica'} · {t.name}{t.state === 'IN_TRAINING' ? ' (aprendendo)' : t.state === 'REQUESTED' ? ' (pedida)' : ''}
        </option>
      ))}
    </optgroup>
  ));
}

function TraitOptions({ traits, prefix = '' }) {
  return (
    <optgroup label="Traços e Specs">
      {traits.map((tr) => <option key={tr.id} value={`${prefix}${tr.id}`}>Traço · {tr.name}</option>)}
      <option value={`${prefix}${TRAIT_NEW}`}>Spec / traço novo (nome nos detalhes)…</option>
    </optgroup>
  );
}

function SlotGridSkeleton() {
  return (
    <div className="mt-4 space-y-3">
      {Array.from({ length: 3 }).map((_, r) => (
        <div key={r} className="flex items-center gap-3">
          <div className="skeleton h-7 w-7 shrink-0" />
          <div className="skeleton h-4 w-24 shrink-0" />
          <div className="ml-auto flex gap-2">
            {COLUMNS.map((s) => (
              <div key={s} className="skeleton h-9 w-24" />
            ))}
          </div>
        </div>
      ))}
    </div>
  );
}

// Visual: preenchimento "meu" (acento suave) vs. dos outros (painel)

/** Agendamento como recorte de papel: faixa de cor pelo tipo, custo em losangos, selo "Você". */
function Cut({ title, cost, who, note, mine, solo, cont, children }) {
  return (
    <div className={`cut${solo ? ' is-solo' : ''}${mine ? ' is-mine' : ' is-other'}${cont ? ' is-cont' : ''}`}>
      <div className="cut-in">
        {mine && !cont && <span className="cut-stamp">Você</span>}
        <p className="cut-title">{title}{cont ? ' · continua' : ''}</p>
        {!cont && cost > 0 && (
          <span className="cut-pips" title={`${cost} pts de ócio`} aria-label={`${cost} pontos de ócio`}>
            {Array.from({ length: Math.min(cost, 12) }, (_, i) => <i key={i} />)}
          </span>
        )}
        {note && !cont && <p className="cut-note">{note}</p>}
        {who && <p className="cut-who">{who}</p>}
        {children}
      </div>
    </div>
  );
}

const slotKey = (day, npcId, slot) => `${day}:${npcId}:${slot}`;

export default function SlotGrid({ campaignId, timeSkip, npcs, activitiesVersion, isMaster }) {
  // Slots do dia e número do slot extra vêm do TimeSkip (1..12 slots; extra = 5 ou slots + 1): sombreia as constantes do módulo
  const perDay = timeSkip.slotsPerDay ?? SLOTS_PER_DAY;
  const EXTRA_SLOT = timeSkip.extraSlot ?? Math.max(5, perDay + 1);
  const COLUMNS = [...Array.from({ length: perDay }, (_, i) => i + 1), EXTRA_SLOT];
  const slotLabel = (slot) => (slot === EXTRA_SLOT ? 'Extra' : `Slot ${slot}`);
  // Cada ponto de ócio ocupa um slot: uma reserva de custo N cobre [slot, slot+N-1]
  const bookingEnd = (b) =>
    b.slotNumber === EXTRA_SLOT ? EXTRA_SLOT : b.slotNumber + Math.max(b.idlePointCost ?? 1, 1) - 1;
  const covers = (b, slot) => b.slotNumber <= slot && slot <= bookingEnd(b);
  // Uma ação cabe no slot? Custo zero só no extra; as demais precisam caber até o último slot do dia
  const fits = (slot, cost) => (slot === EXTRA_SLOT ? cost === 0 : cost > 0 && slot + cost - 1 <= perDay);
  const { user } = useAuth();
  const toast = useToast();
  const [bookings, setBookings] = useState({});
  const [soloBookings, setSoloBookings] = useState({});
  const [customActivities, setCustomActivities] = useState([]);
  const [day, setDay] = useState(timeSkip.currentDay);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actionError, setActionError] = useState('');
  const [activeCell, setActiveCell] = useState(null);
  const [soloForm, setSoloForm] = useState(emptySoloForm);
  const [lessonTech, setLessonTech] = useState('');
  const [senseiArt, setSenseiArt] = useState('');
  const [myArts, setMyArts] = useState([]);
  const [artNames, setArtNames] = useState({});
  const [myTraits, setMyTraits] = useState([]);
  const [lessonTrait, setLessonTrait] = useState('');
  const [lessonKnowledge, setLessonKnowledge] = useState('');
  const [knowledgeList, setKnowledgeList] = useState([]);
  useEffect(() => { listKnowledge().then(setKnowledgeList).catch(() => {}); }, []);
  const [mySheetId, setMySheetId] = useState(null);
  const [allArts, setAllArts] = useState([]);
  // Interação de uma arte só aceita técnicas e bases dela; sem arte, vale qualquer uma
  const lessonArtOk = (t, its) => its.some((it) => !it.artId || allArts.find((x) => x.id === t?.characterArtId)?.artId === it.artId);
  const [allTechniques, setAllTechniques] = useState([]);
  const [pickerArea, setPickerArea] = useState(null);

  // Catálogo das minhas artes ativas: a aula com NPC também ensina técnica que a ficha ainda não tem
  const [artCatalog, setArtCatalog] = useState({});
  useEffect(() => {
    let active = true;
    Promise.all(allArts.filter((a) => a.status === 'ACTIVE').map((a) => getArt(a.artId)))
      .then((list) => active && setArtCatalog(Object.fromEntries(list.map((a) => [a.id, a]))))
      .catch(() => {});
    return () => { active = false; };
  }, [allArts]);
  // Até a próxima graduação (o Mestre só aprova essas depois de graduar a arte)
  const newLessonTechs = (it) => allArts
    .filter((a) => a.status === 'ACTIVE' && (!it.artId || a.artId === it.artId))
    .map((a) => ({
      art: a,
      names: [...(artCatalog[a.artId]?.techniques ?? []), ...(artCatalog[a.artId]?.borrowed ?? [])]
        .filter((m) => GRADUATIONS.indexOf(m.graduation) <= GRADUATIONS.indexOf(a.graduation) + 1
          && !allTechniques.some((t) => t.characterArtId === a.id && t.kind === 'TECHNIQUE' && t.name === m.name))
        .map((m) => m.name),
    }))
    .filter((g) => g.names.length);

  // Técnicas da minha ficha (alvo de treino). Sem ficha: lista vazia.
  useEffect(() => {
    let active = true;
    listSheets(campaignId)
      .then((sheets) => sheets.find((sh) => sh.ownerUserId === user?.userId))
      .then((mine) => {
        if (mine) setMySheetId(mine.id);
        if (mine) getSheet(mine.id).then((s) => active && setMyTraits(s.traits ?? [])).catch(() => {});
        return mine ? getMartial(mine.id) : null;
      })
      .then((m) => {
        if (!active || !m) return;
        setAllArts(m.arts);
        setAllTechniques(m.techniques);
        setArtNames(Object.fromEntries(m.arts.map((a) => [a.id, a.artName])));
        setMyArts(m.arts.filter((a) => a.status === 'ACTIVE' && a.graduationCost != null));
      })
      .catch(() => {});
    return () => { active = false; };
  }, [campaignId, user?.userId]);

  const isActive = timeSkip.status === 'ACTIVE';
  const isPastDay = timeSkip.mode !== 'TIMESKIP' && day < timeSkip.currentDay;
  // Envio para aprovação (só TimeSkip, só jogador): PENDING/APPROVED travam a agenda
  const usesSubmission = timeSkip.mode === 'TIMESKIP' && !isMaster;
  const [mySubmission, setMySubmission] = useState(null);
  const [submissionTick, setSubmissionTick] = useState(0);
  const [submissionBusy, setSubmissionBusy] = useState(false);
  const onCampaignMsg = useCallback((msg) => {
    if (msg?.type === 'TIMESKIP') setSubmissionTick((t) => t + 1);
  }, []);
  useCampaignTopic(campaignId, 'campaign', onCampaignMsg);
  useEffect(() => {
    if (!usesSubmission) return undefined;
    let active = true;
    listSubmissions(timeSkip.id)
      .then((list) => { if (active) setMySubmission(list.find((s) => s.userId === user?.userId) ?? null); })
      .catch(() => {});
    return () => { active = false; };
  }, [usesSubmission, timeSkip.id, user?.userId, submissionTick]);
  const subStatus = mySubmission?.status ?? null;
  const submissionLocked = usesSubmission && (subStatus === 'PENDING' || subStatus === 'APPROVED');
  const canBook = isActive && !isPastDay && !submissionLocked;

  async function handleSubmission(action) {
    setActionError('');
    setSubmissionBusy(true);
    try {
      if (action === 'submit') {
        setMySubmission(await submitTimeSkip(timeSkip.id));
        toast('Enviado para aprovação do Mestre.');
      } else {
        await reopenSubmission(timeSkip.id);
        setMySubmission(null);
        toast('Agenda reaberta para edição.');
      }
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    } finally {
      setSubmissionBusy(false);
    }
  }

  useEffect(() => {
    setDay(timeSkip.currentDay);
  }, [timeSkip.id, timeSkip.currentDay]);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    (async () => {
      try {
        const list = await listBookings(campaignId, timeSkip.id);
        if (!active) return;
        const keyed = {};
        const solo = {};
        for (const b of list) {
          if (b.npcId) keyed[slotKey(b.dayNumber, b.npcId, b.slotNumber)] = b;
          else solo[b.id] = b;
        }
        setBookings(keyed);
        setSoloBookings(solo);
      } catch (err) {
        if (active) setError(parseApiError(err).message);
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [campaignId, timeSkip.id]);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const list = await listTimeSkipActivities(campaignId, timeSkip.id);
        if (active) setCustomActivities(list);
      } catch {
        // Catálogo de atividades customizadas é um complemento; falha aqui não
        // deve travar a grade de agendamento (os tipos fixos continuam disponíveis).
      }
    })();
    return () => {
      active = false;
    };
  }, [campaignId, timeSkip.id, activitiesVersion]);

  const handleSlotUpdate = useCallback(
    (msg) => {
      if (msg.timeSkipId !== timeSkip.id) return;

      if (!msg.npcId) {
        // Atividade solo — não há conflito de slot entre NPCs, então indexa por bookingId
        setSoloBookings((prev) => {
          if (msg.event === 'CANCELLED') {
            if (!prev[msg.bookingId]) return prev;
            const next = { ...prev };
            delete next[msg.bookingId];
            return next;
          }
          if (prev[msg.bookingId]) return prev;
          return {
            ...prev,
            [msg.bookingId]: {
              id: msg.bookingId,
              dayNumber: msg.dayNumber,
              slotNumber: msg.slotNumber,
              userId: msg.userId,
              userName: msg.userName,
              soloActivityType: msg.soloActivityType,
              activityId: msg.activityId,
              activityName: msg.activityName,
              description: msg.description,
              idlePointCost: msg.idlePointCost,
            },
          };
        });
        return;
      }

      const key = slotKey(msg.dayNumber, msg.npcId, msg.slotNumber);
      setBookings((prev) => {
        if (msg.event === 'CANCELLED') {
          if (!prev[key]) return prev;
          const next = { ...prev };
          delete next[key];
          return next;
        }
        if (prev[key]) return prev;
        return {
          ...prev,
          [key]: {
            npcId: msg.npcId,
            dayNumber: msg.dayNumber,
            slotNumber: msg.slotNumber,
            userId: msg.userId,
            userName: msg.userName,
            interactionName: msg.interactionName,
            idlePointCost: msg.idlePointCost,
          },
        };
      });
    },
    [timeSkip.id]
  );

  useWebSocket(campaignId, handleSlotUpdate);

  async function handleBook(npc, slot, interactionName, extra = {}) {
    setActionError('');
    setActiveCell(null);
    try {
      if (extra.techniqueId?.startsWith(NEW_TECH_PREFIX)) {
        const [characterArtId, ...rest] = extra.techniqueId.slice(NEW_TECH_PREFIX.length).split(':');
        const name = rest.join(':');
        const res = await learnMove(mySheetId, { characterArtId, kind: 'TECHNIQUE', name });
        setAllTechniques(res.techniques);
        const created = res.techniques.find((t) => t.characterArtId === characterArtId && t.kind === 'TECHNIQUE' && t.name === name);
        extra = { ...extra, techniqueId: created.id };
        toast('Pedido de aprendizado enviado ao Mestre. O treino rende quando ele liberar.', 'info');
      }
      const booking = await createBooking(campaignId, timeSkip.id, {
        npcId: npc.id,
        dayNumber: day,
        slotNumber: slot,
        interactionName,
        ...extra,
      });
      setBookings((prev) => ({
        ...prev,
        [slotKey(booking.dayNumber, booking.npcId, booking.slotNumber)]: booking,
      }));
      toast(`Agendado: ${npc.name} · ${interactionName}.`);
    } catch (err) {
      setActionError(parseApiError(err).message);
    }
  }

  function resetSoloForm() {
    setSoloForm(emptySoloForm());
  }

  async function handleBookSolo(slot) {
    setActionError('');
    const isCustom = soloForm.option.startsWith(CUSTOM_OPTION_PREFIX);

    const type = soloForm.option.slice(FIXED_OPTION_PREFIX.length);
    if (!isCustom && type !== 'TREINO' && type !== 'REPOUSO' && type !== 'FORJA' && !soloForm.description.trim()) {
      setActionError('A descrição da atividade solo é obrigatória');
      return;
    }
    const pick = soloForm.pick;
    const [target, refId] = pick ? [pick.trainingTarget, null] : soloForm.target.split(':');
    if (type === 'TREINO' && target === 'TRAIT' && refId === TRAIT_NEW && !soloForm.description.trim()) {
      setActionError('Informe o nome da Spec ou traço a treinar');
      return;
    }

    try {
      const booking = isCustom
        ? await createBooking(campaignId, timeSkip.id, {
            dayNumber: day,
            slotNumber: slot,
            activityId: soloForm.option.slice(CUSTOM_OPTION_PREFIX.length),
          })
        : await createBooking(campaignId, timeSkip.id, {
            dayNumber: day,
            slotNumber: slot,
            soloActivityType: type,
            description: (type === 'TREINO' && pick?.description) || soloForm.description.trim() || null,
            trainingTarget: type === 'TREINO' ? target : null,
            techniqueId: type === 'TREINO' && target === 'TECHNIQUE' ? (pick ? pick.techniqueId : refId) : null,
            characterArtId: type === 'TREINO' && (target === 'GRADUATION' || target === 'ART') ? (pick ? pick.characterArtId : refId) : null,
            knowledgeKey: type === 'TREINO' && target === 'KNOWLEDGE' ? pick?.knowledgeKey ?? null : null,
            materialLevel: type === 'TREINO' && target === 'KNOWLEDGE' ? pick?.materialLevel ?? null : null,
            characterTraitId: type === 'TREINO' && target === 'TRAIT' && refId !== TRAIT_NEW ? (pick ? pick.characterTraitId ?? null : refId) : null,
            targetLabel: type === 'TREINO' ? (pick?.label ?? targetLabelFull(target)) : null,
            restQuality: type === 'REPOUSO' ? soloForm.quality : null,
          });
      setSoloBookings((prev) => ({ ...prev, [booking.id]: booking }));
      setActiveCell(null);
      resetSoloForm();
      toast(`Ação solo agendada: ${bookingSoloLabel(booking)}.`);
    } catch (err) {
      setActionError(parseApiError(err).message);
    }
  }

  async function handleCancel(booking) {
    if (booking.userId !== user?.userId
      && !window.confirm(`Excluir o agendamento de ${booking.userName}? Os logs ligados a ele também são apagados.`)) return;
    setActionError('');
    try {
      await cancelBooking(booking.id);
      if (booking.npcId) {
        setBookings((prev) => {
          const next = { ...prev };
          delete next[slotKey(booking.dayNumber, booking.npcId, booking.slotNumber)];
          return next;
        });
      } else {
        setSoloBookings((prev) => {
          const next = { ...prev };
          delete next[booking.id];
          return next;
        });
      }
      toast('Agendamento cancelado.');
    } catch (err) {
      setActionError(parseApiError(err).message);
    }
  }

  if (loading) return <SlotGridSkeleton />;
  if (error) return <p className="text-sm text-[var(--accent)]">{error}</p>;

  // Reservas minhas no dia (NPC ou solo): o mesmo slot não pode ser usado duas vezes pelo mesmo jogador
  const myDayBookings = [...Object.values(bookings), ...Object.values(soloBookings)]
    .filter((b) => b.dayNumber === day && b.userId === user?.userId);
  // O slot extra tem duas faixas independentes: Repouso e o resto (conversa com NPC), uma de cada por dia.
  // Espelha BookingService.sameExtraLane.
  const laneOf = (b) => (b.restQuality ? 'rest' : 'npc');
  const usedExtra = (lane) => myDayBookings.some((b) => b.slotNumber === EXTRA_SLOT && laneOf(b) === lane);
  const usedExtraToday = usedExtra('npc');
  const usedExtraRest = usedExtra('rest');
  const myBusyAt = (slot, cost = 1, lane = 'npc') => myDayBookings.find(
    (b) => (slot !== EXTRA_SLOT || b.slotNumber !== EXTRA_SLOT || laneOf(b) === lane)
      && b.slotNumber <= slot + Math.max(cost, 1) - 1 && slot <= bookingEnd(b));

  const showSoloRow = !isMaster || Object.values(soloBookings).some((b) => b.dayNumber === day);

  // Desktop: a reserva de custo N vira um recorte só, ocupando N colunas (nunca entra no extra)
  function npcCells(npc) {
    const cells = [];
    const lastSlot = COLUMNS.length - 1; // índice do extra
    for (let i = 0; i < COLUMNS.length; i++) {
      const slot = COLUMNS[i];
      const b = slot !== EXTRA_SLOT && Object.values(bookings).find(
        (x) => x.npcId === npc.id && x.dayNumber === day && x.slotNumber === slot);
      const span = b ? Math.max(1, Math.min(b.idlePointCost || 1, lastSlot - i)) : 1;
      cells.push({ slot, span });
      i += span - 1;
    }
    return cells;
  }

  // Conteúdo de uma célula de slot de NPC — reutilizado na tabela (desktop) e nos
  // cards empilhados (mobile).
  function renderSlot(npc, slot) {
    // Uma reserva de custo N cobre N slots consecutivos; procura a que cobre esta célula
    const booking = Object.values(bookings).find(
      (b) => b.npcId === npc.id && b.dayNumber === day && covers(b, slot)
    );
    const mine = booking && booking.userId === user?.userId;
    const cellId = `${npc.id}:${slot}`;
    const interactions = (npc.interactions ?? [])
      .filter((it) => fits(slot, it.idlePointCost) && !myBusyAt(slot, it.idlePointCost));
    const busy = !booking ? myBusyAt(slot) : null;

    if (booking && booking.slotNumber !== slot) {
      // Continuação de uma reserva iniciada em um slot anterior (custo > 1)
      return <Cut cont mine={mine} title={booking.interactionName} />;
    }

    if (booking) {
      return (
        <Cut mine={mine} title={booking.interactionName} cost={booking.idlePointCost} who={booking.userName}>
          {(mine || isMaster) && canBook && (
            <button type="button" onClick={() => handleCancel(booking)} className="cut-cancel">
              {mine ? 'Cancelar' : 'Excluir'}
            </button>
          )}
        </Cut>
      );
    }

    if (busy) {
      // Meu personagem já está ocupado neste slot (outro NPC ou ação solo): a linha fica fechada
      return <Cut cont mine title={busy.interactionName ?? bookingSoloLabel(busy)} />;
    }

    if (canBook) {
      // Slot extra: só aparece opção se houver interação de custo zero e o jogador
      // ainda não tiver usado o extra do dia
      if (interactions.length === 0 || (slot === EXTRA_SLOT && usedExtraToday)) {
        return (
          <span
            className="text-xs text-[var(--text)] opacity-40"
            title={
              slot === EXTRA_SLOT
                ? usedExtraToday
                  ? 'Você já usou o slot extra deste dia'
                  : 'O slot extra aceita apenas ações de custo zero'
                : 'Nenhuma interação cabe nos slots restantes do dia'
            }
          >
            —
          </span>
        );
      }
      return activeCell === cellId ? (
        <div className="flex flex-col gap-1">
          {interactions.map((it, idx) => {
            // Cada botão traz o seletor de que depende e, se estiver apagado, o motivo
            const target = itTarget(it);
            const techs = target === 'TECHNIQUE' ? allTechniques.filter((t) => lessonArtOk(t, [it])) : [];
            const fresh = target === 'TECHNIQUE' ? newLessonTechs(it) : [];
            const arts = target === 'GRADUATION' ? myArts : [];
            const tech = techs.some((t) => t.id === lessonTech)
              || fresh.some((g) => g.names.some((n) => `${NEW_TECH_PREFIX}${g.art.id}:${n}` === lessonTech)) ? lessonTech : '';
            const art = arts.some((a) => a.id === senseiArt) ? senseiArt : '';
            const needsTrait = target === 'TRAIT' && !it.refName;
            const needsKnowledge = target === 'KNOWLEDGE' && !it.refName;
            let reason = null;
            if (target === 'TECHNIQUE' && !tech) {
              reason = techs.length || fresh.length ? 'Escolha a técnica acima' : `Você não tem técnica nem arte ativa para treinar aqui${it.artId ? ' (desta arte)' : ''}`;
            } else if (target === 'GRADUATION' && !art) {
              reason = arts.length ? 'Escolha a arte acima' : 'Você não tem arte ativa para graduar aqui';
            } else if (needsTrait && !lessonTrait) {
              reason = 'Escolha o traço ou Spec acima';
            } else if (needsTrait && lessonTrait === TRAIT_NEW && !soloForm.description.trim()) {
              reason = 'Digite o nome da Spec ou traço';
            } else if (needsKnowledge && !lessonKnowledge) {
              reason = 'Escolha o conhecimento acima';
            }
            const extras = () => {
              if (target === 'TECHNIQUE') return { trainingTarget: target, techniqueId: tech };
              if (target === 'GRADUATION') return { trainingTarget: target, characterArtId: art };
              if (target === 'KNOWLEDGE') return { trainingTarget: target, knowledgeKey: it.refName || lessonKnowledge };
              if (target !== 'TRAIT') return {};
              if (it.refName) {
                const have = (myTraits ?? []).find((t) => t.name.toLowerCase() === it.refName.toLowerCase());
                return have ? { trainingTarget: target, characterTraitId: have.id } : { trainingTarget: target, description: it.refName };
              }
              return lessonTrait === TRAIT_NEW
                ? { trainingTarget: target, characterTraitId: null, description: soloForm.description.trim() }
                : { trainingTarget: target, characterTraitId: lessonTrait, description: null };
            };
            return (
              <div key={idx} className="flex flex-col gap-1">
                {(techs.length > 0 || fresh.length > 0) && (
                  <select className="field text-xs" value={tech} onChange={(e) => setLessonTech(e.target.value)}
                    aria-label={`Técnica para ${it.name}`}>
                    <option value="">Escolha a técnica…</option>
                    <TechniqueOptions techniques={techs} artNames={artNames} />
                    {fresh.map((g) => (
                      <optgroup key={g.art.id} label={`Aprender · ${g.art.artName} (pede ao Mestre)`}>
                        {g.names.map((n) => <option key={n} value={`${NEW_TECH_PREFIX}${g.art.id}:${n}`}>Técnica · {n}</option>)}
                      </optgroup>
                    ))}
                  </select>
                )}
                {arts.length > 0 && (
                  <select className="field text-xs" value={art} onChange={(e) => setSenseiArt(e.target.value)}
                    aria-label={`Arte para ${it.name}`}>
                    <option value="">Escolha a arte…</option>
                    {arts.map((a) => <option key={a.id} value={a.id}>{a.artName}</option>)}
                  </select>
                )}
                {needsTrait && (
                  <>
                    <select className="field text-xs" value={lessonTrait} onChange={(e) => setLessonTrait(e.target.value)}
                      aria-label={`Traço ou Spec para ${it.name}`}>
                      <option value="">Escolha o traço ou Spec…</option>
                      <TraitOptions traits={myTraits} />
                    </select>
                    {lessonTrait === TRAIT_NEW && (
                      <input className="field text-xs" value={soloForm.description} placeholder="Nome da Spec ou traço"
                        onChange={(e) => setSoloForm((f) => ({ ...f, description: e.target.value }))} />
                    )}
                  </>
                )}
                {needsKnowledge && (
                  <select className="field text-xs" value={lessonKnowledge} onChange={(e) => setLessonKnowledge(e.target.value)}
                    aria-label={`Conhecimento para ${it.name}`}>
                    <option value="">Escolha o conhecimento…</option>
                    <AreaOptions items={knowledgeList} />
                  </select>
                )}
                <button
                  type="button"
                  disabled={!!reason}
                  onClick={() => handleBook(npc, slot, it.name, extras())}
                  title={it.description || undefined}
                  className="btn-primary px-2 py-1 text-xs"
                >
                  {it.type ? `[${it.type}] ` : ''}
                  {it.name} · {it.idlePointCost} pts de ócio
                  {target && npc.didactics ? ` · ${DIDACTICS_LABEL[npc.didactics]}` : ''}
                </button>
                {reason && <p className="hint">{reason}</p>}
              </div>
            );
          })}
          <button
            type="button"
            onClick={() => setActiveCell(null)}
            className="btn-ghost text-xs"
          >
            cancelar
          </button>
        </div>
      ) : (
        <button
          type="button"
          onClick={() => setActiveCell(cellId)}
          className="btn-secondary w-full border-dashed px-2 py-2 text-xs"
        >
          + Agendar
        </button>
      );
    }

    return <span className="text-xs text-[var(--text)] opacity-40">—</span>;
  }

  // Célula da linha "Ação solo": ao contrário dos NPCs, vários jogadores podem
  // ocupar o mesmo dia+slot solo (cada um treina/estuda por conta própria).
  function renderSoloSlot(slot) {
    const entries = Object.values(soloBookings).filter(
      (b) => b.dayNumber === day && covers(b, slot)
    );
    const mineCovering = entries.find((b) => b.userId === user?.userId);
    // Continuação da minha própria faixa (custo > 1): sem card completo nem cancelar
    const mine = mineCovering && mineCovering.slotNumber === slot ? mineCovering : null;
    const others = entries.filter((b) => b.userId !== user?.userId);
    const cellId = `solo:${slot}`;
    const isExtra = slot === EXTRA_SLOT;
    // Tipos fixos custam 1 ponto (cabem em qualquer slot 1-4, nunca no extra);
    // atividades customizadas dependem do custo e do espaço restante do dia; no extra, o Repouso é de graça
    const fixedOptions = !isExtra ? SOLO_TYPES : usedExtraRest ? [] : SOLO_TYPES.filter((t) => t.value === 'REPOUSO');
    const customOptions = customActivities.filter((a) => !(isExtra && timeSkip.mode === 'IDLE_PERIOD' && !a.restQuality)).filter((a) => fits(slot, a.idlePointCost) && !myBusyAt(slot, a.idlePointCost, laneOf(a)));
    const npcBusy = !mineCovering ? myBusyAt(slot, 1, isExtra ? 'rest' : 'npc') : null;
    const canOpenForm =
      fixedOptions.length > 0 || customOptions.length > 0;

    const otherCuts = others.map((o) =>
      o.slotNumber === slot ? (
        <Cut key={o.id} solo title={bookingSoloLabel(o)} cost={o.idlePointCost} who={o.userName}>
          {isMaster && canBook && <button type="button" onClick={() => handleCancel(o)} className="cut-cancel">Excluir</button>}
        </Cut>
      ) : <Cut key={o.id} solo cont title={bookingSoloLabel(o)} who={o.userName} />
    );
    // O Mestre não tem ação solo própria: a linha dele só mostra as dos jogadores
    if (isMaster) return <div className="flex flex-col gap-1">{otherCuts}</div>;

    return (
      <div className="flex flex-col gap-1">
        {otherCuts}

        {npcBusy ? (
          <Cut solo cont mine title={npcBusy.interactionName ?? bookingSoloLabel(npcBusy)} />
        ) : mineCovering && !mine ? (
          <Cut solo cont mine title={bookingSoloLabel(mineCovering)} />
        ) : mine ? (
          <Cut solo mine title={bookingSoloLabel(mine)} cost={mine.idlePointCost} note={mine.description}>
            {canBook && <button type="button" onClick={() => handleCancel(mine)} className="cut-cancel">Cancelar</button>}
          </Cut>
        ) : canBook ? (
          activeCell === cellId ? (
            <div className="flex flex-col gap-1.5 border-2 border-[var(--line)] bg-[var(--panel-bg)] p-2">
              <select
                value={soloForm.option}
                onChange={(e) => setSoloForm((f) => ({ ...f, option: e.target.value }))}
                className="field text-xs"
              >
                {fixedOptions.map((t) => (
                  <option key={t.value} value={`${FIXED_OPTION_PREFIX}${t.value}`}>
                    {t.label} · {isExtra ? 'slot extra' : '1 pt de ócio'}
                  </option>
                ))}
                {customOptions.map((a) => (
                  <option key={a.id} value={`${CUSTOM_OPTION_PREFIX}${a.id}`}>
                    {a.name} · {a.restQuality ? 'Repouso extra (slot extra)' : `${a.idlePointCost} pts de ócio`}
                  </option>
                ))}
              </select>
              {soloForm.option === `${FIXED_OPTION_PREFIX}TREINO` && (
                <select value={soloForm.pick ? 'PICKED' : soloForm.target} aria-label="Alvo do treino" className="field text-xs"
                  onChange={(e) => {
                    const v = e.target.value;
                    if (v.startsWith('PICK:')) { setPickerArea(v.slice(5)); return; }
                    setSoloForm((f) => ({ ...f, target: v, pick: null }));
                  }}>
                  {soloForm.pick && <option value="PICKED">{soloForm.pick.label}</option>}
                  {TRAINING_TARGETS.map(([k, l]) => <option key={k} value={k}>{l}</option>)}
                  <option value="PICK:ARTS">Arte marcial (catálogo)…</option>
                  <option value="PICK:TRAITS">Traço (catálogo)…</option>
                  <option value="PICK:SPEC">Spec…</option>
                  <option value="PICK:KNOWLEDGE">Conhecimento (estudo)…</option>
                </select>
              )}
              {soloForm.option === `${FIXED_OPTION_PREFIX}REPOUSO` ? (
                <select value={soloForm.quality} aria-label="Qualidade do Repouso" className="field text-xs"
                  onChange={(e) => setSoloForm((f) => ({ ...f, quality: e.target.value }))}>
                  {REST_QUALITIES.map(([k, l]) => <option key={k} value={k}>{l}</option>)}
                </select>
              ) : soloForm.option.startsWith(CUSTOM_OPTION_PREFIX) ? (
                <p className="border-2 border-[var(--line)] bg-[var(--bg)] p-2 text-[11px] text-[var(--text)]">
                  {customActivities.find((a) => a.id === soloForm.option.slice(CUSTOM_OPTION_PREFIX.length))
                    ?.description}
                </p>
              ) : (
                <textarea
                  value={soloForm.description}
                  onChange={(e) => setSoloForm((f) => ({ ...f, description: e.target.value }))}
                  placeholder={soloForm.target === 'TRAIT:NEW' ? "Nome da Spec ou traço a treinar" : soloForm.option.endsWith("TREINO") ? "Detalhes do treino (opcional)" : "O que seu personagem faz nesse período?"}
                  rows={2}
                  className="field text-xs"
                />
              )}
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() => handleBookSolo(slot)}
                  className="btn-primary px-2 py-1 text-xs"
                >
                  Confirmar
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setActiveCell(null);
                    resetSoloForm();
                  }}
                  className="btn-ghost text-xs"
                >
                  cancelar
                </button>
              </div>
            </div>
          ) : canOpenForm ? (
            <button
              type="button"
              onClick={() => {
                setActiveCell(cellId);
                setSoloForm({
                  ...emptySoloForm(),
                  option: fixedOptions.length === 0 ? `${CUSTOM_OPTION_PREFIX}${customOptions[0].id}`
                    : `${FIXED_OPTION_PREFIX}${isExtra ? 'REPOUSO' : 'TREINO'}`,
                });
              }}
              className="btn-secondary w-full border-dashed px-2 py-2 text-xs"
            >
              + Ação solo
            </button>
          ) : (
            <span
              className="text-xs text-[var(--text)] opacity-40"
              title={
                isExtra && usedExtraRest
                  ? 'Você já usou o slot extra deste dia'
                  : isExtra
                    ? (timeSkip.mode === 'IDLE_PERIOD' ? 'O slot extra do Período Ocioso aceita apenas conversa rápida com NPC' : 'O slot extra aceita apenas ações de custo zero')
                    : 'Nenhuma atividade cabe nos slots restantes do dia'
              }
            >
              —
            </span>
          )
        ) : (
          others.length === 0 && <span className="text-xs text-[var(--text)] opacity-40">—</span>
        )}
      </div>
    );
  }

  return (
    <div>
      {usesSubmission && isActive && (
        <div className="panel mb-3 flex flex-wrap items-center justify-between gap-2 p-3">
          <p className="text-sm text-[var(--text)]">
            <span className="caption mr-2">
              {{ PENDING: 'Aguardando o Mestre', APPROVED: 'Aprovado', REJECTED: 'Recusado' }[subStatus] ?? 'Editando'}
            </span>
            {subStatus === 'REJECTED' && (mySubmission.note ? `Motivo: ${mySubmission.note}` : 'Sem motivo informado. Ajuste e reenvie.')}
            {subStatus === 'PENDING' && 'A agenda está travada até o Mestre decidir.'}
            {subStatus === 'APPROVED' && 'Sua agenda foi aprovada e não pode mais ser alterada.'}
            {!subStatus && 'Monte sua agenda e envie para aprovação.'}
          </p>
          {(!subStatus || subStatus === 'REJECTED') && (
            <button type="button" disabled={submissionBusy} onClick={() => handleSubmission('submit')} className="btn-primary px-3 py-1.5 text-sm disabled:opacity-50">
              {subStatus === 'REJECTED' ? 'Reenviar para aprovação' : 'Enviar para aprovação'}
            </button>
          )}
          {subStatus === 'PENDING' && (
            <button type="button" disabled={submissionBusy} onClick={() => handleSubmission('reopen')} className="btn-secondary px-3 py-1.5 text-sm disabled:opacity-50">
              Editar (reabrir)
            </button>
          )}
        </div>
      )}
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setDay((d) => Math.max(1, d - 1))}
            disabled={day <= 1}
            className="btn-secondary px-2 py-1 text-sm disabled:opacity-30"
          >
            <Icon name="back" size={18} />
          </button>
          <span className="text-sm font-bold text-[var(--text)]">
            Dia {day} de {timeSkip.totalDays}
            {day === timeSkip.currentDay && (
              <span className="tag tag-accent ml-2">
                hoje
              </span>
            )}
          </span>
          <button
            type="button"
            onClick={() => setDay((d) => Math.min(timeSkip.totalDays, d + 1))}
            disabled={day >= timeSkip.totalDays}
            className="btn-secondary px-2 py-1 text-sm disabled:opacity-30"
          >
            <Icon name="forward" size={18} />
          </button>
        </div>
      </div>

      {!isActive && (
        <p className="caption mt-2 inline-block">TimeSkip encerrado — somente leitura.</p>
      )}
      {isActive && isPastDay && (
        <p className="caption mt-2 inline-block">Dia já passado — somente leitura.</p>
      )}
      {actionError && <p className="mt-2 text-sm text-[var(--accent)]">{actionError}</p>}

      {/* Desktop: tabela (NPCs + linha de ação solo) */}
      <div className={`mt-4 hidden overflow-x-auto md:block ${day === timeSkip.currentDay ? 'is-today' : ''}`}>
        <table className="slot-table w-full border-separate text-sm" style={{ borderSpacing: 8, minWidth: 220 + COLUMNS.length * 110 }}>
          <thead>
            <tr>
              <th className="panel-title p-2 text-left text-xs">
                NPC
              </th>
              {COLUMNS.map((slot) => (
                <th
                  key={slot}
                  className={`slot-th ${slot === EXTRA_SLOT ? 'is-extra' : ''}`}
                  title={slot === EXTRA_SLOT ? (timeSkip.mode === 'IDLE_PERIOD' ? 'Slot extra: uma conversa rápida com NPC (custo zero) e um Repouso por dia' : 'Slot extra: uma ação de custo zero e um Repouso por dia') : undefined}
                >
                  {slotLabel(slot)}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {showSoloRow && <tr>
              <td className="p-2">
                <div className="flex items-center gap-2">
                  <span className="panel grid h-7 w-7 shrink-0 place-items-center text-xs font-bold">
                    <Icon name="rest" size={16} />
                  </span>
                  <span className="text-sm font-bold text-[var(--text)]">Ação solo</span>
                </div>
              </td>
              {COLUMNS.map((slot) => (
                <td key={slot} className={`slot-td${slot === EXTRA_SLOT ? ' is-extra' : ''}`}>
                  {renderSoloSlot(slot)}
                </td>
              ))}
            </tr>}
            {npcs.map((npc) => (
              <tr key={npc.id}>
                <td className="p-2">
                  <div className="flex items-center gap-2">
                    <span className="panel grid h-7 w-7 shrink-0 place-items-center text-xs font-bold">
                      {npc.name?.charAt(0)?.toUpperCase() ?? '?'}
                    </span>
                    <span className="text-sm font-bold text-[var(--text)]">{npc.name}</span>
                  </div>
                </td>
                {npcCells(npc).map(({ slot, span }) => (
                  <td key={slot} colSpan={span} className={`slot-td${slot === EXTRA_SLOT ? ' is-extra' : ''}`}>
                    {renderSlot(npc, slot)}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
        {npcs.length === 0 && (
          <p className="mt-3 text-center text-xs text-[var(--text)] opacity-60">
            Nenhum NPC associado à campanha ainda — só a ação solo está disponível.
          </p>
        )}
      </div>

      {/* Mobile: cards empilhados (evita rolagem horizontal) */}
      <div className="mt-4 space-y-3 md:hidden">
        {showSoloRow && <div className="panel p-3">
          <div className="mb-2.5 flex items-center gap-2">
            <span className="panel grid h-7 w-7 shrink-0 place-items-center text-xs font-bold">
              <Icon name="rest" size={16} />
            </span>
            <span className="text-sm font-bold text-[var(--text)]">Ação solo</span>
          </div>
          <div className="grid grid-cols-1 gap-2 min-[480px]:grid-cols-2">
            {COLUMNS.map((slot) => (
              <div key={slot} className="border-2 border-[var(--line)] bg-[var(--bg)] p-2">
                <p className="panel-title mb-1 text-[10px]">
                  {slotLabel(slot)}
                </p>
                {renderSoloSlot(slot)}
              </div>
            ))}
          </div>
        </div>}

        {npcs.length === 0 ? (
          <EmptyState
            icon="users"
            title="Nenhum NPC para agendar"
            description="Adicione NPCs à campanha para agendar interações — a ação solo acima já está disponível."
          />
        ) : (
          npcs.map((npc) => (
            <div key={npc.id} className="panel p-3">
              <div className="mb-2.5 flex items-center gap-2">
                <span className="panel grid h-7 w-7 shrink-0 place-items-center text-xs font-bold">
                  {npc.name?.charAt(0)?.toUpperCase() ?? '?'}
                </span>
                <span className="text-sm font-bold text-[var(--text)]">{npc.name}</span>
              </div>
              <div className="grid grid-cols-1 gap-2 min-[480px]:grid-cols-2">
                {COLUMNS.map((slot) => (
                  <div
                    key={slot}
                    className="border-2 border-[var(--line)] bg-[var(--bg)] p-2"
                  >
                    <p className="panel-title mb-1 text-[10px]">
                      {slotLabel(slot)}
                    </p>
                    {renderSlot(npc, slot)}
                  </div>
                ))}
              </div>
            </div>
          ))
        )}
      </div>
      <TrainingTargetPicker
        area={pickerArea ?? 'ARTS'} open={!!pickerArea} onClose={() => setPickerArea(null)}
        campaignId={campaignId} sheetId={mySheetId} mySheetArts={allArts} myTechniques={allTechniques} myTraits={myTraits}
        onPick={(pick) => setSoloForm((f) => ({ ...f, pick }))}
      />
    </div>
  );
}
