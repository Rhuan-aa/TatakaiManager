package com.tatakai.manager.sheet;

import com.tatakai.manager.auth.entity.User;
import com.tatakai.manager.build.entity.BuildStatus;
import com.tatakai.manager.campaign.entity.Campaign;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.catalog.entity.Graduation;
import com.tatakai.manager.martial.entity.CharacterArt;
import com.tatakai.manager.martial.entity.CharacterArtStatus;
import com.tatakai.manager.martial.repository.CharacterArtRepository;
import com.tatakai.manager.martial.repository.CharacterTechniqueRepository;
import com.tatakai.manager.martial.service.CharacterTechniqueService;
import com.tatakai.manager.martial.service.MartialNotebookService;
import com.tatakai.manager.progression.entity.RestQuality;
import com.tatakai.manager.progression.entity.TrainingEntry;
import com.tatakai.manager.progression.entity.TrainingEntryStatus;
import com.tatakai.manager.progression.entity.TrainingVenue;
import com.tatakai.manager.progression.repository.TrainingEntryRepository;
import com.tatakai.manager.progression.service.TrainingService;
import com.tatakai.manager.roll.entity.Roll;
import com.tatakai.manager.roll.service.RollService;
import com.tatakai.manager.sheet.entity.BodyType;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.sheet.service.SheetActivityLogService;
import com.tatakai.manager.timeskip.entity.Booking;
import com.tatakai.manager.timeskip.entity.SoloActivityType;
import com.tatakai.manager.timeskip.entity.TimeSkip;
import com.tatakai.manager.timeskip.entity.TimeSkipDay;
import com.tatakai.manager.timeskip.repository.BookingRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("TrainingService — F4a treino e Repouso ao avançar o dia")
class TrainingServiceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private CharacterSheetRepository sheetRepository;
    @Mock private CampaignMemberRepository memberRepository;
    @Mock private TrainingEntryRepository entryRepository;
    @Mock private CharacterTechniqueRepository techniqueRepository;
    @Mock private CharacterArtRepository characterArtRepository;
    @Mock private CharacterTechniqueService techniqueService;
    @Mock private MartialNotebookService notebookService;
    @Mock private RollService rollService;
    @Mock private SheetActivityLogService activityLog;
    @Mock private ApplicationEventPublisher events;
    @Mock private com.tatakai.manager.npc.repository.NpcRepository npcRepository;

    private final com.tatakai.manager.progression.service.TraitTrainingService traitTraining =
            org.mockito.Mockito.mock(com.tatakai.manager.progression.service.TraitTrainingService.class);
    private final com.tatakai.manager.progression.service.KnowledgeStudyService knowledgeStudy =
            org.mockito.Mockito.mock(com.tatakai.manager.progression.service.KnowledgeStudyService.class);
    private TrainingService service;
    private final List<TrainingEntry> entries = new ArrayList<>();
    private final List<Booking> bookings = new ArrayList<>();
    private TimeSkip ts;
    private CharacterSheet sheet;
    private User player;

    @BeforeEach
    void setUp() {
        service = new TrainingService(bookingRepository, sheetRepository, memberRepository, entryRepository,
                techniqueRepository, characterArtRepository, techniqueService, notebookService, rollService,
                activityLog, events,
                new com.tatakai.manager.sheet.service.BombService(rollService, activityLog,
                        org.mockito.Mockito.mock(com.tatakai.manager.campaign.service.CampaignRuleService.class), com.tatakai.manager.trait.FakeTraits.registry()), new com.tatakai.manager.trait.service.TraitRegistry(java.util.List.of()), npcRepository,
                traitTraining, knowledgeStudy);
        Campaign campaign = Campaign.builder().id(UUID.randomUUID()).build();
        player = User.builder().id(UUID.randomUUID()).name("Ana").build();
        CampaignMember m = CampaignMember.builder().id(UUID.randomUUID()).campaign(campaign).user(player)
                .role(Role.PLAYER).build();
        sheet = CharacterSheet.builder().id(UUID.randomUUID()).campaignMember(m).buildStatus(BuildStatus.COMPLETED)
                .bodyType(BodyType.ECTOMORPH).str(5).dex(10).con(10).intl(10).cha(10).men(10).tal(10)
                .hpMax(20).spMax(10).kpMax(3).currentHp(20).currentSp(5).currentKp(1)
                .injuries(new ArrayList<>()).build();
        ts = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign).currentDay((short) 1)
                .venue(TrainingVenue.FIELD).build();

        lenient().when(sheetRepository.findByCampaignMemberCampaignId(campaign.getId())).thenReturn(List.of(sheet));
        lenient().when(bookingRepository.findByTimeSkipDay_TimeSkipId(ts.getId())).thenAnswer(i -> List.copyOf(bookings));
        lenient().when(entryRepository.save(any())).thenAnswer(i -> {
            TrainingEntry e = i.getArgument(0);
            if (!entries.contains(e)) entries.add(e);
            return e;
        });
        lenient().when(entryRepository.findBySheetIdAndTimeSkipId(any(), any())).thenAnswer(i -> List.copyOf(entries));
        lenient().when(entryRepository.findBySheetIdOrderByCreatedAt(any())).thenAnswer(i -> List.copyOf(entries));
        lenient().when(entryRepository.countBySheetIdAndTarget(any(), anyString())).thenAnswer(i ->
                entries.stream().filter(e -> e.getTarget().equals(i.getArgument(1))).count());
        lenient().when(rollService.rollInternal(eq(sheet), anyString(), anyString(), any(), any()))
                .thenAnswer(i -> Roll.builder().total(((String) i.getArgument(1)).startsWith("2d") ? 6 : 12).build());
    }

    private void book(short day, short slot, SoloActivityType type, String target, RestQuality q) {
        TimeSkipDay d = TimeSkipDay.builder().id(UUID.randomUUID()).timeSkip(ts).dayNumber(day).build();
        bookings.add(Booking.builder().id(UUID.randomUUID()).timeSkipDay(d).user(player).slotNumber(slot)
                .soloActivityType(type).trainingTarget(target).restQuality(q).idlePointCost((short) 1).build());
    }

    private com.tatakai.manager.martial.entity.CharacterTechnique lessonTechnique(
            com.tatakai.manager.martial.entity.TechniqueState state) {
        var t = com.tatakai.manager.martial.entity.CharacterTechnique.builder().id(UUID.randomUUID()).sheet(sheet)
                .name("Soco Reto").state(state).trainingPoints(10).build();
        lenient().when(techniqueRepository.findById(t.getId())).thenReturn(Optional.of(t));
        lenient().when(techniqueService.applyTraining(eq(t), org.mockito.ArgumentMatchers.anyInt())).thenReturn("ok");
        return t;
    }

    private void lessonWith(com.tatakai.manager.npc.entity.Didactics didactics,
                            com.tatakai.manager.martial.entity.CharacterTechnique t) {
        UUID npcId = UUID.randomUUID();
        lenient().when(npcRepository.findById(npcId)).thenReturn(Optional.of(
                com.tatakai.manager.npc.entity.Npc.builder().id(npcId).didactics(didactics).build()));
        TimeSkipDay d = TimeSkipDay.builder().id(UUID.randomUUID()).timeSkip(ts).dayNumber((short) 1).build();
        bookings.add(Booking.builder().id(UUID.randomUUID()).timeSkipDay(d).user(player).slotNumber((short) 1)
                .npcId(npcId).soloActivityType(SoloActivityType.TREINO).trainingTarget("TECHNIQUE")
                .techniqueId(t.getId()).idlePointCost((short) 1).build());
    }

    private com.tatakai.manager.martial.entity.CharacterArt senseiSetup(
            com.tatakai.manager.npc.entity.Didactics didactics, com.tatakai.manager.catalog.entity.Graduation npcGrad, UUID[] npcOut) {
        UUID artId = UUID.randomUUID();
        var ca = com.tatakai.manager.martial.entity.CharacterArt.builder().id(UUID.randomUUID()).sheet(sheet).artId(artId)
                .artName("Boxe").graduation(com.tatakai.manager.catalog.entity.Graduation.BEGINNER)
                .status(com.tatakai.manager.martial.entity.CharacterArtStatus.ACTIVE).build();
        lenient().when(characterArtRepository.findById(ca.getId())).thenReturn(Optional.of(ca));
        lenient().when(techniqueService.applyGraduationTraining(eq(ca), org.mockito.ArgumentMatchers.anyInt())).thenReturn("ok");
        UUID npcId = UUID.randomUUID();
        npcOut[0] = npcId;
        lenient().when(npcRepository.findById(npcId)).thenReturn(Optional.of(
                com.tatakai.manager.npc.entity.Npc.builder().id(npcId).name("Mestre Ko").didactics(didactics).build()));
        CharacterSheet npcSheet = CharacterSheet.builder().id(UUID.randomUUID()).npcId(npcId).build();
        lenient().when(sheetRepository.findByNpcId(npcId)).thenReturn(Optional.of(npcSheet));
        lenient().when(characterArtRepository.findBySheetIdOrderByCreatedAt(npcSheet.getId())).thenReturn(List.of(
                com.tatakai.manager.martial.entity.CharacterArt.builder().id(UUID.randomUUID()).sheet(npcSheet).artId(artId)
                        .graduation(npcGrad).status(com.tatakai.manager.martial.entity.CharacterArtStatus.ACTIVE).build()));
        return ca;
    }

    private void senseiBooking(com.tatakai.manager.martial.entity.CharacterArt ca, UUID npcId, short day) {
        TimeSkipDay d = TimeSkipDay.builder().id(UUID.randomUUID()).timeSkip(ts).dayNumber(day).build();
        bookings.add(Booking.builder().id(UUID.randomUUID()).timeSkipDay(d).user(player).slotNumber((short) 1)
                .npcId(npcId).npcName("Mestre Ko").soloActivityType(SoloActivityType.TREINO).trainingTarget("GRADUATION")
                .characterArtId(ca.getId()).idlePointCost((short) 1).build());
    }

    @Test
    @DisplayName("Sensei: instrutor Educador de graduação superior rende 2 pontos e fica marcado para esta graduação")
    void sensei_educator_givesTwo() {
        UUID[] npc = new UUID[1];
        var ca = senseiSetup(com.tatakai.manager.npc.entity.Didactics.EDUCATOR,
                com.tatakai.manager.catalog.entity.Graduation.INTERMEDIATE, npc);
        senseiBooking(ca, npc[0], (short) 1);

        service.processUpTo(ts, (short) 2);

        verify(techniqueService).applyGraduationTraining(ca, 2);
        assertThat(ca.getSenseiNpcIds()).containsExactly(npc[0]);
        assertThat(entries).anyMatch(e -> "GRADUATION".equals(e.getTarget()) && e.getGain() == 2);
    }

    @Test
    @DisplayName("Sensei: graduação do instrutor igual à do aluno não rende (treino perdido)")
    void sensei_notSuperior_lost() {
        UUID[] npc = new UUID[1];
        var ca = senseiSetup(com.tatakai.manager.npc.entity.Didactics.SAGE,
                com.tatakai.manager.catalog.entity.Graduation.BEGINNER, npc);
        senseiBooking(ca, npc[0], (short) 1);

        service.processUpTo(ts, (short) 2);

        org.mockito.Mockito.verify(techniqueService, org.mockito.Mockito.never())
                .applyGraduationTraining(eq(ca), org.mockito.ArgumentMatchers.anyInt());
        assertThat(entries.get(0).getStatus()).isEqualTo(TrainingEntryStatus.LOST);
    }

    @Test
    @DisplayName("Sensei: mesmo instrutor só vale uma vez por graduação; Sem Aptidão não oferece")
    void sensei_secondUse_and_noAptitude_lost() {
        UUID[] npc = new UUID[1];
        var ca = senseiSetup(com.tatakai.manager.npc.entity.Didactics.SAGE,
                com.tatakai.manager.catalog.entity.Graduation.MASTER, npc);
        ca.getSenseiNpcIds().add(npc[0]);
        senseiBooking(ca, npc[0], (short) 1);
        UUID[] npc2 = new UUID[1];
        var ca2 = senseiSetup(com.tatakai.manager.npc.entity.Didactics.NONE,
                com.tatakai.manager.catalog.entity.Graduation.MASTER, npc2);
        senseiBooking(ca2, npc2[0], (short) 1);

        service.processUpTo(ts, (short) 2);

        org.mockito.Mockito.verify(techniqueService, org.mockito.Mockito.never())
                .applyGraduationTraining(any(), org.mockito.ArgumentMatchers.anyInt());
        assertThat(entries).allMatch(e -> e.getStatus() == TrainingEntryStatus.LOST);
    }

    @Test
    @DisplayName("Didática: aula de Educador soma +1 ao aprender técnica em treino")
    void lesson_educator_addsOne() {
        var t = lessonTechnique(com.tatakai.manager.martial.entity.TechniqueState.IN_TRAINING);
        lessonWith(com.tatakai.manager.npc.entity.Didactics.EDUCATOR, t);

        service.processUpTo(ts, (short) 2);

        verify(techniqueService).applyTraining(t, com.tatakai.manager.martial.service.rules.MasteryRules.trainingGain(sheet.getTal()) + 1);
    }

    @Test
    @DisplayName("Técnica ainda não liberada pelo Mestre: o treino fica AGUARDANDO, sem aplicar pontos")
    void technique_requested_isAwaiting() {
        var t = lessonTechnique(com.tatakai.manager.martial.entity.TechniqueState.REQUESTED);
        lessonWith(com.tatakai.manager.npc.entity.Didactics.NONE, t);

        service.processUpTo(ts, (short) 2);

        verify(techniqueService, org.mockito.Mockito.never()).applyTraining(eq(t), org.mockito.ArgumentMatchers.anyInt());
        assertThat(entries).anyMatch(e -> e.getStatus() == TrainingEntryStatus.AWAITING && e.getGain() > 0
                && t.getId().equals(e.getTechniqueId()));
    }

    @Test
    @DisplayName("Aula em técnica ainda REQUESTED: o bônus de didática entra no ganho que fica AGUARDANDO")
    void lesson_requested_addsDidactics() {
        var t = lessonTechnique(com.tatakai.manager.martial.entity.TechniqueState.REQUESTED);
        lessonWith(com.tatakai.manager.npc.entity.Didactics.SAGE, t);

        service.processUpTo(ts, (short) 2);

        assertThat(entries).singleElement().satisfies(e -> {
            assertThat(e.getStatus()).isEqualTo(TrainingEntryStatus.AWAITING);
            assertThat(e.getGain()).isEqualTo(com.tatakai.manager.martial.service.rules.MasteryRules.trainingGain(sheet.getTal()) + 2);
        });
    }

    @Test
    @DisplayName("Maestria cheia: o treino é PERDIDO e a nota manda subir o nível")
    void technique_masteryFull_lost() {
        var t = lessonTechnique(com.tatakai.manager.martial.entity.TechniqueState.ACTIVE);
        t.setMastery(com.tatakai.manager.martial.entity.Mastery.STANDARD);
        t.setMasteryPoints(com.tatakai.manager.martial.service.rules.MasteryRules
                .nextLevelCost(t.getTrainingPoints(), t.getMastery()));
        when(techniqueService.applyTraining(eq(t), org.mockito.ArgumentMatchers.anyInt())).thenReturn(null);
        lessonWith(com.tatakai.manager.npc.entity.Didactics.SAGE, t);

        service.processUpTo(ts, (short) 2);

        assertThat(entries).singleElement().satisfies(e -> {
            assertThat(e.getStatus()).isEqualTo(TrainingEntryStatus.LOST);
            assertThat(e.getGain()).isZero();
            assertThat(e.getNote()).isEqualTo("Soco Reto: maestria cheia; suba o nível de maestria para voltar a acumular");
        });
    }

    private void soloTechnique(com.tatakai.manager.martial.entity.CharacterTechnique t, short day, short slot) {
        book(day, slot, SoloActivityType.TREINO, "TECHNIQUE", null);
        bookings.get(bookings.size() - 1).setTechniqueId(t.getId());
    }

    @Test
    @DisplayName("Sobrecarga (ócio): 2º treino da técnica no dia dá +2 Desgaste, o 3º não rende")
    void technique_dailyOverload() {
        ts.setMode(com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD);
        var t = lessonTechnique(com.tatakai.manager.martial.entity.TechniqueState.ACTIVE);
        soloTechnique(t, (short) 1, (short) 1);
        soloTechnique(t, (short) 1, (short) 2);
        soloTechnique(t, (short) 1, (short) 3);

        service.processUpTo(ts, (short) 2);

        assertThat(entries).extracting(TrainingEntry::getStatus)
                .containsExactly(TrainingEntryStatus.APPLIED, TrainingEntryStatus.APPLIED, TrainingEntryStatus.LOST);
        assertThat(entries.get(2).getGain()).isZero();
        assertThat(entries.get(2).getNote()).isEqualTo("Sobrecarga: 3º treino do dia no alvo");
        assertThat(sheet.getPhysicalFatigue()).isEqualTo(5); // 1 + 2 + 1, +1 do dia sem Repouso
    }

    @Test
    @DisplayName("Sobrecarga (ócio): 3º treino de graduação do dia não rende")
    void graduation_dailyOverload() {
        ts.setMode(com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD);
        UUID[] npc = new UUID[1];
        var ca = senseiSetup(com.tatakai.manager.npc.entity.Didactics.SAGE,
                com.tatakai.manager.catalog.entity.Graduation.MASTER, npc);
        when(techniqueService.applyGraduationTraining(ca)).thenReturn("ok");
        for (short slot = 1; slot <= 2; slot++) {
            book((short) 1, slot, SoloActivityType.TREINO, "GRADUATION", null);
            bookings.get(bookings.size() - 1).setCharacterArtId(ca.getId());
        }
        senseiBooking(ca, npc[0], (short) 1);
        bookings.get(2).setSlotNumber((short) 3);

        service.processUpTo(ts, (short) 2);

        assertThat(entries).extracting(TrainingEntry::getStatus)
                .containsExactly(TrainingEntryStatus.APPLIED, TrainingEntryStatus.APPLIED, TrainingEntryStatus.LOST);
        assertThat(ca.getSenseiNpcIds()).isEmpty(); // Sensei perdido não é gasto
    }

    @Test
    @DisplayName("Teto Semanal (TimeSkip): 5º treino da técnica na semana não rende; a semana seguinte zera")
    void technique_weeklyCap() {
        var t = lessonTechnique(com.tatakai.manager.martial.entity.TechniqueState.ACTIVE);
        for (short day : new short[]{1, 2, 3, 4, 5, 8}) soloTechnique(t, day, (short) 1);

        service.processUpTo(ts, (short) 9);

        assertThat(entries).extracting(TrainingEntry::getStatus).containsExactly(
                TrainingEntryStatus.APPLIED, TrainingEntryStatus.APPLIED, TrainingEntryStatus.APPLIED,
                TrainingEntryStatus.APPLIED, TrainingEntryStatus.LOST, TrainingEntryStatus.APPLIED);
        assertThat(entries.get(4).getNote()).isEqualTo("Teto Semanal: 4 treinos por semana na técnica");
    }

    @Test
    @DisplayName("Aprendizagem: arte pedida fica AGUARDANDO; arte aprendendo soma 1 ponto de aprendizagem")
    void artLearning_awaitingAndLearning() {
        UUID artId = UUID.randomUUID();
        var asked = com.tatakai.manager.martial.entity.CharacterArt.builder().id(UUID.randomUUID()).sheet(sheet).artId(artId)
                .artName("Boxe").graduation(com.tatakai.manager.catalog.entity.Graduation.BEGINNER).learningPoints(0)
                .status(com.tatakai.manager.martial.entity.CharacterArtStatus.REQUESTED).build();
        var learning = com.tatakai.manager.martial.entity.CharacterArt.builder().id(UUID.randomUUID()).sheet(sheet).artId(artId)
                .artName("Judô").graduation(com.tatakai.manager.catalog.entity.Graduation.BEGINNER).learningPoints(2)
                .status(com.tatakai.manager.martial.entity.CharacterArtStatus.LEARNING).build();
        lenient().when(characterArtRepository.findById(asked.getId())).thenReturn(Optional.of(asked));
        lenient().when(characterArtRepository.findById(learning.getId())).thenReturn(Optional.of(learning));
        lenient().when(techniqueService.applyLearningTraining(learning)).thenReturn("aprendizagem 3/6");
        TimeSkipDay d = TimeSkipDay.builder().id(UUID.randomUUID()).timeSkip(ts).dayNumber((short) 1).build();
        bookings.add(Booking.builder().id(UUID.randomUUID()).timeSkipDay(d).user(player).slotNumber((short) 1)
                .soloActivityType(SoloActivityType.TREINO).trainingTarget("ART").characterArtId(asked.getId())
                .idlePointCost((short) 1).build());
        bookings.add(Booking.builder().id(UUID.randomUUID()).timeSkipDay(d).user(player).slotNumber((short) 2)
                .soloActivityType(SoloActivityType.TREINO).trainingTarget("ART").characterArtId(learning.getId())
                .idlePointCost((short) 1).build());

        service.processUpTo(ts, (short) 2);

        assertThat(entries).anyMatch(e -> e.getStatus() == TrainingEntryStatus.AWAITING
                && asked.getId().equals(e.getCharacterArtId()));
        verify(techniqueService).applyLearningTraining(learning);
        assertThat(entries).anyMatch(e -> e.getStatus() == TrainingEntryStatus.APPLIED
                && learning.getId().equals(e.getCharacterArtId()));
    }

    private void attributeLessonWith(com.tatakai.manager.npc.entity.Didactics didactics, String target) {
        attributeLessonWith(didactics, target, (short) 1);
    }

    private void attributeLessonWith(com.tatakai.manager.npc.entity.Didactics didactics, String target, short day) {
        UUID npcId = UUID.randomUUID();
        lenient().when(npcRepository.findById(npcId)).thenReturn(Optional.of(
                com.tatakai.manager.npc.entity.Npc.builder().id(npcId).didactics(didactics).build()));
        TimeSkipDay d = TimeSkipDay.builder().id(UUID.randomUUID()).timeSkip(ts).dayNumber(day).build();
        bookings.add(Booking.builder().id(UUID.randomUUID()).timeSkipDay(d).user(player).slotNumber((short) 1)
                .npcId(npcId).npcName("Mestre Ko").soloActivityType(SoloActivityType.TREINO).trainingTarget(target)
                .idlePointCost((short) 1).build());
    }

    @Test
    @DisplayName("Didática: treino de atributo com Educador soma +1 e Sábio +2 ao ganho")
    void attributeTraining_withInstructor_addsDidactics() {
        attributeLessonWith(com.tatakai.manager.npc.entity.Didactics.EDUCATOR, "DEX");
        service.processUpTo(ts, (short) 2);
        // DEX: base 1 + modQ(10)/2 = 0 + Ectomorfo 1 = 2, +1 do Educador
        assertThat(entries.get(0).getGain()).isEqualTo(3);
        assertThat(entries.get(0).getNote()).contains("Mestre Ko");

        entries.clear();
        bookings.clear();
        attributeLessonWith(com.tatakai.manager.npc.entity.Didactics.SAGE, "DEX", (short) 2);
        service.processUpTo(ts, (short) 3);
        assertThat(entries.get(0).getGain()).isEqualTo(4);
    }

    @Test
    @DisplayName("Didática fora da marcial vale uma vez por semana: dia 2 não recebe, dia 8 (semana seguinte) recebe")
    void attributeTraining_didacticsOncePerWeek() {
        attributeLessonWith(com.tatakai.manager.npc.entity.Didactics.EDUCATOR, "DEX", (short) 1);
        attributeLessonWith(com.tatakai.manager.npc.entity.Didactics.EDUCATOR, "DEX", (short) 2);
        attributeLessonWith(com.tatakai.manager.npc.entity.Didactics.EDUCATOR, "DEX", (short) 8);
        service.processUpTo(ts, (short) 9);
        var byDay = entries.stream().sorted(java.util.Comparator.comparing(TrainingEntry::getDayNumber)).toList();
        assertThat(byDay.get(0).getGain()).isEqualTo(3);  // dia 1: base 2 + 1
        assertThat(byDay.get(1).getGain()).isEqualTo(2);  // dia 2: mesma semana, sem bônus
        assertThat(byDay.get(1).getNote()).contains("já usado nesta semana");
        assertThat(byDay.get(2).getGain()).isEqualTo(3);  // dia 8: semana nova
    }

    @Test
    @DisplayName("Interação travada num traço/Spec: treinar outro alvo com o instrutor perde a sessão")
    void traitTraining_lockedInteraction_otherTarget_lost() {
        attributeLessonWith(com.tatakai.manager.npc.entity.Didactics.SAGE, "TRAIT");
        var npcId = bookings.get(0).getNpcId();
        var it = new com.tatakai.manager.npc.entity.NpcInteraction("Treino", "Faro", "x", (short) 1, "TRAIT", null, "Faro de caçador");
        lenient().when(npcRepository.findById(npcId)).thenReturn(Optional.of(com.tatakai.manager.npc.entity.Npc.builder()
                .id(npcId).didactics(com.tatakai.manager.npc.entity.Didactics.SAGE).interactions(new ArrayList<>(List.of(it))).build()));
        bookings.get(0).setInteractionName("Faro");
        bookings.get(0).setDescription("Outra coisa");

        service.processUpTo(ts, (short) 2);

        assertThat(entries).singleElement().satisfies(e -> {
            assertThat(e.getStatus()).isEqualTo(TrainingEntryStatus.LOST);
            assertThat(e.getNote()).contains("Faro de caçador");
        });
        verify(traitTraining, org.mockito.Mockito.never()).apply(any(), any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    @DisplayName("Estudo de conhecimento: treina INT sem didática e registra os pontos de estudo da sessão")
    void knowledgeStudy_trainsIntAndRecordsPoints() {
        attributeLessonWith(com.tatakai.manager.npc.entity.Didactics.SAGE, "KNOWLEDGE");
        bookings.get(0).setKnowledgeKey("MEDICINA");
        when(knowledgeStudy.study(eq(sheet), any())).thenReturn(
                new com.tatakai.manager.progression.service.KnowledgeStudyService.Result(true, 3, "Medicina: +3 pt de estudo"));

        service.processUpTo(ts, (short) 2);

        var intEntry = entries.stream().filter(e -> "INT".equals(e.getTarget())).findFirst().orElseThrow();
        assertThat(intEntry.getNote() == null || !intEntry.getNote().contains("Mestre Ko")).isTrue(); // sem didática no treino de INT
        var study = entries.stream().filter(e -> "KNOWLEDGE".equals(e.getTarget())).findFirst().orElseThrow();
        assertThat(study.getGain()).isEqualTo(3);
        assertThat(study.getStatus()).isEqualTo(TrainingEntryStatus.APPLIED);
    }

    @Test
    @DisplayName("Traço/Spec: treino com Sábio soma 1 + metade do Talento + 2 de didática e usa o Desgaste do traço")
    void traitTraining_withSage() {
        attributeLessonWith(com.tatakai.manager.npc.entity.Didactics.SAGE, "TRAIT");
        when(traitTraining.apply(eq(sheet), any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(new com.tatakai.manager.progression.service.TraitTrainingService.Result("Mãos Rápidas: 5/6", true));
        service.processUpTo(ts, (short) 2);
        int expected = com.tatakai.manager.martial.service.rules.MasteryRules.trainingGain(sheet.getTal()) + 2;
        verify(traitTraining).apply(eq(sheet), any(), eq(expected));
        assertThat(entries.get(0).getGain()).isEqualTo(expected);
        assertThat(sheet.getMentalFatigue()).isEqualTo(1);
    }

    @Test
    @DisplayName("Didática: treino de atributo com Sem Aptidão rola 1d100 (30 → +0)")
    void attributeTraining_noneRollsD100() {
        attributeLessonWith(com.tatakai.manager.npc.entity.Didactics.NONE, "DEX");
        when(rollService.rollInternal(eq(sheet), eq("1d100"), anyString(), any(), any()))
                .thenReturn(Roll.builder().total(30).build());
        service.processUpTo(ts, (short) 2);
        assertThat(entries.get(0).getGain()).isEqualTo(2);
        assertThat(entries.get(0).getNote()).contains("30");
    }

    @Test
    @DisplayName("Didática: maestria de técnica já aprendida não recebe o bônus")
    void lesson_mastery_noBonus() {
        var t = lessonTechnique(com.tatakai.manager.martial.entity.TechniqueState.ACTIVE);
        lessonWith(com.tatakai.manager.npc.entity.Didactics.SAGE, t);

        service.processUpTo(ts, (short) 2);

        verify(techniqueService).applyTraining(t, com.tatakai.manager.martial.service.rules.MasteryRules.trainingGain(sheet.getTal()));
    }

    @Test
    @DisplayName("Didática: Sem Aptidão rola 1d100 no servidor (77 → +1) e registra a rolagem")
    void lesson_none_rollsD100() {
        var t = lessonTechnique(com.tatakai.manager.martial.entity.TechniqueState.IN_TRAINING);
        lessonWith(com.tatakai.manager.npc.entity.Didactics.NONE, t);
        when(rollService.rollInternal(eq(sheet), eq("1d100"), anyString(), any(), any()))
                .thenReturn(Roll.builder().total(77).build());

        service.processUpTo(ts, (short) 2);

        verify(techniqueService).applyTraining(t, com.tatakai.manager.martial.service.rules.MasteryRules.trainingGain(sheet.getTal()) + 1);
        assertThat(entries.get(0).getNote()).contains("77");
    }

    @Test
    @DisplayName("treino gera ganho pendente e Desgaste; Repouso do mesmo dia consolida e recupera")
    void trainThenRest() {
        book((short) 1, (short) 1, SoloActivityType.TREINO, "DEX", null);
        book((short) 1, (short) 2, SoloActivityType.REPOUSO, null, RestQuality.SIMPLE);

        service.processUpTo(ts, (short) 2);

        // DEX: base 1 + modQ(10)/2 = 0 + Ectomorfo 1 = 2
        assertThat(sheet.getDex()).isEqualTo(12);
        assertThat(entries.get(0).getStatus()).isEqualTo(TrainingEntryStatus.CONSOLIDATED);
        assertThat(sheet.getPhysicalFatigue()).isZero(); // +1 do treino, −1 do Repouso Simples
        assertThat(sheet.getCurrentSp()).isEqualTo(10);   // 5 + 12 + 1, limitado ao máximo
        assertThat(sheet.getCurrentKp()).isEqualTo(3);
        assertThat(ts.getProcessedDay()).isEqualTo((short) 1);
    }

    @Test
    @DisplayName("dia sem Repouso: +1 Desgaste Físico e o ganho fica pendente; não reprocessa dias já processados")
    void noRest() {
        book((short) 1, (short) 1, SoloActivityType.TREINO, "STR", null);

        service.processUpTo(ts, (short) 2);
        assertThat(sheet.getStr()).isEqualTo(5);
        assertThat(entries.get(0).getStatus()).isEqualTo(TrainingEntryStatus.PENDING);
        assertThat(sheet.getPhysicalFatigue()).isEqualTo(2);

        service.processUpTo(ts, (short) 2);
        assertThat(entries).hasSize(1);
    }

    @Test
    @DisplayName("consolidação respeita a Barreira de Inaptidão (6 → 7 bloqueado)")
    void barrier() {
        sheet.setStr(6);
        book((short) 1, (short) 1, SoloActivityType.TREINO, "STR", null);
        book((short) 1, (short) 2, SoloActivityType.REPOUSO, null, RestQuality.COMFORTABLE);

        service.processUpTo(ts, (short) 2);

        assertThat(sheet.getStr()).isEqualTo(6);
    }

    @Test
    @DisplayName("F4b — treino de graduação: 1 ponto na arte (sem TAL), aplicado na hora")
    void graduationTraining() {
        CharacterArt ca = CharacterArt.builder().id(UUID.randomUUID()).sheet(sheet).artName("Karatê")
                .graduation(Graduation.BEGINNER).status(CharacterArtStatus.ACTIVE).build();
        when(characterArtRepository.findById(ca.getId())).thenReturn(Optional.of(ca));
        when(techniqueService.applyGraduationTraining(ca)).thenReturn("graduação 1");
        TimeSkipDay d = TimeSkipDay.builder().id(UUID.randomUUID()).timeSkip(ts).dayNumber((short) 1).build();
        bookings.add(Booking.builder().id(UUID.randomUUID()).timeSkipDay(d).user(player).slotNumber((short) 1)
                .soloActivityType(SoloActivityType.TREINO).trainingTarget("GRADUATION").characterArtId(ca.getId())
                .idlePointCost((short) 1).build());

        service.processUpTo(ts, (short) 2);

        assertThat(entries.get(0).getStatus()).isEqualTo(TrainingEntryStatus.APPLIED);
        assertThat(entries.get(0).getGain()).isEqualTo(1);
        assertThat(entries.get(0).getNote()).isEqualTo("Karatê: graduação 1");
    }

    @Test
    @DisplayName("F4c — sessão de Forja: avança a Forja e dá +2 Desgaste Mental; sem Forja a sessão é perdida")
    void forgeSession() {
        when(notebookService.applySession(sheet)).thenReturn("Forja Golpe 1/9", (String) null);
        book((short) 1, (short) 1, SoloActivityType.FORJA, null, null);
        book((short) 1, (short) 2, SoloActivityType.FORJA, null, null);

        service.processUpTo(ts, (short) 2);

        assertThat(entries).extracting(TrainingEntry::getStatus)
                .containsExactly(TrainingEntryStatus.APPLIED, TrainingEntryStatus.LOST);
        assertThat(sheet.getMentalFatigue()).isEqualTo(4);
    }

    @Test
    @DisplayName("§54: Repouso com kit de socorro, rolo e Doses (Analgésico devolve o Desgaste + Colateral, Calmante +1 Mental)")
    void restWithMedicalKitRollerAndDoses() {
        sheet.setPhysicalFatigue(3); // 5 reais, 2 escondidos pelo Analgésico
        sheet.setMentalFatigue(4);
        var kit = com.tatakai.manager.sheet.entity.InventoryItem.builder().equipmentKey("KIT_SOCORROS").quantity(1).build();
        var rolo = com.tatakai.manager.sheet.entity.InventoryItem.builder().equipmentKey("ROLO").quantity(1).build();
        sheet.setInventory(new ArrayList<>(List.of(kit, rolo)));
        sheet.setDoses(new ArrayList<>(List.of(new com.tatakai.manager.sheet.entity.DoseEntry("ANALGESICO", 1, 2, false),
                new com.tatakai.manager.sheet.entity.DoseEntry("CALMANTE", 1, 0, false))));

        book((short) 1, (short) 1, SoloActivityType.REPOUSO, null, RestQuality.SIMPLE);

        service.processUpTo(ts, (short) 2);

        // kit eleva a Tratado (−2), rolo −1, Colateral do Analgésico +1: 5 − 2 − 1 + 1 = 3
        assertThat(sheet.getPhysicalFatigue()).isEqualTo(3);
        // Calmante: 4 − 2 − 1 = 1
        assertThat(sheet.getMentalFatigue()).isEqualTo(1);
        assertThat(sheet.getDoses()).isEmpty();
    }

    @Test
    @DisplayName("Jogador ocioso não é penalizado em IDLE_PERIOD e recupera em TIMESKIP")
    void idlePlayerIsNotPenalizedAndRecoversInTimeSkip() {
        sheet.setPhysicalFatigue(2);
        ts.setMode(com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD);

        service.processUpTo(ts, (short) 2);
        assertThat(sheet.getPhysicalFatigue()).isEqualTo(2);

        ts.setMode(com.tatakai.manager.timeskip.entity.TimeSkipMode.TIMESKIP);
        service.processUpTo(ts, (short) 3);
        assertThat(sheet.getPhysicalFatigue()).isEqualTo(1);
    }

    private com.tatakai.manager.sheet.entity.BombState.Cycle cycle(String key) {
        var c = com.tatakai.manager.sheet.entity.BombState.Cycle.builder().id(UUID.randomUUID()).key(key).daysLeft(30).build();
        com.tatakai.manager.sheet.service.rules.BombRules.of(sheet).getCycles().add(c);
        return c;
    }

    @Test
    @DisplayName("§55: Ciclo dá 1 Pleno extra por alvo; marca que treinou")
    void extraFullOncePerCycle() {
        ts.setVenue(TrainingVenue.COMMON_GYM);
        var c = cycle("CICLO_PESADO");
        for (short day = 1; day <= 5; day++) book(day, (short) 1, SoloActivityType.TREINO, "STR", null);

        for (short day = 2; day <= 6; day++) {
            sheet.setPhysicalFatigue(0); // isola o limite semanal do Desgaste
            service.processUpTo(ts, day);
        }

        assertThat(entries).extracting(TrainingEntry::isFull).containsExactly(true, true, true, true, false);
        assertThat(c.getExtraUsed()).containsExactly("STR");
        assertThat(c.isTrained()).isTrue();
        assertThat(c.getDaysLeft()).isEqualTo(25);
    }

    @Test
    @DisplayName("§55: Distensão bloqueia o treino do atributo")
    void distensionBlocksTraining() {
        com.tatakai.manager.sheet.service.rules.BombRules.of(sheet).getEffects().add(
                com.tatakai.manager.sheet.entity.BombState.Effect.builder().id(UUID.randomUUID()).kind("DISTENSAO")
                        .target("STR").daysLeft(14).build());
        book((short) 1, (short) 1, SoloActivityType.TREINO, "STR", null);

        service.processUpTo(ts, (short) 2);

        assertThat(entries).singleElement().satisfies(e -> {
            assertThat(e.getStatus()).isEqualTo(TrainingEntryStatus.LOST);
            assertThat(e.getNote()).contains("Distensão");
        });
    }

    @Test
    @DisplayName("§55: Pré-Treino piora o Repouso um grau e cobra +1 Desgaste Mental; só o Tratado efetivo acelera a queda")
    void preWorkoutWorsensRest() {
        sheet.setMentalFatigue(4);
        sheet.setDoses(new ArrayList<>(List.of(new com.tatakai.manager.sheet.entity.DoseEntry("PRE_TREINO", 1, 0, false))));
        com.tatakai.manager.sheet.service.rules.BombRules.of(sheet).setPressure(5);
        book((short) 1, (short) 1, SoloActivityType.REPOUSO, null, RestQuality.TREATED);

        service.processUpTo(ts, (short) 2);

        // Confortável: −1 Mental; Colateral +1 → 4
        assertThat(sheet.getMentalFatigue()).isEqualTo(4);
        assertThat(sheet.getBombs().getCleanDays()).isEqualTo(1);
        assertThat(sheet.getBombs().getTreatedDays()).isZero();
    }
}
