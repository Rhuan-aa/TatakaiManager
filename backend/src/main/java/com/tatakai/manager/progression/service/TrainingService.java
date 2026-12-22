package com.tatakai.manager.progression.service;

import com.tatakai.manager.trait.plugin.Actor;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.trait.service.TraitRegistry;
import com.tatakai.manager.build.entity.BuildStatus;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.martial.entity.CharacterArt;
import com.tatakai.manager.martial.entity.CharacterTechnique;
import com.tatakai.manager.martial.repository.CharacterArtRepository;
import com.tatakai.manager.martial.repository.CharacterTechniqueRepository;
import com.tatakai.manager.martial.service.CharacterTechniqueService;
import com.tatakai.manager.martial.service.MartialNotebookService;
import com.tatakai.manager.martial.service.rules.MasteryRules;
import com.tatakai.manager.progression.dto.response.TrainingEntryResponse;
import com.tatakai.manager.progression.entity.RestQuality;
import com.tatakai.manager.progression.entity.TrainingEntry;
import com.tatakai.manager.progression.entity.TrainingEntryStatus;
import com.tatakai.manager.progression.repository.TrainingEntryRepository;
import com.tatakai.manager.progression.service.rules.TrainingRules;
import com.tatakai.manager.roll.service.RollService;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import com.tatakai.manager.sheet.dto.response.SheetUpdateMessage;
import com.tatakai.manager.sheet.entity.ActivityCategory;
import com.tatakai.manager.sheet.entity.ActorRole;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.BombState;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.FatigueBand;
import com.tatakai.manager.sheet.entity.ResourceType;
import com.tatakai.manager.sheet.exception.CharacterSheetNotFoundException;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.sheet.service.BombService;
import com.tatakai.manager.sheet.service.SheetActivityLogService;
import com.tatakai.manager.sheet.service.rules.BombRules;
import com.tatakai.manager.sheet.service.rules.DoseRules;
import com.tatakai.manager.sheet.service.rules.SheetRules;
import com.tatakai.manager.timeskip.entity.Booking;
import com.tatakai.manager.timeskip.entity.SoloActivityType;
import com.tatakai.manager.timeskip.entity.TimeSkip;
import com.tatakai.manager.timeskip.entity.TimeSkipMode;
import com.tatakai.manager.timeskip.repository.BookingRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.UUID;

/** Treino e Repouso do TimeSkip (F4a, PLANO §17): processa os dias que passaram quando o Mestre avança o dia. */
@Service
public class TrainingService {

    private static final Set<String> RESOURCES = Set.of("HP", "SP", "KP");

    private final TraitRegistry traits;
    private final BookingRepository bookingRepository;
    private final CharacterSheetRepository sheetRepository;
    private final CampaignMemberRepository memberRepository;
    private final TrainingEntryRepository entryRepository;
    private final CharacterTechniqueRepository techniqueRepository;
    private final CharacterArtRepository characterArtRepository;
    private final CharacterTechniqueService techniqueService;
    private final MartialNotebookService notebookService;
    private final RollService rollService;
    private final SheetActivityLogService activityLog;
    private final ApplicationEventPublisher events;
    private final BombService bombs;
    private final com.tatakai.manager.npc.repository.NpcRepository npcRepository;

    private final TraitTrainingService traitTrainingService;

    private final KnowledgeStudyService knowledgeStudy;

    public TrainingService(BookingRepository bookingRepository, CharacterSheetRepository sheetRepository,
                           CampaignMemberRepository memberRepository, TrainingEntryRepository entryRepository,
                           CharacterTechniqueRepository techniqueRepository,
                           CharacterArtRepository characterArtRepository, CharacterTechniqueService techniqueService,
                           MartialNotebookService notebookService, RollService rollService, SheetActivityLogService activityLog,
                           ApplicationEventPublisher events, BombService bombs, TraitRegistry traits,
                           com.tatakai.manager.npc.repository.NpcRepository npcRepository,
                           TraitTrainingService traitTrainingService, KnowledgeStudyService knowledgeStudy) {
        this.knowledgeStudy = knowledgeStudy;
        this.traitTrainingService = traitTrainingService;
        this.npcRepository = npcRepository;
        this.traits = traits;
        this.bombs = bombs;
        this.bookingRepository = bookingRepository;
        this.sheetRepository = sheetRepository;
        this.memberRepository = memberRepository;
        this.entryRepository = entryRepository;
        this.techniqueRepository = techniqueRepository;
        this.characterArtRepository = characterArtRepository;
        this.techniqueService = techniqueService;
        this.notebookService = notebookService;
        this.rollService = rollService;
        this.activityLog = activityLog;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<TrainingEntryResponse> list(UUID sheetId, UUID requesterId) {
        CharacterSheet sheet = sheetRepository.findById(sheetId).orElseThrow(CharacterSheetNotFoundException::new);
        if (sheet.isNpcSheet()) {
            if (!requesterId.equals(sheet.getNpcOwnerId())) throw new CharacterSheetNotFoundException();
        } else {
            CampaignMember m = memberRepository.findByCampaignIdAndUserId(
                            sheet.getCampaignMember().getCampaign().getId(), requesterId)
                    .orElseThrow(() -> new AccessDeniedException("Você não pertence a esta campanha"));
            boolean owner = sheet.getCampaignMember().getUser().getId().equals(requesterId);
            if (m.getRole() != Role.MASTER && !owner) {
                throw new AccessDeniedException("Apenas o dono da ficha e o Mestre veem os treinos");
            }
        }
        return entryRepository.findBySheetIdOrderByCreatedAt(sheetId).stream()
                .map(e -> new TrainingEntryResponse(e.getId(), e.getTimeSkipId(), e.getDayNumber(), e.getTarget(),
                        e.getTechniqueId(), e.getGain(), e.isFull(), e.getStatus(), e.getNote(), e.getCreatedAt()))
                .toList();
    }

    /** Pontos de treino dos traços e Specs da ficha (dono e Mestre). */
    public List<com.tatakai.manager.progression.dto.response.TraitTrainingResponse> listTraits(UUID sheetId, UUID requesterId) {
        list(sheetId, requesterId); // mesmas regras de acesso do livro de treinos
        return traitTrainingService.list(sheetId);
    }

    /** O Mestre confirma o Requisito de Evolução de um traço/Spec com pontos completos. */
    public void evolveTrait(UUID sheetId, UUID trainingId, UUID requesterId) {
        CharacterSheet sheet = sheetRepository.findById(sheetId).orElseThrow(CharacterSheetNotFoundException::new);
        if (sheet.isNpcSheet() || memberRepository.findByCampaignIdAndUserId(
                sheet.getCampaignMember().getCampaign().getId(), requesterId)
                .filter(m -> m.getRole() == Role.MASTER).isEmpty()) {
            throw new AccessDeniedException("Apenas o Mestre confirma a evolução");
        }
        var t = traitTrainingService.find(sheetId, trainingId);
        traitTrainingService.evolve(t);
        sheetRepository.save(sheet);
    }

    /** Processa os dias ainda não processados anteriores a `newCurrentDay`. Chamar antes de mudar o currentDay. */
    public void processUpTo(TimeSkip ts, short newCurrentDay) {
        short processed = ts.getProcessedDay() != null ? ts.getProcessedDay() : (short) (ts.getCurrentDay() - 1);
        if (newCurrentDay - 1 <= processed) return;
        List<CharacterSheet> sheets = sheetRepository.findByCampaignMemberCampaignId(ts.getCampaign().getId()).stream()
                .filter(s -> s.getBuildStatus() == BuildStatus.COMPLETED).toList();
        List<Booking> allBookings = bookingRepository.findByTimeSkipDay_TimeSkipId(ts.getId());
        for (short day = (short) (processed + 1); day < newCurrentDay; day++) {
            for (CharacterSheet sheet : sheets) {
                UUID userId = sheet.getCampaignMember().getUser().getId();
                short d = day;
                List<Booking> mineSolo = allBookings.stream()
                        .filter(b -> b.getUser().getId().equals(userId)
                                && b.getTimeSkipDay().getDayNumber() == d
                                && (b.getNpcId() == null || isLesson(b))
                                && (b.getSoloActivityType() == SoloActivityType.TREINO
                                || b.getSoloActivityType() == SoloActivityType.REPOUSO
                                || b.getSoloActivityType() == SoloActivityType.FORJA))
                        .sorted(Comparator.comparingInt(Booking::getSlotNumber))
                        .toList();
                int totalSlotsUsedInDay = allBookings.stream()
                        .filter(b -> b.getUser().getId().equals(userId)
                                && b.getTimeSkipDay().getDayNumber() == d
                                && b.getSlotNumber() <= 4)
                        .mapToInt(b -> Math.max(1, (int) b.getIdlePointCost()))
                        .sum();
                processDay(ts, sheet, day, mineSolo, totalSlotsUsedInDay);
            }
        }
        ts.setProcessedDay((short) (newCurrentDay - 1));
    }

    private record Didactic(int bonus, String note) {}

    /** Bônus de didática do NPC do booking: Sem Aptidão rola 1d100 no servidor (livro). */
    private Didactic didactics(CharacterSheet sheet, Booking b) {
        var npc = npcRepository.findById(b.getNpcId()).orElse(null);
        var didactics = npc == null ? null : npc.getDidactics();
        Integer d100 = null;
        if (didactics == null || didactics == com.tatakai.manager.npc.entity.Didactics.NONE) {
            d100 = rollService.rollInternal(sheet, "1d100", "Didática de " + b.getNpcName(), null, ActorRole.SYSTEM).getTotal();
        }
        int bonus = TrainingRules.didacticsBonus(didactics, d100 == null ? 0 : d100);
        return new Didactic(bonus, "didática +" + bonus + (d100 == null ? "" : ", d100=" + d100));
    }

    private record SenseiGain(int points) {}

    /** Sensei (livro): instrutor com didática, graduação superior à do aluno na arte e ainda não usado nesta graduação. */
    private SenseiGain sensei(CharacterSheet sheet, CharacterArt ca, Booking b) {
        var npc = npcRepository.findById(b.getNpcId()).orElse(null);
        int points = npc == null ? 0 : TrainingRules.senseiPoints(npc.getDidactics());
        if (points == 0) return null;
        if (ca.getSenseiNpcIds() != null && ca.getSenseiNpcIds().contains(b.getNpcId())) return null;
        boolean superior = sheetRepository.findByNpcId(b.getNpcId())
                .map(ns -> characterArtRepository.findBySheetIdOrderByCreatedAt(ns.getId()).stream()
                        .anyMatch(a -> a.getArtId().equals(ca.getArtId()) && a.getStatus() == com.tatakai.manager.martial.entity.CharacterArtStatus.ACTIVE
                                && a.getGraduation() != null && a.getGraduation().ordinal() > ca.getGraduation().ordinal()))
                .orElse(false);
        return superior ? new SenseiGain(points) : null;
    }

    /** Aula com NPC (didática): booking com NPC que carrega um treino de técnica. */
    private static boolean isLesson(Booking b) {
        return b.getNpcId() != null && b.getSoloActivityType() == SoloActivityType.TREINO && b.getTrainingTarget() != null;
    }

    /** Treino não marcial (atributo, recurso, traço/Spec): o bônus de didática vale 1× por semana do TimeSkip. */
    private boolean didacticUsedThisWeek(CharacterSheet sheet, TimeSkip ts, short day) {
        int week = (day - 1) / 7;
        return entryRepository.findBySheetIdAndTimeSkipId(sheet.getId(), ts.getId()).stream()
                .anyMatch(e -> e.isDidacticBonus() && (e.getDayNumber() - 1) / 7 == week);
    }

    /** Referência fixa da interação do booking (traço/Spec ou conhecimento que o NPC ensina); nulo se livre. */
    private String interactionRef(Booking b) {
        return npcRepository.findById(b.getNpcId())
                .flatMap(n -> n.getInteractions().stream().filter(i -> i.getName().equals(b.getInteractionName()))
                        .map(com.tatakai.manager.npc.entity.NpcInteraction::getRefName)
                        .filter(r -> r != null && !r.isBlank()).findFirst())
                .orElse(null);
    }

    /** Interação do NPC limitada a uma arte: o bônus de didática vale para qualquer técnica ou base dela. */
    private boolean isArtLesson(Booking b) {
        return isLesson(b) && npcRepository.findById(b.getNpcId())
                .map(n -> n.getInteractions().stream().anyMatch(i -> i.getName().equals(b.getInteractionName())
                        && i.getArtId() != null && !i.getArtId().isBlank()))
                .orElse(false);
    }

    private void processDay(TimeSkip ts, CharacterSheet sheet, short day, List<Booking> bookings, int totalSlotsUsedInDay) {
        boolean rested = false;
        RestQuality effective = null;
        for (Booking b : bookings) {
            if (b.getSoloActivityType() == SoloActivityType.TREINO && b.getTrainingTarget() != null) {
                train(ts, sheet, day, b);
            } else if (b.getSoloActivityType() == SoloActivityType.FORJA) {
                forge(ts, sheet, day, b);
            } else if (b.getSoloActivityType() == SoloActivityType.REPOUSO && b.getRestQuality() != null) {
                effective = rest(sheet, b.getRestQuality());
                rested = true;
            }
        }
        if (!rested) {
            if (bookings.isEmpty() && totalSlotsUsedInDay == 0) {
                if (ts.getMode() == TimeSkipMode.TIMESKIP && (sheet.getPhysicalFatigue() > 0 || sheet.getMentalFatigue() > 0)) {
                    effective = rest(sheet, RestQuality.SIMPLE);
                }
            } else {
                if (!bookings.isEmpty() || totalSlotsUsedInDay >= ts.getSlotsPerDay()) {
                    int before = sheet.getPhysicalFatigue();
                    sheet.setPhysicalFatigue(before + 1);
                    log(sheet, ActivityCategory.RESOURCE, "NO_REST", "physicalFatigue", before, before + 1,
                            "Dia " + day + " sem Repouso");
                }
            }
        }
        bombs.onDay(sheet, effective == RestQuality.TREATED, null); // §55: relógio das Bombas
        sheetRepository.save(sheet);
        events.publishEvent(new SheetUpdateMessage(SheetUpdateMessage.SheetEvent.SHEET_UPDATED,
                ts.getCampaign().getId(), sheet.getId(), ActivityCategory.PROGRESSION, "TRAINING_DAY", null));
    }

    private void train(TimeSkip ts, CharacterSheet sheet, short day, Booking b) {
        String target = b.getTrainingTarget();
        TrainingEntry.TrainingEntryBuilder entry = TrainingEntry.builder().sheet(sheet).timeSkipId(ts.getId())
                .bookingId(b.getId()).dayNumber(day).target(target).techniqueId(b.getTechniqueId());

        if (TrainingRules.KNOWLEDGE.equals(target)) {
            study(ts, sheet, day, b);
            return;
        }

        BombState bomb = sheet.getBombs();
        if (bomb != null && BombRules.trainingBlocked(bomb, target)) {
            entryRepository.save(entry.gain(0).full(false).status(TrainingEntryStatus.LOST)
                    .note("Distensão: este atributo não pode ser treinado").build());
            return;
        }
        if (bomb != null) bomb.getCycles().forEach(c -> c.setTrained(true));

        if (TrainingRules.TECHNIQUE.equals(target)) {
            CharacterTechnique t = b.getTechniqueId() == null ? null
                    : techniqueRepository.findById(b.getTechniqueId())
                    .filter(x -> x.getSheet().getId().equals(sheet.getId())).orElse(null);
            int gain = traits.sheetEvent(TraitEvent.TRAINING_GAIN, sheet, day, "TECHNIQUE:" + b.getTechniqueId(),
                    MasteryRules.trainingGain(sheet.getTal()));
            String lessonNote = null;
            boolean idle = ts.getMode() == TimeSkipMode.IDLE_PERIOD;
            long previous = previousOnTarget(sheet, ts, day, e -> TrainingRules.TECHNIQUE.equals(e.getTarget())
                    && Objects.equals(e.getTechniqueId(), b.getTechniqueId()));
            if (previous >= (idle ? 2 : 4)) { // Sobrecarga no ócio; no TimeSkip o Teto Semanal a substitui
                addFatigue(sheet, false, 1);
                entryRepository.save(entry.gain(0).full(false).status(TrainingEntryStatus.LOST)
                        .note(idle ? OVERLOAD_NOTE : "Teto Semanal: 4 treinos por semana na técnica").build());
                return;
            }
            int fatigue = idle ? overloadFatigue(sheet, previous) : 1;
            boolean learning = t != null && (t.getState() == com.tatakai.manager.martial.entity.TechniqueState.IN_TRAINING
                    || t.getState() == com.tatakai.manager.martial.entity.TechniqueState.REQUESTED);
            // Didática do instrutor vale ao aprender (livro); interação de uma arte vale também na maestria
            boolean artLesson = t != null && t.getState() != com.tatakai.manager.martial.entity.TechniqueState.REQUESTED && isArtLesson(b);
            if (isLesson(b) && (learning || artLesson)) {
                var d = didactics(sheet, b);
                gain += d.bonus();
                lessonNote = " | aula com " + b.getNpcName() + " (" + d.note() + ")";
            }
            if (t != null && t.getState() == com.tatakai.manager.martial.entity.TechniqueState.REQUESTED) {
                // Pedido de aprendizado ainda não liberado: o esforço (Desgaste) acontece, o ganho espera o Mestre
                addFatigue(sheet, false, fatigue);
                entryRepository.save(entry.gain(gain).full(true).status(TrainingEntryStatus.AWAITING)
                        .note(t.getName() + ": aguardando o Mestre liberar o aprendizado").build());
                log(sheet, ActivityCategory.PROGRESSION, "TRAINING", "technique", null, gain, t.getName());
                return;
            }
            String result = t == null ? null : techniqueService.applyTraining(t, gain);
            addFatigue(sheet, false, fatigue);
            entryRepository.save(entry.gain(result == null ? 0 : gain).full(true)
                    .status(result == null ? TrainingEntryStatus.LOST : TrainingEntryStatus.APPLIED)
                    .note(result == null ? (masteryFull(t) ? t.getName() + ": maestria cheia; suba o nível de maestria para voltar a acumular"
                            : "Técnica indisponível para treino")
                            : (t.getName() + ": " + result + (lessonNote == null ? "" : lessonNote))).build());
            log(sheet, ActivityCategory.PROGRESSION, "TRAINING", "technique", null, result == null ? 0 : gain,
                    t == null ? null : t.getName());
            return;
        }

        if (TrainingRules.TRAIT.equals(target)) {
            String refName = isLesson(b) ? interactionRef(b) : null;
            if (refName != null) { // instrutor que só treina um traço/Spec específico
                String chosen = b.getCharacterTraitId() == null ? (b.getDescription() == null ? "" : b.getDescription().strip())
                        : sheet.getTraits().stream().filter(x -> b.getCharacterTraitId().equals(x.getId()))
                        .map(com.tatakai.manager.sheet.entity.CharacterTrait::getName).findFirst().orElse("");
                if (!refName.equalsIgnoreCase(chosen)) {
                    entryRepository.save(entry.gain(0).full(false).status(TrainingEntryStatus.LOST)
                            .note(b.getNpcName() + " só treina: " + refName).build());
                    return;
                }
            }
            int gain = MasteryRules.trainingGain(sheet.getTal());
            String didNote = null;
            boolean didBonus = false;
            if (isLesson(b)) {
                if (didacticUsedThisWeek(sheet, ts, day)) {
                    didNote = "treino com " + b.getNpcName() + " (bônus de didática já usado nesta semana)";
                } else {
                    var d = didactics(sheet, b);
                    gain += d.bonus();
                    didBonus = true;
                    didNote = "treino com " + b.getNpcName() + " (" + d.note() + ")";
                }
            }
            var r = traitTrainingService.apply(sheet, b, gain);
            addFatigue(sheet, r != null && r.mental(), 1);
            entryRepository.save(entry.gain(r == null ? 0 : gain).full(true).didacticBonus(didBonus && r != null)
                    .status(r == null ? TrainingEntryStatus.LOST : TrainingEntryStatus.APPLIED)
                    .note(r == null ? "Traço indisponível para treino" : r.note() + (didNote == null ? "" : " | " + didNote)).build());
            log(sheet, ActivityCategory.PROGRESSION, "TRAINING", "trait", null, r == null ? 0 : gain, r == null ? null : r.note());
            return;
        }

        if (TrainingRules.ART.equals(target)) {
            CharacterArt ca = b.getCharacterArtId() == null ? null
                    : characterArtRepository.findById(b.getCharacterArtId())
                    .filter(x -> x.getSheet().getId().equals(sheet.getId())).orElse(null);
            var st = ca == null ? null : ca.getStatus();
            addFatigue(sheet, false, 1);
            entry.characterArtId(ca == null ? null : ca.getId());
            if (st == com.tatakai.manager.martial.entity.CharacterArtStatus.REQUESTED) {
                entryRepository.save(entry.gain(1).full(true).status(TrainingEntryStatus.AWAITING)
                        .note(ca.getArtName() + ": aguardando o Mestre liberar a arte").build());
                return;
            }
            String result = st == com.tatakai.manager.martial.entity.CharacterArtStatus.LEARNING
                    ? techniqueService.applyLearningTraining(ca) : null;
            entryRepository.save(entry.gain(result == null ? 0 : 1).full(true)
                    .status(result == null ? TrainingEntryStatus.LOST : TrainingEntryStatus.APPLIED)
                    .note(result == null ? "Arte indisponível para aprendizagem" : ca.getArtName() + ": " + result).build());
            log(sheet, ActivityCategory.PROGRESSION, "TRAINING", "art", null, result == null ? 0 : 1,
                    ca == null ? null : ca.getArtName());
            return;
        }

        if (TrainingRules.GRADUATION.equals(target)) {
            CharacterArt ca = b.getCharacterArtId() == null ? null
                    : characterArtRepository.findById(b.getCharacterArtId())
                    .filter(x -> x.getSheet().getId().equals(sheet.getId())).orElse(null);
            entry.characterArtId(b.getCharacterArtId());
            int fatigue = 1;
            if (ts.getMode() == TimeSkipMode.IDLE_PERIOD) {
                long previous = previousOnTarget(sheet, ts, day, e -> TrainingRules.GRADUATION.equals(e.getTarget())
                        && Objects.equals(e.getCharacterArtId(), b.getCharacterArtId()));
                if (previous >= 2) {
                    addFatigue(sheet, false, 1);
                    entryRepository.save(entry.gain(0).full(false).status(TrainingEntryStatus.LOST).note(OVERLOAD_NOTE).build());
                    return;
                }
                fatigue = overloadFatigue(sheet, previous);
            }
            String result;
            String senseiNote = null;
            int senseiPoints = 1;
            if (isLesson(b)) {
                var s = ca == null ? null : sensei(sheet, ca, b);
                result = s == null ? null : techniqueService.applyGraduationTraining(ca, s.points());
                if (s != null) senseiPoints = s.points();
                senseiNote = s == null ? "Sensei indisponível: instrutor sem didática, de graduação não superior ou já usado nesta graduação"
                        : "Sensei " + b.getNpcName() + " +" + s.points();
                if (result != null) {
                    var used = new java.util.ArrayList<>(ca.getSenseiNpcIds() == null ? List.<UUID>of() : ca.getSenseiNpcIds());
                    used.add(b.getNpcId());
                    ca.setSenseiNpcIds(used);
                }
            } else {
                result = ca == null ? null : techniqueService.applyGraduationTraining(ca);
            }
            addFatigue(sheet, false, fatigue);
            entryRepository.save(entry.gain(result == null ? 0 : senseiPoints).full(true)
                    .status(result == null ? TrainingEntryStatus.LOST : TrainingEntryStatus.APPLIED)
                    .note(result == null ? (senseiNote != null ? senseiNote : "Arte indisponível para graduação")
                            : (ca.getArtName() + ": " + result + (senseiNote == null ? "" : " | " + senseiNote)))
                    .build());
            log(sheet, ActivityCategory.PROGRESSION, "TRAINING", "graduation", null, result == null ? 0 : senseiPoints,
                    ca == null ? null : ca.getArtName());
            return;
        }

        trainAttribute(entry, ts, sheet, day, b, target, true);
    }

    private static final String OVERLOAD_NOTE = "Sobrecarga: 3º treino do dia no alvo";

    /** Treinos já registrados neste TimeSkip para o mesmo alvo: no dia (ócio) ou na semana (TimeSkip). */
    private long previousOnTarget(CharacterSheet sheet, TimeSkip ts, short day, Predicate<TrainingEntry> sameTarget) {
        boolean idle = ts.getMode() == TimeSkipMode.IDLE_PERIOD;
        return entryRepository.findBySheetIdAndTimeSkipId(sheet.getId(), ts.getId()).stream()
                .filter(sameTarget)
                .filter(e -> idle ? e.getDayNumber() == day : (e.getDayNumber() - 1) / 7 == (day - 1) / 7)
                .count();
    }

    /** O 2º treino do dia no alvo custa +1 Desgaste (menos com Tipo Corporal Perfeito). */
    private int overloadFatigue(CharacterSheet sheet, long previous) {
        return previous == 1 && !traits.mods(sheet).perfectBody() ? 2 : 1;
    }

    private static boolean masteryFull(CharacterTechnique t) {
        if (t == null || t.getState() != com.tatakai.manager.martial.entity.TechniqueState.ACTIVE
                && t.getState() != com.tatakai.manager.martial.entity.TechniqueState.STORED) return false;
        Integer cap = MasteryRules.nextLevelCost(t.getTrainingPoints(), t.getMastery());
        return cap != null && t.getMasteryPoints() >= cap;
    }

    /** Treino de atributo/recurso (também usado pelo estudo, que treina INT sem didática de instrutor). */
    private void trainAttribute(TrainingEntry.TrainingEntryBuilder entry, TimeSkip ts, CharacterSheet sheet, short day, Booking b,
                                String target, boolean allowDidactics) {
        BombState bomb = sheet.getBombs();
        List<TrainingEntry> sameTs = entryRepository.findBySheetIdAndTimeSkipId(sheet.getId(), ts.getId());
        int week = (day - 1) / 7;
        int nthToday = 1 + (int) sameTs.stream().filter(e -> e.getTarget().equals(target) && e.getDayNumber() == day).count();
        int fullsThisWeek = (int) sameTs.stream().filter(e -> e.getTarget().equals(target) && e.isFull()
                && e.getStatus() != TrainingEntryStatus.LOST && (e.getDayNumber() - 1) / 7 == week).count();
        int kpIndex = (int) entryRepository.countBySheetIdAndTarget(sheet.getId(), "KP") + 1;
        boolean mental = TrainingRules.isMental(target);
        FatigueBand band = SheetRules.fatigueBand(traits.fatiguePoints(sheet, mental));

        boolean portableKit = hasGear(sheet, "KIT_TREINO") && Set.of("STR", "CON", "DEX").contains(target)
                || hasGear(sheet, "CORDA_PULAR_KIT") && Set.of("SP", "DEX").contains(target); // §54: Corda de Pular

        // §55: Abstinência tira 1 Pleno de FOR/CON; um Ciclo dá 1 Pleno extra por alvo (Teto 4)
        int penalty = bomb != null && BombRules.withdrawal(bomb) && Set.of("STR", "CON").contains(target) ? -1 : 0;
        BombState.Cycle extra = bomb == null || mental
                || fullsThisWeek < TrainingRules.fullLimit(ts.getVenue(), portableKit, band, penalty) ? null
                : bomb.getCycles().stream().filter(c -> !c.isAdulterated() && BombRules.cycleTargets(c).contains(target)
                        && !c.getExtraUsed().contains(target)).findFirst().orElse(null);
        TrainingRules.Outcome o = TrainingRules.train(target, sheet.getTal(), sheet.getBodyType(), nthToday,
                fullsThisWeek, kpIndex, band, ts.getVenue(), portableKit, extra == null ? penalty : penalty + 1, traits.mods(sheet).perfectBody());
        if (extra != null && o.full()) extra.getExtraUsed().add(target);
        addFatigue(sheet, mental, o.fatigue());
        int gain = o.lost() ? o.gain() : traits.sheetEvent(TraitEvent.TRAINING_GAIN, sheet, day, target, o.gain());
        String note = o.note();
        boolean didBonus = false;
        if (!o.lost() && allowDidactics && isLesson(b) && !"KP".equals(target)) { // treino com instrutor: bônus de didática no ganho (1× por semana)
            if (didacticUsedThisWeek(sheet, ts, day)) {
                note = (note == null ? "" : note + " | ") + "treino com " + b.getNpcName() + " (bônus de didática já usado nesta semana)";
            } else {
                var d = didactics(sheet, b);
                gain += d.bonus();
                didBonus = true;
                note = (note == null ? "" : note + " | ") + "treino com " + b.getNpcName() + " (" + d.note() + ")";
            }
        }
        entryRepository.save(entry.gain(gain).full(o.full()).didacticBonus(didBonus)
                .status(o.lost() ? TrainingEntryStatus.LOST : TrainingEntryStatus.PENDING).note(note).build());
        log(sheet, ActivityCategory.PROGRESSION, "TRAINING", target, null, gain, o.note());
    }

    /** Estudo (capítulo Conhecimento): treina INT sem didática de instrutor e rende pontos de estudo pelas fontes. */
    private void study(TimeSkip ts, CharacterSheet sheet, short day, Booking b) {
        var intEntry = TrainingEntry.builder().sheet(sheet).timeSkipId(ts.getId()).bookingId(b.getId()).dayNumber(day).target("INT");
        trainAttribute(intEntry, ts, sheet, day, b, "INT", false);
        var r = knowledgeStudy.study(sheet, b);
        entryRepository.save(TrainingEntry.builder().sheet(sheet).timeSkipId(ts.getId()).bookingId(b.getId()).dayNumber(day)
                .target(TrainingRules.KNOWLEDGE).gain(r.points()).full(true)
                .status(r.ok() ? TrainingEntryStatus.APPLIED : TrainingEntryStatus.LOST).note(r.note()).build());
        log(sheet, ActivityCategory.PROGRESSION, "STUDY", "knowledge", null, r.points(), r.note());
    }

    /** Sessão de Forja (§9.3): pontos na Forja em andamento e +2 Desgaste Mental (treino + 1 extra). */
    private void forge(TimeSkip ts, CharacterSheet sheet, short day, Booking b) {
        String result = notebookService.applySession(sheet);
        addFatigue(sheet, true, 2);
        entryRepository.save(TrainingEntry.builder().sheet(sheet).timeSkipId(ts.getId()).bookingId(b.getId())
                .dayNumber(day).target("FORGE").gain(result == null ? 0 : MasteryRules.trainingGain(sheet.getTal()))
                .full(true).status(result == null ? TrainingEntryStatus.LOST : TrainingEntryStatus.APPLIED)
                .note(result == null ? "Nenhuma Forja em andamento" : result).build());
        log(sheet, ActivityCategory.PROGRESSION, "FORGE_SESSION", "forge", null, result, null);
    }

    private static boolean hasGear(CharacterSheet s, String key) {
        return s.getInventory() != null && s.getInventory().stream()
                .anyMatch(i -> !i.isBroken() && i.getQuantity() > 0 && key.equals(i.getEquipmentKey()));
    }

    private void addFatigue(CharacterSheet s, boolean mental, int amount) {
        if (mental) s.setMentalFatigue(s.getMentalFatigue() + amount);
        else s.setPhysicalFatigue(s.getPhysicalFatigue() + amount);
    }

    /** RN-PROG-06 + consolidação RN-PROG-04. */
    private RestQuality rest(CharacterSheet s, RestQuality q) {
        // Kit de Primeiros Socorros (KIT_SOCORROS): se SIMPLE ou COMFORTABLE, eleva a TREATED
        boolean hasFirstAid = s.getInventory() != null && s.getInventory().stream()
                .anyMatch(i -> !i.isBroken() && i.getQuantity() > 0 && "KIT_SOCORROS".equals(i.getEquipmentKey()));
        DoseRules.RestEffect dose = DoseRules.onRest(s.getDoses(), traits.mods(s).noNonBombCollateral()); // §54/§55: Colaterais adiados das Doses
        TraitMods mods = traits.mods(s);
        traits.resetUses(new Actor(null, s, Set.of()), TraitAction.Per.REST);
        traits.sheetEvent(TraitEvent.REST, s, 0, null, 0);
        RestQuality effectiveQuality = BombRules.restQuality(
                TrainingRules.restQuality(q, hasFirstAid, mods.restQualitySteps(), mods.restTreated()),
                dose.restDegrees(), s.getBombs() != null && BombRules.hasEffect(s.getBombs(), "INSONIA"));

        int die = TrainingRules.restDie(effectiveQuality, mods.restDieSteps());
        int conQ = SheetRules.modQ(s.getCon());
        int hp = rollService.rollInternal(s, "2d" + die, "Repouso: HP", null, ActorRole.SYSTEM).getTotal() + conQ;
        int sp = rollService.rollInternal(s, "4d" + die, "Repouso: SP", null, ActorRole.SYSTEM).getTotal() + conQ;
        int effMax = SheetRules.effectiveHpMax(s.getHpMax(), s.getInjuries());
        s.setCurrentHp(mods.restFullHp() ? effMax : Math.min(effMax, s.getCurrentHp() + hp));
        s.setCurrentSp(Math.min(s.getSpMax(), s.getCurrentSp() + sp));
        s.setCurrentKp(s.getKpMax());
        if (effectiveQuality == RestQuality.TREATED) s.setKnockoutSequel(false); // Repouso Tratado apaga a Sequela de Nocaute
        s.setPhysicalFatigue(s.getPhysicalFatigue() + dose.masked());
        int rec = TrainingRules.restFatigueRecovery(effectiveQuality);
        s.setPhysicalFatigue(Math.max(0, s.getPhysicalFatigue() - rec));
        s.setMentalFatigue(Math.max(0, s.getMentalFatigue() - rec));

        // Rolo de Liberação (ROLO): se effectiveQuality != PRECARIOUS e ROLO ativo, -1 Desgaste Físico
        if (effectiveQuality != RestQuality.PRECARIOUS && s.getInventory() != null) {
            boolean hasRolo = s.getInventory().stream()
                    .anyMatch(i -> !i.isBroken() && i.getQuantity() > 0 && "ROLO".equals(i.getEquipmentKey()));
            if (hasRolo) {
                s.setPhysicalFatigue(Math.max(0, s.getPhysicalFatigue() - 1));
            }
        }

        // Doses (§54): Colaterais adiados (Analgésico/Energético, dobrados na dose repetida) e Calmante +1 Mental
        if (dose.mentalRecovery() > 0) s.setMentalFatigue(Math.max(0, s.getMentalFatigue() - dose.mentalRecovery()));
        if (dose.collateral() > 0) s.setPhysicalFatigue(s.getPhysicalFatigue() + dose.collateral());
        s.setMentalFatigue(s.getMentalFatigue() + dose.mentalCollateral());
        for (int i = 0; i < mods.extraFatigueRecovery(); i++) { // traço: no maior Desgaste, empate no Físico
            if (s.getMentalFatigue() > s.getPhysicalFatigue()) s.setMentalFatigue(s.getMentalFatigue() - 1);
            else s.setPhysicalFatigue(Math.max(0, s.getPhysicalFatigue() - 1));
        }
        s.setDoses(new ArrayList<>());
        bombs.onRest(s, null); // Bombas de Luta tomadas fora de combate

        log(s, ActivityCategory.RESOURCE, "REST", "rest", null, effectiveQuality.name(), "+" + hp + " HP, +" + sp + " SP");

        for (TrainingEntry e : entryRepository.findBySheetIdOrderByCreatedAt(s.getId())) {
            if (e.getStatus() != TrainingEntryStatus.PENDING) continue;
            int gain = effectiveQuality == RestQuality.PRECARIOUS ? TrainingRules.precarious(e.getGain()) : e.getGain();
            e.setStatus(TrainingEntryStatus.CONSOLIDATED);
            if (gain <= 0) continue;
            int applied = RESOURCES.contains(e.getTarget()) ? consolidateResource(s, e.getTarget(), gain)
                    : consolidateAttribute(s, Attribute.valueOf(e.getTarget()), gain);
            e.setNote((e.getNote() == null ? "" : e.getNote() + " · ") + "consolidado +" + applied);
        }
        return effectiveQuality;
    }

    private int consolidateAttribute(CharacterSheet s, Attribute a, int gain) {
        int before = s.getAttribute(a);
        int capped = TrainingRules.barrierCap(before, gain);
        int injury = SheetRules.injuryLimiter(s.getInjuries(), a);
        int limiter = SheetRules.attributeLimiter(a, s.getTal(), s.getBodyType(), injury,
                adjustments(s).getOrDefault(a.name(), 0));
        int after = before + beyondLimiter(s, a.name(), before, capped, limiter);
        s.setAttribute(a, after);
        log(s, ActivityCategory.PROGRESSION, "CONSOLIDATE", a.name(), before, after, null);
        return after - before;
    }

    private int consolidateResource(CharacterSheet s, String key, int gain) {
        ResourceType r = ResourceType.valueOf(key);
        int limiter = SheetRules.statusLimiter(r, s.getTal(), s.getBodyType(), adjustments(s).getOrDefault(key, 0)
                - (r == ResourceType.HP ? SheetRules.injuryHp(s.getInjuries())
                   : r == ResourceType.SP ? SheetRules.injurySpLimiter(s.getInjuries()) : 0));
        int before = switch (r) {
            case HP -> s.getHpMax();
            case SP -> s.getSpMax();
            case KP -> s.getKpMax();
        };
        int after = before + beyondLimiter(s, key, before, gain, limiter);
        int added = after - before;
        // RN-REC-02: o atual sobe junto só se estava cheio
        switch (r) {
            case HP -> {
                boolean full = s.getCurrentHp() >= SheetRules.effectiveHpMax(before, s.getInjuries());
                s.setHpMax(after);
                if (full) s.setCurrentHp(s.getCurrentHp() + added);
            }
            case SP -> {
                if (s.getCurrentSp() >= before) s.setCurrentSp(s.getCurrentSp() + added);
                s.setSpMax(after);
            }
            case KP -> {
                if (s.getCurrentKp() >= before) s.setCurrentKp(s.getCurrentKp() + added);
                s.setKpMax(after);
            }
        }
        log(s, ActivityCategory.PROGRESSION, "CONSOLIDATE", key + "max", before, after, null);
        return added;
    }

    /** Até o Limitador entra inteiro; além dele cada treino vale meio ponto (2 treinos = 1), guardado em limiterCarry. */
    private int beyondLimiter(CharacterSheet s, String key, int value, int gain, int limiter) {
        if (traits.mods(s).noLimiter().contains(key)) return gain;
        int within = Math.max(0, Math.min(gain, limiter - value));
        if (within == gain) return gain;
        Map<String, Integer> carry = s.getLimiterCarry() == null ? new HashMap<>() : new HashMap<>(s.getLimiterCarry());
        int halves = carry.getOrDefault(key, 0) + 1;
        carry.put(key, halves % 2);
        s.setLimiterCarry(carry);
        return within + halves / 2;
    }

    private static Map<String, Integer> adjustments(CharacterSheet s) {
        return s.getLimiterAdjustments() == null ? Map.of() : s.getLimiterAdjustments();
    }

    private void log(CharacterSheet s, ActivityCategory cat, String action, String field, Object before, Object after,
                     String reason) {
        activityLog.record(s, null, ActorRole.SYSTEM, cat, action, field, before, after, null, reason);
    }
}
