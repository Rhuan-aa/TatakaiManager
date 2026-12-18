package com.tatakai.manager.combat;

import com.tatakai.manager.roll.service.RollProfileService.Calc;

import com.tatakai.manager.auth.entity.User;
import com.tatakai.manager.campaign.entity.Campaign;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.catalog.entity.AssemblyItem;
import com.tatakai.manager.catalog.entity.AssemblyItemKind;
import com.tatakai.manager.catalog.entity.Graduation;
import com.tatakai.manager.catalog.entity.MartialArt;
import com.tatakai.manager.catalog.entity.MoveKind;
import com.tatakai.manager.catalog.entity.TechniqueCore;
import com.tatakai.manager.catalog.repository.MartialArtRepository;
import com.tatakai.manager.catalog.service.ArtCounterCatalog;
import com.tatakai.manager.catalog.service.ConditionCatalog;
import com.tatakai.manager.catalog.service.WeaponCatalog;
import com.tatakai.manager.combat.dto.request.CreateAttackRequest;
import com.tatakai.manager.combat.dto.request.LateCounterRequest;
import com.tatakai.manager.combat.dto.response.AttackResponse;
import com.tatakai.manager.combat.entity.AttackActionKind;
import com.tatakai.manager.combat.entity.AttackOutcome;
import com.tatakai.manager.combat.entity.AttackStatus;
import com.tatakai.manager.combat.entity.AttackTarget;
import com.tatakai.manager.combat.entity.BasicAttack;
import com.tatakai.manager.combat.entity.CombatClassification;
import com.tatakai.manager.combat.entity.CombatCondition;
import com.tatakai.manager.combat.entity.CombatCounter;
import com.tatakai.manager.combat.entity.CombatEvent;
import com.tatakai.manager.combat.entity.CombatEventType;
import com.tatakai.manager.combat.entity.ConditionExpiry;
import com.tatakai.manager.combat.entity.Encounter;
import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.combat.entity.EncounterStatus;
import com.tatakai.manager.combat.entity.Floor;
import com.tatakai.manager.combat.entity.Guard;
import com.tatakai.manager.combat.entity.Hysteria;
import com.tatakai.manager.combat.entity.LateCounter;
import com.tatakai.manager.combat.entity.PendingAttack;
import com.tatakai.manager.combat.entity.ReactionType;
import com.tatakai.manager.combat.entity.StrikeSide;
import com.tatakai.manager.combat.exception.CombatConflictException;
import com.tatakai.manager.combat.exception.InvalidCombatException;
import com.tatakai.manager.combat.repository.AttackTargetRepository;
import com.tatakai.manager.combat.repository.CombatConditionRepository;
import com.tatakai.manager.combat.repository.CombatCounterRepository;
import com.tatakai.manager.combat.repository.CombatEventRepository;
import com.tatakai.manager.combat.repository.EncounterParticipantRepository;
import com.tatakai.manager.combat.repository.EncounterRepository;
import com.tatakai.manager.combat.repository.PendingAttackRepository;
import com.tatakai.manager.combat.service.AttackService;
import com.tatakai.manager.combat.service.MartialService;
import com.tatakai.manager.combat.service.VitalService;
import com.tatakai.manager.combat.service.rules.BaseRules;
import com.tatakai.manager.martial.entity.CharacterArt;
import com.tatakai.manager.martial.entity.CharacterArtStatus;
import com.tatakai.manager.martial.entity.CharacterTechnique;
import com.tatakai.manager.martial.entity.MasteryBonus;
import com.tatakai.manager.martial.entity.TechniqueState;
import com.tatakai.manager.martial.repository.CharacterArtRepository;
import com.tatakai.manager.martial.repository.CharacterTechniqueRepository;
import com.tatakai.manager.progression.entity.Rival;
import com.tatakai.manager.progression.repository.RivalRepository;
import com.tatakai.manager.roll.dto.response.RollMessage;
import com.tatakai.manager.roll.entity.Roll;
import com.tatakai.manager.roll.entity.RollChannel;
import com.tatakai.manager.roll.entity.RollMode;
import com.tatakai.manager.roll.entity.RollPart;
import com.tatakai.manager.roll.entity.RollSourceType;
import com.tatakai.manager.roll.service.RollProfileService;
import com.tatakai.manager.roll.service.RollService;
import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.Dominance;
import com.tatakai.manager.sheet.entity.InjurySeverity;
import com.tatakai.manager.sheet.entity.InjuryType;
import com.tatakai.manager.sheet.entity.InventoryItem;
import com.tatakai.manager.sheet.entity.ItemLocation;
import com.tatakai.manager.sheet.entity.PermanentInjury;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.sheet.service.SheetActivityLogService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
@DisplayName("AttackService — F6b Ataque e reação")
class AttackServiceTest {

    @Mock private EncounterRepository encounters;
    @Mock private EncounterParticipantRepository participants;
    @Mock private CombatConditionRepository conditions;
    @Mock private CombatEventRepository timeline;
    @Mock private PendingAttackRepository attackRepo;
    @Mock private AttackTargetRepository targetRepo;
    @Mock private CharacterSheetRepository sheets;
    @Mock private CharacterTechniqueRepository techniques;
    @Mock private CampaignMemberRepository members;
    @Mock private RollService rolls;
    @Mock private RollProfileService profiles;
    @Mock private SheetActivityLogService activityLog;
    @Mock private ApplicationEventPublisher publisher;
    @Mock private CharacterArtRepository charArts;
    @Mock private MartialArtRepository martialArts;
    @Mock private RivalRepository rivals;
    @Mock private CombatCounterRepository counters;
    @Mock private com.tatakai.manager.campaign.service.CampaignRuleService ruleService;

    private AttackService service;
    private UUID cid;
    private User master, player, other;
    private CharacterSheet sheetA, sheetB, npcSheet;
    private EncounterParticipant pA, pB, pN;
    private Encounter enc;
    private CharacterTechnique tech;
    private final List<CombatCondition> cList = new ArrayList<>();
    private final List<PendingAttack> attackList = new ArrayList<>();
    private final List<AttackTarget> targetList = new ArrayList<>();
    private final Deque<RollMessage> queue = new ArrayDeque<>();
    private final Map<UUID, RollMessage> messages = new HashMap<>();
    private final List<Calc> rollCalcs = new ArrayList<>();
    private final Set<String> modules = new HashSet<>();
    /** Itens da montagem da técnica (§41); vazio = técnica comum de 1 alvo. */
    private final List<AssemblyItem> techItems = new ArrayList<>();
    private int techSp = 2;

    private static CampaignMember member(Campaign c, User u, Role r) {
        return CampaignMember.builder().id(UUID.randomUUID()).campaign(c).user(u).role(r).build();
    }

    private RollMessage msg(int total, int natural, Integer damage) {
        RollMessage m = new RollMessage(UUID.randomUUID(), cid, null, null, "x", "y", RollChannel.PUBLIC, RollMode.QUICK,
                "p", RollSourceType.CUSTOM, null, "s", "f", "f", 0, List.of(), List.of(), 0, total, natural,
                natural == 20, natural == 1, damage, false, null, false, Instant.now(), null);
        messages.put(m.id(), m);
        return m;
    }

    private Calc calc(RollSourceType t, String name, int sp) {
        return new Calc(t, null, name, null, null, sp, 20, 0, List.of(), new RollRules.Dice(1, 6), List.of());
    }

    @BeforeEach
    void setUp() {
        Campaign campaign = Campaign.builder().id(UUID.randomUUID()).build();
        cid = campaign.getId();
        master = User.builder().id(UUID.randomUUID()).name("Mestre").build();
        player = User.builder().id(UUID.randomUUID()).name("Jogador").build();
        other = User.builder().id(UUID.randomUUID()).name("Outro").build();
        lenient().when(members.findByCampaignIdAndUserId(cid, master.getId())).thenReturn(Optional.of(member(campaign, master, Role.MASTER)));
        lenient().when(members.findByCampaignIdAndUserId(cid, player.getId())).thenReturn(Optional.of(member(campaign, player, Role.PLAYER)));
        lenient().when(members.findByCampaignIdAndUserId(cid, other.getId())).thenReturn(Optional.of(member(campaign, other, Role.PLAYER)));

        sheetA = CharacterSheet.builder().id(UUID.randomUUID()).name("Aiko").campaignMember(member(campaign, player, Role.PLAYER))
                .dex(30).con(40).currentHp(50).hpMax(50).currentSp(10).spMax(10).build();
        sheetB = CharacterSheet.builder().id(UUID.randomUUID()).name("Bruno").campaignMember(member(campaign, other, Role.PLAYER))
                .dex(20).con(20).currentHp(40).hpMax(40).currentSp(5).spMax(5).build();
        npcSheet = CharacterSheet.builder().id(UUID.randomUUID()).name("Capanga").npcId(UUID.randomUUID())
                .npcOwnerId(master.getId()).dex(20).con(20).currentHp(30).hpMax(30).currentSp(5).spMax(5).build();
        List<CharacterSheet> all = List.of(sheetA, sheetB, npcSheet);
        lenient().when(sheets.findAllById(any())).thenAnswer(i -> {
            List<UUID> ids = new ArrayList<>();
            ((Iterable<UUID>) i.getArgument(0)).forEach(ids::add);
            return all.stream().filter(s -> ids.contains(s.getId())).toList();
        });

        enc = Encounter.builder().id(UUID.randomUUID()).campaignId(cid).name("Briga").status(EncounterStatus.ACTIVE)
                .round(1).turnCounter(1).currentIndex(0).build();
        lenient().when(encounters.findById(enc.getId())).thenReturn(Optional.of(enc));
        pA = participant(sheetA, 0, false);
        pB = participant(sheetB, 1, false);
        pN = participant(npcSheet, 2, true);
        List<EncounterParticipant> ps = List.of(pA, pB, pN);
        lenient().when(participants.findByEncounterIdOrderByOrderIndex(any())).thenReturn(ps);
        lenient().when(conditions.findByParticipantIdIn(any())).thenAnswer(i -> {
            Collection<UUID> ids = i.getArgument(0);
            return cList.stream().filter(c -> ids.contains(c.getParticipantId())).toList();
        });
        lenient().when(conditions.save(any(CombatCondition.class))).thenAnswer(i -> {
            CombatCondition c = i.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            if (!cList.contains(c)) cList.add(c);
            return c;
        });
        lenient().doAnswer(i -> cList.remove(i.<CombatCondition>getArgument(0))).when(conditions).delete(any(CombatCondition.class));
        lenient().when(attackRepo.save(any(PendingAttack.class))).thenAnswer(i -> {
            PendingAttack a = i.getArgument(0);
            if (a.getId() == null) a.setId(UUID.randomUUID());
            if (!attackList.contains(a)) attackList.add(a);
            return a;
        });
        lenient().when(attackRepo.findByEncounterIdOrderByCreatedAtDesc(any())).thenAnswer(i -> new ArrayList<>(attackList));
        lenient().when(attackRepo.findById(any())).thenAnswer(i -> attackList.stream().filter(a -> a.getId().equals(i.getArgument(0))).findFirst());
        lenient().when(attackRepo.findByEncounterIdAndStatusOrderByCreatedAtDesc(any(), any())).thenAnswer(i ->
                attackList.stream().filter(a -> a.getStatus() == i.getArgument(1)).toList());
        lenient().when(attackRepo.findByEncounterIdAndAttackerIdAndStatus(any(), any(), any())).thenAnswer(i ->
                attackList.stream().filter(a -> a.getAttackerId().equals(i.getArgument(1)) && a.getStatus() == i.getArgument(2)).toList());
        lenient().when(targetRepo.save(any(AttackTarget.class))).thenAnswer(i -> {
            AttackTarget t = i.getArgument(0);
            if (t.getId() == null) t.setId(UUID.randomUUID());
            if (!targetList.contains(t)) targetList.add(t);
            return t;
        });
        lenient().when(targetRepo.findByAttackIdIn(any())).thenAnswer(i -> {
            Collection<UUID> ids = i.getArgument(0);
            return targetList.stream().filter(t -> ids.contains(t.getAttackId())).toList();
        });
        // perfis
        tech = CharacterTechnique.builder().id(UUID.randomUUID()).sheet(sheetA).kind(MoveKind.TECHNIQUE)
                .state(TechniqueState.ACTIVE).name("Jab").build();
        lenient().when(techniques.findById(tech.getId())).thenReturn(Optional.of(tech));
        lenient().when(profiles.technique(any(), any(), any(), any())).thenAnswer(i -> calc(RollSourceType.TECHNIQUE, "Jab", techSp));
        lenient().when(profiles.basic(any(), any(), any())).thenAnswer(i -> calc(RollSourceType.BASIC_ATTACK, "Soco", 1));
        lenient().when(profiles.hasModule(any(), any(), any(), anyString())).thenAnswer(i -> modules.contains((String) i.getArgument(3)));
        lenient().when(profiles.items(any(), any(), any())).thenAnswer(i -> techItems);
        lenient().when(rolls.rollCalc(any(), any(), any(), anyInt(), anyString(), any(), any())).thenAnswer(i -> {
            rollCalcs.add(i.getArgument(2));
            lastAdv.add(i.getArgument(3));
            return queue.poll();
        });
        lenient().when(rolls.message(any())).thenAnswer(i -> messages.get(i.<UUID>getArgument(0)));
    }

    private final List<Integer> lastAdv = new ArrayList<>();
    private com.tatakai.manager.combat.service.MartialService martial;

    private EncounterParticipant participant(CharacterSheet s, int idx, boolean npc) {
        return EncounterParticipant.builder().id(UUID.randomUUID()).encounterId(enc.getId()).sheetId(s.getId())
                .name(s.getName()).npc(npc).orderIndex(idx).paCurrent(5).build();
    }

    private void cond(EncounterParticipant p, String key) {
        cList.add(CombatCondition.builder().id(UUID.randomUUID()).participantId(p.getId()).conditionKey(key)
                .expiresAt(ConditionExpiry.MANUAL).build());
    }

    private CreateAttackRequest basic(AttackActionKind kind, EncounterParticipant... ts) {
        return new CreateAttackRequest(pA.getId(), RollSourceType.BASIC_ATTACK, null, null, BasicAttack.SOCO, kind,
                Arrays.stream(ts).map(EncounterParticipant::getId).toList(), null, null);
    }

    private CreateAttackRequest technique(AttackActionKind kind, EncounterParticipant... ts) {
        return new CreateAttackRequest(pA.getId(), RollSourceType.TECHNIQUE, tech.getId(), null, null, kind,
                Arrays.stream(ts).map(EncounterParticipant::getId).toList(), null, null);
    }

    /** Ataque de A contra o NPC, resposta do Mestre; devolve o alvo resolvido. */
    private AttackResponse.TargetResponse duel(ReactionType rt, RollMessage atk, RollMessage rea) {
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(atk);
        if (rea != null) queue.add(rea);
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        return service.respond(r.id(), r.targets().get(0).id(), rt, master.getId()).targets().get(0);
    }

    @BeforeEach
    void build() {
        martial = new com.tatakai.manager.combat.service.MartialService(charArts, martialArts, techniques, rivals, counters,
                new com.tatakai.manager.catalog.service.ArtCounterCatalog(), timeline);
        lenient().when(counters.findByParticipantIdIn(any())).thenAnswer(i -> new ArrayList<>(counterRows));
        lenient().when(counters.save(any(CombatCounter.class))).thenAnswer(i -> {
            CombatCounter c = i.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            if (!counterRows.contains(c)) counterRows.add(c);
            return c;
        });
        lenient().doAnswer(i -> counterRows.remove(i.<CombatCounter>getArgument(0)))
                .when(counters).delete(any(CombatCounter.class));
        service = new AttackService(encounters, participants, conditions, timeline, attackRepo, targetRepo, sheets,
                techniques, members, rolls, profiles, activityLog, publisher,
                new com.tatakai.manager.combat.service.VitalService(participants, conditions, timeline, activityLog, rolls,
                        new com.tatakai.manager.catalog.service.ConditionCatalog(), profiles, new com.tatakai.manager.trait.service.TraitRegistry(java.util.List.of()), org.mockito.Mockito.mock(com.tatakai.manager.sheet.repository.CharacterSheetRepository.class)), martial, ruleService, new com.tatakai.manager.trait.service.TraitRegistry(java.util.List.of()));
    }

    // ---------- declarar ----------

    @Test
    @DisplayName("Declarar MAJOR: reserva 3 PA e o SP do perfil; aguarda reação")
    void declareMajor() {
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        assertThat(r.status()).isEqualTo(AttackStatus.AWAITING_REACTIONS);
        assertThat(r.reservedPa()).isEqualTo(3);
        assertThat(r.reservedSp()).isEqualTo(2);
        assertThat(pA.getPaCurrent()).isEqualTo(2);
        assertThat(sheetA.getCurrentSp()).isEqualTo(8);
        assertThat(r.targets().get(0).canRespond()).isFalse();
    }

    @Test
    @DisplayName("Declarar com limitação Lenta: 4 PA")
    void declareSlow() {
        modules.add("Lenta");
        assertThat(service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()).reservedPa()).isEqualTo(4);
    }

    @Test
    @DisplayName("MINOR_OFFENSIVE: só com Técnica Rápida ou ataque básico SOCO; senão 400")
    void minorOffensive() {
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MINOR_OFFENSIVE, pN), player.getId()))
                .isInstanceOf(InvalidCombatException.class);
        assertThat(pA.getPaCurrent()).isEqualTo(5);
        modules.add("Técnica Rápida");
        assertThat(service.declare(enc.getId(), technique(AttackActionKind.MINOR_OFFENSIVE, pN), player.getId()).reservedPa()).isEqualTo(2);
        AttackResponse soco = service.declare(enc.getId(), basic(AttackActionKind.MINOR_OFFENSIVE, pB), player.getId());
        assertThat(soco.reservedPa()).isEqualTo(2);
        assertThat(soco.reservedSp()).isEqualTo(1);
    }

    @Test
    @DisplayName("Declarar: PA ou SP insuficiente -> 400 sem debitar")
    void insufficient() {
        pA.setPaCurrent(2);
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()))
                .isInstanceOf(InvalidCombatException.class).hasMessageContaining("PA");
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(1);
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()))
                .isInstanceOf(InvalidCombatException.class).hasMessageContaining("SP");
        assertThat(pA.getPaCurrent()).isEqualTo(5);
        assertThat(sheetA.getCurrentSp()).isEqualTo(1);
    }

    @Test
    @DisplayName("Ataque básico custa 1 SP: declarar debita 1 (uma vez só); com SP 0 -> 400 sem debitar")
    void basicCostsOneSp() {
        sheetA.setCurrentSp(5);
        AttackResponse r = service.declare(enc.getId(), basic(AttackActionKind.MAJOR, pB), player.getId());
        assertThat(r.reservedSp()).isEqualTo(1);
        assertThat(sheetA.getCurrentSp()).isEqualTo(4);
        sheetA.setCurrentSp(0);
        pA.setPaCurrent(5);
        assertThatThrownBy(() -> service.declare(enc.getId(), basic(AttackActionKind.MAJOR, pB), player.getId()))
                .isInstanceOf(InvalidCombatException.class).hasMessageContaining("SP");
        assertThat(pA.getPaCurrent()).isEqualTo(5);
        assertThat(sheetA.getCurrentSp()).isZero();
    }

    @Test
    @DisplayName("Alvo Furtivo ou o próprio atacante -> 400")
    void invalidTargets() {
        cond(pN, "FURTIVO");
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()))
                .isInstanceOf(InvalidCombatException.class);
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pA), player.getId()))
                .isInstanceOf(InvalidCombatException.class);
    }

    @Test
    @DisplayName("Declarar: fora do turno -> 400; outro jogador -> 403")
    void turnAndOwner() {
        enc.setCurrentIndex(1);
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()))
                .isInstanceOf(InvalidCombatException.class);
        enc.setCurrentIndex(0);
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), other.getId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Alvo Vulnerável/Inconsciente: reação NONE automática e resolve na hora")
    void autoNone() {
        cond(pN, "VULNERAVEL");
        queue.add(msg(15, 10, 7));
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        assertThat(r.status()).isEqualTo(AttackStatus.RESOLVED);
        AttackResponse.TargetResponse t = r.targets().get(0);
        assertThat(t.autoResolved()).isTrue();
        assertThat(t.reaction()).isEqualTo(ReactionType.NONE);
        assertThat(t.outcome()).isEqualTo(AttackOutcome.HIT);
        assertThat(t.damage()).isEqualTo(7);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(23);
        assertThat(rollCalcs).hasSize(1); // só o ataque rola
    }

    @Test
    @DisplayName("Detalhes do ataque entram no motivo da rolagem (histórico); região improvisada com penalidade é aceita")
    void attackDetailsInRollPurpose() {
        cond(pN, "VULNERAVEL");
        queue.add(msg(15, 10, 7));
        CreateAttackRequest base = technique(AttackActionKind.MAJOR, pN);
        CreateAttackRequest req = new CreateAttackRequest(base.attackerId(), base.sourceType(), base.sourceId(), null,
                null, base.actionKind(), base.targetIds(), "Costelas", -3, null, null, null, null, null, null, null,
                "Mirei sob o braço dele");
        service.declare(enc.getId(), req, player.getId());
        org.mockito.ArgumentCaptor<String> purpose = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(rolls).rollCalc(any(), any(), any(), anyInt(), purpose.capture(), any(), any());
        assertThat(purpose.getValue()).startsWith("Ataque: ").endsWith("— Mirei sob o braço dele");
    }

    private CreateAttackRequest withAdjustments(CreateAttackRequest base,
                                                List<com.tatakai.manager.roll.dto.request.RollAdjustment> adj, String reason) {
        return new CreateAttackRequest(base.attackerId(), base.sourceType(), base.sourceId(), null, base.basicAttack(),
                base.actionKind(), base.targetIds(), null, null, null, null, null, null, null, null, null, null, null,
                adj, reason);
    }

    @Test
    @DisplayName("Editor de equação: ajuste sem motivo -> 400 antes de gastar PA/SP; dano em ataque sem dano -> 400")
    void adjustments_requireReason() {
        pA.setPaCurrent(5);
        var adj = List.of(new com.tatakai.manager.roll.dto.request.RollAdjustment("HIT",
                com.tatakai.manager.roll.dto.request.RollAdjustment.Kind.VALUE, "Posição", null, 2, null));
        assertThatThrownBy(() -> service.declare(enc.getId(),
                withAdjustments(technique(AttackActionKind.MAJOR, pN), adj, " "), player.getId()))
                .isInstanceOf(InvalidCombatException.class);
        assertThat(pA.getPaCurrent()).isEqualTo(5);
    }

    @Test
    @DisplayName("Editor de equação: ajustes (número, variável, dado) entram no acerto e no dano e o motivo vai para a rolagem")
    void adjustments_appliedOnResolve() {
        lenient().when(profiles.variables(any())).thenReturn(java.util.Map.of(com.tatakai.manager.roll.entity.RollVariable.STR, 3));
        lenient().when(rolls.rollCalc(any(), any(), any(), anyInt(), anyString(), any(), any(), anyString())).thenAnswer(i -> {
            rollCalcs.add(i.getArgument(2));
            lastReason = i.getArgument(7);
            return queue.poll();
        });
        cond(pN, "VULNERAVEL");
        queue.add(msg(15, 10, 7));
        var K = com.tatakai.manager.roll.dto.request.RollAdjustment.Kind.class;
        var adj = List.of(
                new com.tatakai.manager.roll.dto.request.RollAdjustment("HIT", K.getEnumConstants()[0], "Posição alta", null, 2, null),
                new com.tatakai.manager.roll.dto.request.RollAdjustment("DAMAGE", K.getEnumConstants()[1], null,
                        com.tatakai.manager.roll.entity.RollVariable.STR, null, null),
                new com.tatakai.manager.roll.dto.request.RollAdjustment("DAMAGE", K.getEnumConstants()[2], null, null, 1, 4));

        service.declare(enc.getId(), withAdjustments(technique(AttackActionKind.MAJOR, pN), adj, "Parede atrás"), player.getId());

        Calc c = rollCalcs.get(0);
        assertThat(c.hit()).anyMatch(p -> p.source().equals("Posição alta") && p.value() == 2 && p.edited());
        assertThat(c.damage()).anyMatch(p -> p.source().equals("FOR") && p.value() == 3);
        assertThat(c.dice().terms()).contains(new RollRules.Dice(1, 4));
        assertThat(lastReason).isEqualTo("Parede atrás");
    }

    private String lastReason;

    // ---------- responder / cancelar ----------

    @Test
    @DisplayName("Responder: jogador pelo próprio alvo, Mestre por qualquer um; outros 403")
    void respondPermissions() {
        techItems.add(item("Varredura", "Varredura", AssemblyItemKind.MODULE));
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pB, pN), player.getId());
        UUID tb = r.targets().get(0).id();
        UUID tn = r.targets().get(1).id();
        queue.add(msg(10, 10, 5));
        assertThatThrownBy(() -> service.respond(r.id(), tb, ReactionType.NONE, player.getId()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.respond(r.id(), tn, ReactionType.NONE, other.getId()))
                .isInstanceOf(AccessDeniedException.class);
        service.respond(r.id(), tb, ReactionType.NONE, other.getId());
        assertThatThrownBy(() -> service.respond(r.id(), tb, ReactionType.NONE, other.getId()))
                .isInstanceOf(CombatConflictException.class);
        AttackResponse done = service.respond(r.id(), tn, ReactionType.NONE, master.getId());
        assertThat(done.status()).isEqualTo(AttackStatus.RESOLVED);
        assertThat(sheetB.getCurrentHp()).isEqualTo(35);
    }

    @Test
    @DisplayName("Opções de reação só para quem pode responder; Contra indisponível sem SP")
    void options() {
        sheetB.setCurrentSp(0);
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pB), player.getId());
        assertThat(r.targets().get(0).options()).isNull();
        AttackResponse asB = service.list(enc.getId(), AttackStatus.AWAITING_REACTIONS, other.getId()).get(0);
        var opts = asB.targets().get(0).options();
        assertThat(opts).hasSize(4);
        assertThat(opts.stream().filter(o -> o.reaction() == ReactionType.COUNTER).findFirst().get().available()).isFalse();
        assertThatThrownBy(() -> service.respond(r.id(), r.targets().get(0).id(), ReactionType.COUNTER, other.getId()))
                .isInstanceOf(InvalidCombatException.class);
    }

    @Test
    @DisplayName("Cancelar antes de resposta devolve PA e SP; após resposta -> 409; terceiros -> 403")
    void cancel() {
        techItems.add(item("Varredura", "Varredura", AssemblyItemKind.MODULE));
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pB, pN), player.getId());
        assertThatThrownBy(() -> service.cancel(r.id(), other.getId())).isInstanceOf(AccessDeniedException.class);
        AttackResponse c = service.cancel(r.id(), player.getId());
        assertThat(c.status()).isEqualTo(AttackStatus.CANCELLED);
        assertThat(pA.getPaCurrent()).isEqualTo(5);
        assertThat(sheetA.getCurrentSp()).isEqualTo(10);

        AttackResponse r2 = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pB, pN), player.getId());
        service.respond(r2.id(), r2.targets().get(0).id(), ReactionType.NONE, other.getId());
        assertThatThrownBy(() -> service.cancel(r2.id(), player.getId())).isInstanceOf(CombatConflictException.class);
    }

    // ---------- desfechos ----------

    @Test
    @DisplayName("Falha crítica (1 natural): MISS, defensor não rola")
    void fumble() {
        var t = duel(ReactionType.DEFEND, msg(3, 1, 6), null);
        assertThat(t.outcome()).isEqualTo(AttackOutcome.MISS);
        assertThat(t.damage()).isZero();
        assertThat(rollCalcs).hasSize(1);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(30);
    }

    @Test
    @DisplayName("Sem reação: HIT com dano cheio; Esquiva empata e falha; Esquiva maior evita")
    void noneAndDodge() {
        var t = duel(ReactionType.DODGE, msg(15, 10, 8), msg(15, 10, null));
        assertThat(t.outcome()).isEqualTo(AttackOutcome.HIT);
        assertThat(t.damage()).isEqualTo(8);
        var d = duel(ReactionType.DODGE, msg(15, 10, 8), msg(16, 11, null));
        assertThat(d.outcome()).isEqualTo(AttackOutcome.DODGED);
        assertThat(d.damage()).isZero();
    }

    @Test
    @DisplayName("Defender: faixas 50/75/100 e 25% na falha")
    void defendBands() {
        assertThat(duel(ReactionType.DEFEND, msg(15, 10, 10), msg(16, 10, null)).mitigationPct()).isEqualTo(50);
        assertThat(duel(ReactionType.DEFEND, msg(15, 10, 10), msg(20, 10, null)).mitigationPct()).isEqualTo(75);
        var full = duel(ReactionType.DEFEND, msg(15, 10, 10), msg(25, 10, null));
        assertThat(full.mitigationPct()).isEqualTo(100);
        assertThat(full.damage()).isZero();
        var fail = duel(ReactionType.DEFEND, msg(15, 10, 10), msg(10, 10, null));
        assertThat(fail.outcome()).isEqualTo(AttackOutcome.HIT);
        assertThat(fail.mitigationPct()).isEqualTo(25);
        assertThat(fail.damage()).isEqualTo(7);
    }

    @Test
    @DisplayName("Romper Guarda remove os 25% da defesa falha")
    void breakGuard() {
        modules.add("Romper Guarda");
        var fail = duel(ReactionType.DEFEND, msg(15, 10, 10), msg(10, 10, null));
        assertThat(fail.mitigationPct()).isZero();
        assertThat(fail.damage()).isEqualTo(10);
    }

    @Test
    @DisplayName("Contra-ataque com sucesso: ambos recebem dano; com 1,5x só o atacante; SP do defensor -1")
    void counterDamage() {
        queue.add(msg(10, 10, 8));
        queue.add(msg(11, 10, null));
        queue.add(msg(5, 10, 4)); // SOCO do defensor
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        var t = service.respond(r.id(), r.targets().get(0).id(), ReactionType.COUNTER, master.getId()).targets().get(0);
        assertThat(t.outcome()).isEqualTo(AttackOutcome.COUNTERED);
        assertThat(t.damage()).isEqualTo(8);
        assertThat(t.counterDamage()).isEqualTo(4);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(22);
        assertThat(npcSheet.getCurrentSp()).isEqualTo(4);
        assertThat(sheetA.getCurrentHp()).isEqualTo(46);

        pA.setPaCurrent(5);
        queue.add(msg(10, 10, 8));
        queue.add(msg(15, 10, null));
        queue.add(msg(5, 10, 3));
        AttackResponse r2 = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        var t2 = service.respond(r2.id(), r2.targets().get(0).id(), ReactionType.COUNTER, master.getId()).targets().get(0);
        assertThat(t2.damage()).isZero();
        assertThat(t2.counterDamage()).isEqualTo(3);
    }

    @Test
    @DisplayName("Crítico vs crítico: Defender 50%; Esquiva falha")
    void critClash() {
        var d = duel(ReactionType.DEFEND, msg(25, 20, 12), msg(40, 20, null));
        assertThat(d.outcome()).isEqualTo(AttackOutcome.DEFENDED);
        assertThat(d.mitigationPct()).isEqualTo(50);
        assertThat(d.damage()).isEqualTo(6);
        var e = duel(ReactionType.DODGE, msg(25, 20, 12), msg(40, 20, null));
        assertThat(e.outcome()).isEqualTo(AttackOutcome.HIT);
        assertThat(e.damage()).isEqualTo(12);
    }

    @Test
    @DisplayName("Dano: mínimo 1 quando conecta com mitigação < 100%; HP nunca abaixo de 0")
    void damageFloors() {
        var t = duel(ReactionType.DEFEND, msg(15, 10, 1), msg(20, 10, null)); // 75% de 1
        assertThat(t.damage()).isEqualTo(1);
        npcSheet.setCurrentHp(2);
        pA.setPaCurrent(5);
        duel(ReactionType.NONE, msg(15, 10, 50), null);
        assertThat(npcSheet.getCurrentHp()).isZero();
    }

    // ---------- modificadores da reação ----------

    @Test
    @DisplayName("Luta contra Grupo: -(n-1) na reação, contando o atacante atual")
    void groupPenalty() {
        pN.setAttackersThisRound(new ArrayList<>(List.of(pB.getId())));
        duel(ReactionType.DEFEND, msg(15, 10, 5), msg(15, 10, null));
        Calc reaction = rollCalcs.get(1);
        assertThat(reaction.hit().stream().filter(p -> p.source().equals("Luta contra Grupo")).findFirst().get().value()).isEqualTo(-1);
        assertThat(pN.getAttackersThisRound()).containsExactlyInAnyOrder(pB.getId(), pA.getId());
    }

    @Test
    @DisplayName("Timing: +1 por uso anterior resolvido da mesma fonte contra o mesmo alvo")
    void timing() {
        duel(ReactionType.NONE, msg(15, 10, 5), null);
        pA.setPaCurrent(5);
        pN.setAttackersThisRound(new ArrayList<>());
        rollCalcs.clear();
        duel(ReactionType.DEFEND, msg(15, 10, 5), msg(15, 10, null));
        Calc reaction = rollCalcs.get(1);
        assertThat(reaction.hit().stream().anyMatch(p -> p.source().equals("Timing") && p.value() == 1)).isTrue();
    }

    @Test
    @DisplayName("Vantagem do atacante: Imobilizado -1, Desorientado -1, alvo Agarrado +1; reação Derrubado -1")
    void advantages() {
        cond(pA, "IMOBILIZADO");
        cond(pA, "DESORIENTADO");
        cond(pN, "AGARRADO");
        cond(pN, "DERRUBADO");
        duel(ReactionType.DODGE, msg(15, 10, 5), msg(15, 10, null));
        assertThat(lastAdv).containsExactly(-1, -1); // ataque: -1-1+1 ; esquiva: derrubado -1
    }

    // ---------- F6c ----------

    private AttackResponse.TargetResponse regionDuel(String region, RollMessage atk) {
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(atk);
        AttackResponse r = service.declare(enc.getId(), new CreateAttackRequest(pA.getId(), RollSourceType.TECHNIQUE,
                tech.getId(), null, null, AttackActionKind.MAJOR, List.of(pN.getId()), region, null), player.getId());
        return service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId()).targets().get(0);
    }

    @Test
    @DisplayName("F6c: HP 0 por ataque em REAL deixa INCONSCIENTE (HP); em LETHAL, Beira da Morte")
    void hpZeroByAttack() {
        npcSheet.setCurrentHp(3);
        duel(ReactionType.NONE, msg(15, 10, 9), null);
        assertThat(cList).extracting(CombatCondition::getConditionKey).containsExactly("INCONSCIENTE");
        cList.clear();
        npcSheet.setCurrentHp(3);
        pN.setClassification(CombatClassification.LETHAL);
        duel(ReactionType.NONE, msg(15, 10, 9), null);
        assertThat(cList).extracting(CombatCondition::getConditionKey).contains("INCONSCIENTE", "BEIRA_DA_MORTE");
    }

    @Test
    @DisplayName("F6c: ataque marca atacante e alvos como engajados")
    void engaged() {
        duel(ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(pA.isEngagedThisRound()).isTrue();
        assertThat(pN.isEngagedThisRound()).isTrue();
        assertThat(pB.isEngagedThisRound()).isFalse();
    }

    @Test
    @DisplayName("F6c: Ápice dá margem de crítico 19; Fluxo não")
    void apexCritMargin() {
        pA.setAdrenaline(10);
        duel(ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(rollCalcs.get(0).critMargin()).isEqualTo(19);
        pA.setAdrenaline(6);
        rollCalcs.clear();
        duel(ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(rollCalcs.get(0).critMargin()).isEqualTo(20);
    }

    @Test
    @DisplayName("F6c: Fúria +4 no acerto e +1d6 de dano (parcela de dado própria); Relâmpago +2")
    void furyParts() {
        pA.setAdrenaline(10);
        pA.setHysteria(Hysteria.FURY);
        duel(ReactionType.NONE, msg(15, 10, 5), null);
        Calc c = rollCalcs.get(0);
        assertThat(c.hit()).anySatisfy(x -> { assertThat(x.source()).isEqualTo("Fúria"); assertThat(x.value()).isEqualTo(4); });
        assertThat(c.damage()).anySatisfy(x -> {
            assertThat(x.source()).isEqualTo("Fúria +1d6");
            assertThat(x.dice()).hasSize(1);
            assertThat(x.value()).isBetween(1, 6);
        });
        pA.setHysteria(Hysteria.LIGHTNING);
        rollCalcs.clear();
        duel(ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(rollCalcs.get(0).hit()).anySatisfy(x -> assertThat(x.value()).isEqualTo(2));
        assertThat(rollCalcs.get(0).damage()).noneMatch(x -> x.source().startsWith("Fúria"));
    }

    @Test
    @DisplayName("F6c: Fluxo -1 SP (técnica e básico, mín. 0); Dissociação ×2")
    void spAdjustments() {
        pA.setAdrenaline(5);
        assertThat(service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()).reservedSp()).isEqualTo(1);
        pA.setPaCurrent(5);
        assertThat(service.declare(enc.getId(), basic(AttackActionKind.MINOR_OFFENSIVE, pB), player.getId()).reservedSp()).isZero();
        pA.setAdrenaline(0);
        pA.setPaCurrent(5);
        sheetA.setMentalFatigue(12);
        cond(pA, "DISSOCIADO");
        assertThat(service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()).reservedSp()).isEqualTo(4);
    }

    @Test
    @DisplayName("F6c: Dissociado não faz ataque MINOR_OFFENSIVE (400) e ataca/reage com -1 vantagem; Exausto não paga SP")
    void dissociatedAndExhausted() {
        cond(pA, "DISSOCIADO");
        assertThatThrownBy(() -> service.declare(enc.getId(), basic(AttackActionKind.MINOR_OFFENSIVE, pB), player.getId()))
                .isInstanceOf(InvalidCombatException.class);
        cond(pN, "DISSOCIADO");
        duel(ReactionType.DODGE, msg(15, 10, 5), msg(15, 10, null));
        assertThat(lastAdv).containsExactly(-1, -1);

        cList.clear();
        cond(pA, "EXAUSTO");
        pA.setPaCurrent(5);
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()))
                .isInstanceOf(InvalidCombatException.class).hasMessageContaining("Exausto");
    }

    @Test
    @DisplayName("F6c: inconsciente não ataca (400)")
    void unconsciousCannotAttack() {
        cond(pA, "INCONSCIENTE");
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()))
                .isInstanceOf(InvalidCombatException.class);
    }

    @Test
    @DisplayName("F6c: golpe na cabeça tira PQ (1 + Impacto/POWER); outras regiões não; crítico em Queixo ×2")
    void kpLossByRegion() {
        npcSheet.setKpMax(20);
        npcSheet.setCurrentKp(20);
        regionDuel("Tronco", msg(15, 10, 5));
        assertThat(npcSheet.getCurrentKp()).isEqualTo(20);
        regionDuel("Queixo", msg(15, 10, 5));
        assertThat(npcSheet.getCurrentKp()).isEqualTo(19);
        org.mockito.Mockito.lenient().when(profiles.headImpactAndPower(any(), any(), any())).thenReturn(2);
        regionDuel("Têmpora", msg(15, 10, 5));
        assertThat(npcSheet.getCurrentKp()).isEqualTo(16);
        regionDuel("Queixo", msg(25, 20, 5)); // crítico: (1+2)*2 = 6
        assertThat(npcSheet.getCurrentKp()).isEqualTo(10);
    }

    @Test
    @DisplayName("F6c: Muralha reduz a perda de PQ em 1 e dá +4 na reação; esquivado não perde PQ")
    void wallKp() {
        npcSheet.setKpMax(20);
        npcSheet.setCurrentKp(20);
        pN.setAdrenaline(10);
        pN.setHysteria(Hysteria.WALL);
        regionDuel("Queixo", msg(15, 10, 5));
        assertThat(npcSheet.getCurrentKp()).isEqualTo(20);
        pN.setHysteria(Hysteria.FURY);
        pN.setAdrenaline(0);
        pA.setPaCurrent(5);
        queue.add(msg(15, 10, 5));
        queue.add(msg(20, 10, null));
        AttackResponse r = service.declare(enc.getId(), new CreateAttackRequest(pA.getId(), RollSourceType.TECHNIQUE,
                tech.getId(), null, null, AttackActionKind.MAJOR, List.of(pN.getId()), "Queixo", null), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.DODGE, master.getId());
        assertThat(npcSheet.getCurrentKp()).isEqualTo(20);
    }

    @Test
    @DisplayName("F6c: PQ zerado por golpe dispara o teste de Vontade e o desmaio por PQ")
    void kpZeroByHit() {
        npcSheet.setKpMax(6);
        npcSheet.setCurrentKp(1);
        org.mockito.Mockito.lenient().when(rolls.rollInternal(any(), anyString(), anyString(), any(), any()))
                .thenReturn(Roll.builder().total(2).build());
        pA.setPaCurrent(5);
        queue.add(msg(15, 10, 5)); // ataque
        queue.add(msg(5, 10, null)); // Vontade falha
        AttackResponse r = service.declare(enc.getId(), new CreateAttackRequest(pA.getId(), RollSourceType.TECHNIQUE,
                tech.getId(), null, null, AttackActionKind.MAJOR, List.of(pN.getId()), "Nuca", null), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        assertThat(cList).extracting(CombatCondition::getConditionKey).contains("INCONSCIENTE");
    }

    @Test
    @DisplayName("F6c/§32: crítico com dado de dano no máximo cria ferimento permanente (Rompimento) e avisa o Mestre")
    void permanentInjuryWarning() {
        RollMessage crit = new RollMessage(UUID.randomUUID(), cid, null, null, "x", "y", RollChannel.PUBLIC, RollMode.QUICK,
                "p", RollSourceType.CUSTOM, null, "s", "f", "f", 0,
                List.of(new RollPart("DAMAGE", "2d6 (Jab)", 12, List.of(6, 6), false)), List.of(), 0, 25, 20, true, false, 14,
                false, null, false, Instant.now(), null);
        messages.put(crit.id(), crit);
        duel(ReactionType.NONE, crit, null);
        verifyWarn();
        // §32: Rompimento criado na ficha — 14 de 30 HP (47%) = Moderado, −7 HP máx (metade do dano)
        assertThat(npcSheet.getInjuries()).singleElement().satisfies(i -> {
            assertThat(i.getType()).isEqualTo(InjuryType.BLUNT);
            assertThat(i.getSeverity()).isEqualTo(InjurySeverity.MODERATE);
            assertThat(i.getHpMaxReduction()).isEqualTo(7);
            assertThat(i.getLimiterReduction()).isEqualTo(10);
            assertThat(i.getAffectedAttribute()).isNull(); // não localizado
        });
    }

    // ---------- F6d: interação marcial, guarda, Calejamento, contadores, Contra-Ataque Tardio ----------

    private final Map<UUID, List<CharacterArt>> artsOf = new HashMap<>();
    private final List<CombatCounter> counterRows = new ArrayList<>();

    private CharacterArt art(CharacterSheet s, String name, String type, Graduation g, List<String> atk, List<String> rea) {
        UUID id = UUID.randomUUID();
        CharacterArt ca = CharacterArt.builder().id(UUID.randomUUID()).sheet(s).artId(id).artName(name).graduation(g)
                .status(CharacterArtStatus.ACTIVE).createdAt(Instant.now().minusSeconds(100 - artsOf.size())).build();
        lenient().when(martialArts.findById(id)).thenReturn(Optional.of(MartialArt.builder().id(id).name(name)
                .martialType(type).attackSpecializations(atk).reactionSpecializations(rea).build()));
        artsOf.computeIfAbsent(s.getId(), k -> new ArrayList<>()).add(ca);
        lenient().when(charArts.findBySheetIdOrderByCreatedAt(s.getId())).thenAnswer(i -> artsOf.get(s.getId()));
        return ca;
    }

    private void stubBasicWithDes() {
        lenient().when(profiles.basic(any(), any(), any())).thenAnswer(i -> new Calc(RollSourceType.BASIC_ATTACK, null, "Soco",
                null, BasicAttack.SOCO, 1, 20, 0, new ArrayList<>(List.of(new RollPart("HIT", "DES", 3, null, false))),
                new RollRules.Dice(1, 3), List.of()));
    }

    private CreateAttackRequest soco(StrikeSide side) {
        return new CreateAttackRequest(pA.getId(), RollSourceType.BASIC_ATTACK, null, null, BasicAttack.SOCO,
                AttackActionKind.MAJOR, List.of(pN.getId()), null, null, side);
    }

    /** Declara contra o NPC e o Mestre reage. */
    private AttackResponse fight(CreateAttackRequest req, ReactionType rt, RollMessage atk, RollMessage rea) {
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(atk);
        if (rea != null) queue.add(rea);
        AttackResponse r = service.declare(enc.getId(), req, player.getId());
        return service.respond(r.id(), r.targets().get(0).id(), rt, master.getId());
    }

    private boolean hasPart(Calc c, String source) {
        return c.hit().stream().anyMatch(p -> p.source().equals(source));
    }

    private RollPart part(Calc c, String source) {
        return c.hit().stream().filter(p -> p.source().equals(source)).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("F6d: atacante vence a interação -> +1 vantagem no acerto e parcela nomeada")
    void interactionAttackerWins() {
        art(sheetA, "Boxe", "Trocação", Graduation.BEGINNER, List.of(), List.of());
        art(npcSheet, "Judô", "Derrubada", Graduation.BEGINNER, List.of(), List.of());
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(rollCalcs.get(0).advantage()).isEqualTo(1);
        assertThat(hasPart(rollCalcs.get(0), "Interação: Trocação > Derrubada")).isTrue();
    }

    @Test
    @DisplayName("F6d: defensor vence a interação -> +1 vantagem na reação dele (atacante sem vantagem)")
    void interactionDefenderWins() {
        art(sheetA, "Judô", "Derrubada", Graduation.BEGINNER, List.of(), List.of());
        art(npcSheet, "Boxe", "Trocação", Graduation.BEGINNER, List.of(), List.of());
        fight(soco(null), ReactionType.DODGE, msg(15, 10, 5), msg(10, 10, null));
        assertThat(rollCalcs.get(0).advantage()).isZero();
        assertThat(lastAdv.get(1)).isEqualTo(1);
        assertThat(hasPart(rollCalcs.get(1), "Interação: Trocação > Derrubada")).isTrue();
    }

    @Test
    @DisplayName("F6d: GENERAL vence todos; GENERAL x GENERAL = nada")
    void interactionGeneral() {
        art(sheetA, "MMA", "Combate Desarmado - Geral", Graduation.BEGINNER, List.of(), List.of());
        art(npcSheet, "Boxe", "Trocação", Graduation.BEGINNER, List.of(), List.of());
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(rollCalcs.get(0).advantage()).isEqualTo(1);
        artsOf.get(npcSheet.getId()).clear();
        art(npcSheet, "MMA", "Combate Desarmado - Geral", Graduation.BEGINNER, List.of(), List.of());
        rollCalcs.clear();
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(rollCalcs.get(0).advantage()).isZero();
    }

    @Test
    @DisplayName("F6d: Coringa na base ativa do perdedor anula a vantagem do atacante")
    void interactionJoker() {
        art(sheetA, "Boxe", "Trocação", Graduation.BEGINNER, List.of(), List.of());
        art(npcSheet, "Judô", "Derrubada", Graduation.BEGINNER, List.of(), List.of());
        CharacterTechnique base = CharacterTechnique.builder().id(UUID.randomUUID()).sheet(npcSheet).kind(MoveKind.BASE)
                .state(TechniqueState.ACTIVE).name("Postura").bonuses(List.of(MasteryBonus.JOKER)).build();
        lenient().when(techniques.findById(base.getId())).thenReturn(Optional.of(base));
        pN.setActiveBaseId(base.getId());
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(rollCalcs.get(0).advantage()).isZero();
        assertThat(hasPart(rollCalcs.get(0), "Interação anulada por Coringa")).isTrue();
    }

    @Test
    @DisplayName("F6d: tipo efetivo da técnica vem da arte dela, não da arte principal; arte principal escolhida vale")
    void effectiveTypeAndMainArt() {
        CharacterArt boxe = art(sheetA, "Boxe", "Trocação", Graduation.INTERMEDIATE, List.of(), List.of());
        CharacterArt judo = art(sheetA, "Judô", "Derrubada", Graduation.BEGINNER, List.of(), List.of());
        art(npcSheet, "Capoeira", "Raspagem", Graduation.BEGINNER, List.of(), List.of());
        // técnica da arte Judô (Derrubada > Raspagem), apesar de a principal (Boxe) ser Trocação (perde p/ Raspagem)
        tech.setCharacterArt(judo);
        fight(new CreateAttackRequest(pA.getId(), RollSourceType.TECHNIQUE, tech.getId(), null, null,
                AttackActionKind.MAJOR, List.of(pN.getId()), null, null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(rollCalcs.get(0).advantage()).isEqualTo(1);
        // ataque básico usa a arte principal: padrão = maior graduação (Boxe, Trocação, perde p/ Raspagem)
        rollCalcs.clear();
        stubBasicWithDes();
        fight(soco(null), ReactionType.DODGE, msg(15, 10, 5), msg(10, 10, null));
        assertThat(rollCalcs.get(0).advantage()).isZero();
        assertThat(lastAdv.get(lastAdv.size() - 1)).isEqualTo(1);
        // arte principal escolhida = Judô: básico agora vence a Raspagem
        pA.setMainArtId(judo.getId());
        rollCalcs.clear();
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(rollCalcs.get(0).advantage()).isEqualTo(1);
        assertThat(boxe.getId()).isNotEqualTo(judo.getId());
    }

    @Test
    @DisplayName("F6d: ataque básico fora da especialização usa metade do mod; dentro (\"Socos\", \"Geral\") não")
    void basicSpecialization() {
        stubBasicWithDes();
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null); // sem arte -> metade
        assertThat(part(rollCalcs.get(0), "Fora da especialização: DES/2").value()).isEqualTo(1);
        rollCalcs.clear();
        CharacterArt a = art(sheetA, "Karatê", "Trocação", Graduation.BEGINNER, List.of("Chute", "Cotoveladas"), List.of());
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null); // arte sem Soco
        assertThat(hasPart(rollCalcs.get(0), "Fora da especialização: DES/2")).isTrue();
        rollCalcs.clear();
        artsOf.get(sheetA.getId()).clear();
        art(sheetA, "Boxe", "Trocação", Graduation.BEGINNER, List.of("Socos"), List.of());
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(part(rollCalcs.get(0), "DES").value()).isEqualTo(3);
        rollCalcs.clear();
        artsOf.get(sheetA.getId()).clear();
        art(sheetA, "MMA", "Combate Desarmado - Geral", Graduation.BEGINNER, List.of("Geral - Ataques Básicos"), List.of());
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(part(rollCalcs.get(0), "DES").value()).isEqualTo(3);
        assertThat(a).isNotNull();
    }

    @Test
    @DisplayName("F6d: técnica de uma arte do personagem conta como especializada (sem metade)")
    void techniqueNotHalved() {
        fight(new CreateAttackRequest(pA.getId(), RollSourceType.TECHNIQUE, tech.getId(), null, null,
                AttackActionKind.MAJOR, List.of(pN.getId()), null, null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(rollCalcs.get(0).hit().stream().noneMatch(p -> p.source().startsWith("Fora da"))).isTrue();
    }

    @Test
    @DisplayName("F6d: reação fora da especialização usa metade do mod; \"Desvio\" especializa a Esquiva")
    void reactionSpecialization() {
        fight(soco(null), ReactionType.DODGE, msg(15, 10, 5), msg(10, 10, null));
        assertThat(rollCalcs.get(1).hit().get(0).source()).isEqualTo("Fora da especialização: DES/2");
        rollCalcs.clear();
        art(npcSheet, "Capoeira", "Raspagem", Graduation.BEGINNER, List.of(), List.of("Desvio", "Contra-ataque"));
        fight(soco(null), ReactionType.DODGE, msg(15, 10, 5), msg(10, 10, null));
        assertThat(rollCalcs.get(1).hit().get(0).source()).isEqualTo("DES");
        rollCalcs.clear();
        fight(soco(null), ReactionType.DEFEND, msg(15, 10, 5), msg(10, 10, null)); // Defesa não especializada
        assertThat(rollCalcs.get(1).hit().get(0).source()).isEqualTo("Fora da especialização: CON/2");
    }

    @Test
    @DisplayName("F6d: guarda Natural/Invertida, lado do golpe, ambidestro e Derrubado")
    void guardParts() {
        stubBasicWithDes();
        art(sheetA, "Boxe", "Trocação", Graduation.BEGINNER, List.of("Socos"), List.of());
        fight(soco(StrikeSide.FRONT), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(part(rollCalcs.get(0), "Guarda: frente +1").value()).isEqualTo(1);
        // trás na Natural: +1d2 de dano, sem mudança no acerto
        rollCalcs.clear();
        fight(soco(StrikeSide.BACK), ReactionType.NONE, msg(15, 10, 5), null);
        RollPart d = rollCalcs.get(0).damage().stream().filter(p -> p.source().equals("Guarda: trás +1d2")).findFirst().orElseThrow();
        assertThat(d.value()).isBetween(1, 2);
        assertThat(d.dice()).hasSize(1);
        assertThat(hasPart(rollCalcs.get(0), "Guarda invertida: trás −1")).isFalse();
        // trás na Invertida: −1 no acerto
        rollCalcs.clear();
        pA.setGuard(Guard.INVERTED);
        fight(soco(StrikeSide.BACK), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(part(rollCalcs.get(0), "Guarda invertida: trás −1").value()).isEqualTo(-1);
        // ambidestro: sem o −1
        rollCalcs.clear();
        sheetA.setDominance(Dominance.AMBIDEXTROUS);
        fight(soco(StrikeSide.BACK), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(hasPart(rollCalcs.get(0), "Guarda invertida: trás −1")).isFalse();
        // Derrubado = Frontal: nada
        rollCalcs.clear();
        cond(pA, "DERRUBADO");
        fight(soco(StrikeSide.FRONT), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(hasPart(rollCalcs.get(0), "Guarda: frente +1")).isFalse();
        assertThat(rollCalcs.get(0).damage().stream().noneMatch(p -> p.source().startsWith("Guarda"))).isTrue();
    }

    @Test
    @DisplayName("F6d: lado do golpe não vale para Cabeçada/Agarrão; vale para técnica quando informado")
    void guardScope() {
        lenient().when(profiles.basic(any(), any(), any())).thenAnswer(i -> new Calc(RollSourceType.BASIC_ATTACK, null, "Cabeçada",
                null, BasicAttack.CABECADA, 1, 20, 0, new ArrayList<>(), new RollRules.Dice(1, 4), List.of()));
        fight(new CreateAttackRequest(pA.getId(), RollSourceType.BASIC_ATTACK, null, null, BasicAttack.CABECADA,
                AttackActionKind.MAJOR, List.of(pN.getId()), null, null, StrikeSide.FRONT), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(hasPart(rollCalcs.get(0), "Guarda: frente +1")).isFalse();
        rollCalcs.clear();
        fight(new CreateAttackRequest(pA.getId(), RollSourceType.TECHNIQUE, tech.getId(), null, null,
                AttackActionKind.MAJOR, List.of(pN.getId()), null, null, StrikeSide.FRONT), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(hasPart(rollCalcs.get(0), "Guarda: frente +1")).isTrue();
    }

    @Test
    @DisplayName("F6d: Vantagem do Incomum (+1 na reação) e seus cancelamentos")
    void incomum() {
        npcSheet.setDominance(Dominance.LEFT); // NATURAL: pé direito à frente; atacante destro: pé esquerdo
        fight(soco(null), ReactionType.DODGE, msg(15, 10, 5), msg(10, 10, null));
        assertThat(part(rollCalcs.get(1), "Vantagem do Incomum +1").value()).isEqualTo(1);
        // defensor em guarda Frontal: não vale
        rollCalcs.clear();
        pN.setGuard(Guard.FRONTAL);
        fight(soco(null), ReactionType.DODGE, msg(15, 10, 5), msg(10, 10, null));
        assertThat(hasPart(rollCalcs.get(1), "Vantagem do Incomum +1")).isFalse();
        // atacante com Leitura > 0 contra o defensor: não vale
        rollCalcs.clear();
        pN.setGuard(Guard.NATURAL);
        lenient().when(rivals.findBySheetIdOrderByName(sheetA.getId())).thenReturn(List.of(
                Rival.builder().name("Capanga").npcId(npcSheet.getNpcId()).readBonus(1).build()));
        fight(soco(null), ReactionType.DODGE, msg(15, 10, 5), msg(10, 10, null));
        assertThat(hasPart(rollCalcs.get(1), "Vantagem do Incomum +1")).isFalse();
    }

    @Test
    @DisplayName("F6d: Leitura de Oponente do defensor soma o readBonus (por npcId ou nome)")
    void readBonus() {
        lenient().when(rivals.findBySheetIdOrderByName(npcSheet.getId())).thenReturn(List.of(
                Rival.builder().name("Outro nome").npcId(null).readBonus(0).build(),
                Rival.builder().name("aiko").readBonus(2).build()));
        fight(soco(null), ReactionType.DODGE, msg(15, 10, 5), msg(10, 10, null));
        assertThat(part(rollCalcs.get(1), "Leitura de Oponente +2").value()).isEqualTo(2);
    }

    @Test
    @DisplayName("F6d: troca de guarda reinicia o Timing (só ataques resolvidos depois contam)")
    void timingResetByGuardChange() {
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        rollCalcs.clear();
        pN.setGuardChangedAt(Instant.now().plusSeconds(60));
        pN.setAttackersThisRound(new ArrayList<>());
        fight(soco(null), ReactionType.DEFEND, msg(15, 10, 5), msg(15, 10, null));
        assertThat(hasPart(rollCalcs.get(1), "Timing")).isFalse();
        // sem troca de guarda: Timing +1 (controle)
        pN.setGuardChangedAt(null);
        pN.setAttackersThisRound(new ArrayList<>());
        rollCalcs.clear();
        fight(soco(null), ReactionType.DEFEND, msg(15, 10, 5), msg(15, 10, null));
        assertThat(part(rollCalcs.get(1), "Timing").value()).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("F6d: Calejamento reduz o dano depois da % da reação e antes do mínimo 1")
    void calejamento() {
        lenient().when(profiles.calejo(eq(npcSheet), any())).thenReturn(4);
        // sem reação: 10 - 4 = 6
        assertThat(fight(soco(null), ReactionType.NONE, msg(15, 10, 10), null).targets().get(0).damage()).isEqualTo(6);
        // defesa falha (25%): 20 -> 15 -> 11
        assertThat(fight(soco(null), ReactionType.DEFEND, msg(15, 10, 20), msg(10, 10, null)).targets().get(0).damage())
                .isEqualTo(11);
        // defesa 50%: 20 -> 10 -> 6
        assertThat(fight(soco(null), ReactionType.DEFEND, msg(15, 10, 20), msg(16, 10, null)).targets().get(0).damage())
                .isEqualTo(6);
        // mínimo 1 quando a redução passa do dano
        assertThat(fight(soco(null), ReactionType.NONE, msg(15, 10, 3), null).targets().get(0).damage()).isEqualTo(1);
        // 100% de mitigação segue zerando
        assertThat(fight(soco(null), ReactionType.DEFEND, msg(15, 10, 20), msg(25, 10, null)).targets().get(0).damage()).isZero();
    }

    @Test
    @DisplayName("F6d: ataque usa a base ativa nas Opts do perfil")
    void activeBaseInOpts() {
        CharacterTechnique base = CharacterTechnique.builder().id(UUID.randomUUID()).sheet(sheetA).kind(MoveKind.BASE)
                .state(TechniqueState.ACTIVE).name("Postura").build();
        lenient().when(techniques.findById(base.getId())).thenReturn(Optional.of(base));
        pA.setActiveBaseId(base.getId());
        fight(new CreateAttackRequest(pA.getId(), RollSourceType.TECHNIQUE, tech.getId(), null, null,
                AttackActionKind.MAJOR, List.of(pN.getId()), null, null), ReactionType.NONE, msg(15, 10, 5), null);
        org.mockito.ArgumentCaptor<RollProfileService.Opts> cap = org.mockito.ArgumentCaptor.forClass(RollProfileService.Opts.class);
        org.mockito.Mockito.verify(profiles, org.mockito.Mockito.atLeastOnce()).technique(any(), any(), any(), cap.capture());
        assertThat(cap.getAllValues()).allMatch(o -> base.getId().equals(o.baseId()));
        // base que deixou de ser ACTIVE é ignorada em vez de quebrar o ataque
        base.setState(TechniqueState.STORED);
        fight(new CreateAttackRequest(pA.getId(), RollSourceType.TECHNIQUE, tech.getId(), null, null,
                AttackActionKind.MAJOR, List.of(pN.getId()), null, null), ReactionType.NONE, msg(15, 10, 5), null);
    }

    @Test
    @DisplayName("F6d: ataque conectado/defendido dispara eventos dos contadores (HIT, GOT_HIT, DEFEND_SUCCESS)")
    void counterEvents() {
        art(sheetA, "Capoeira", "Raspagem", Graduation.BEGINNER, List.of(), List.of());
        art(npcSheet, "Karatê", "Trocação", Graduation.BEGINNER, List.of(), List.of());
        // acerto sem reação: A (Capoeira) ganha Ritmo
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(counterRows).anyMatch(c -> c.getParticipantId().equals(pA.getId()) && c.getCounterKey().equals("RITMO")
                && c.getValue() == 1);
        // defesa 100% do NPC (Karatê): Foco
        fight(soco(null), ReactionType.DEFEND, msg(15, 10, 5), msg(25, 10, null));
        assertThat(counterRows).anyMatch(c -> c.getParticipantId().equals(pN.getId()) && c.getCounterKey().equals("FOCO")
                && c.getValue() == 1);
    }

    // ----- Contra-Ataque Tardio -----

    private AttackResponse dodged(int atkTotal, int atkDamage) {
        return fight(soco(null), ReactionType.DODGE, msg(atkTotal, 10, atkDamage), msg(atkTotal + 5, 10, null));
    }

    private LateCounterRequest lateBasic() {
        return new LateCounterRequest(RollSourceType.BASIC_ATTACK, null, null, BasicAttack.SOCO);
    }

    @Test
    @DisplayName("F6d: Contra-Tardio com sucesso (> total original) dá o dano do perfil no atacante e gasta SP, sem PA")
    void lateCounterSuccess() {
        AttackResponse r = dodged(10, 8);
        assertThat(r.targets().get(0).canLateCounter()).isTrue();
        queue.add(msg(20, 10, 6));
        int pa = pN.getPaCurrent();
        AttackResponse out = service.lateCounter(r.id(), r.targets().get(0).id(), lateBasic(), master.getId());
        var t = out.targets().get(0);
        assertThat(t.lateCounter()).isEqualTo(LateCounter.SUCCESS);
        assertThat(t.lateCounterDamage()).isEqualTo(6);
        assertThat(t.canLateCounter()).isFalse();
        assertThat(t.lateCounterRoll()).isNotNull();
        assertThat(sheetA.getCurrentHp()).isEqualTo(44);
        assertThat(npcSheet.getCurrentSp()).isEqualTo(4);
        assertThat(pN.getPaCurrent()).isEqualTo(pa);
    }

    @Test
    @DisplayName("F6d: Contra-Tardio com mitigação por Calejamento do atacante")
    void lateCounterCalejo() {
        lenient().when(profiles.calejo(eq(sheetA), any())).thenReturn(4);
        AttackResponse r = dodged(10, 8);
        queue.add(msg(20, 10, 6));
        service.lateCounter(r.id(), r.targets().get(0).id(), lateBasic(), master.getId());
        assertThat(sheetA.getCurrentHp()).isEqualTo(48); // 6 - 4 = 2
    }

    @Test
    @DisplayName("F6d: Contra-Tardio que falha vira falha crítica: dano integral do ataque original no alvo")
    void lateCounterFail() {
        AttackResponse r = dodged(10, 8);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(30);
        queue.add(msg(5, 10, null));
        AttackResponse out = service.lateCounter(r.id(), r.targets().get(0).id(), lateBasic(), master.getId());
        var t = out.targets().get(0);
        assertThat(t.lateCounter()).isEqualTo(LateCounter.FAIL);
        assertThat(t.lateCounterDamage()).isEqualTo(8);
        assertThat(t.damage()).isEqualTo(8);
        assertThat(t.outcome()).isEqualTo(AttackOutcome.HIT);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(22);
    }

    @Test
    @DisplayName("F6d: falha com Resposta Segura na variação -> SAFE, sem dano extra")
    void lateCounterSafe() {
        CharacterTechnique techN = CharacterTechnique.builder().id(UUID.randomUUID()).sheet(npcSheet).kind(MoveKind.TECHNIQUE)
                .state(TechniqueState.ACTIVE).name("Contra").build();
        lenient().when(techniques.findById(techN.getId())).thenReturn(Optional.of(techN));
        modules.add("Resposta Segura");
        AttackResponse r = dodged(10, 8);
        queue.add(msg(5, 10, null));
        AttackResponse out = service.lateCounter(r.id(), r.targets().get(0).id(),
                new LateCounterRequest(RollSourceType.TECHNIQUE, techN.getId(), null, null), master.getId());
        assertThat(out.targets().get(0).lateCounter()).isEqualTo(LateCounter.SAFE);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(30);
    }

    @Test
    @DisplayName("F6d: Contra-Tardio 1x por alvo; janela fecha no próximo next-turn; exige Defender/Esquiva bem-sucedidos")
    void lateCounterGuards() {
        AttackResponse r = dodged(10, 8);
        UUID tid = r.targets().get(0).id();
        queue.add(msg(20, 10, 6));
        service.lateCounter(r.id(), tid, lateBasic(), master.getId());
        assertThatThrownBy(() -> service.lateCounter(r.id(), tid, lateBasic(), master.getId()))
                .isInstanceOf(CombatConflictException.class);

        AttackResponse r2 = dodged(10, 8);
        enc.setTurnCounter(enc.getTurnCounter() + 1); // next-turn
        assertThatThrownBy(() -> service.lateCounter(r2.id(), r2.targets().get(0).id(), lateBasic(), master.getId()))
                .isInstanceOf(CombatConflictException.class);
        assertThat(service.list(enc.getId(), AttackStatus.RESOLVED, master.getId()).get(0).targets().get(0).canLateCounter()).isFalse();
        enc.setTurnCounter(enc.getTurnCounter() - 1);

        AttackResponse hit = fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThatThrownBy(() -> service.lateCounter(hit.id(), hit.targets().get(0).id(), lateBasic(), master.getId()))
                .isInstanceOf(InvalidCombatException.class);
    }

    @Test
    @DisplayName("F6d: Contra-Tardio — só o dono do alvo ou o Mestre; SP insuficiente -> 400 sem debitar")
    void lateCounterPermissions() {
        AttackResponse r = fight(soco(null), ReactionType.DODGE, msg(10, 10, 8), msg(15, 10, null));
        assertThatThrownBy(() -> service.lateCounter(r.id(), r.targets().get(0).id(), lateBasic(), player.getId()))
                .isInstanceOf(AccessDeniedException.class);
        npcSheet.setCurrentSp(0);
        assertThatThrownBy(() -> service.lateCounter(r.id(), r.targets().get(0).id(), lateBasic(), master.getId()))
                .isInstanceOf(InvalidCombatException.class).hasMessageContaining("SP");
        assertThat(npcSheet.getCurrentSp()).isZero();
    }

    private void verifyWarn() {
        org.mockito.ArgumentCaptor<CombatEvent> cap = org.mockito.ArgumentCaptor.forClass(CombatEvent.class);
        org.mockito.Mockito.verify(timeline, org.mockito.Mockito.atLeastOnce()).save(cap.capture());
        assertThat(cap.getAllValues()).anyMatch(ev -> ev.getType() == CombatEventType.GM
                && ev.getText().toLowerCase().contains("ferimento permanente"));
    }

    // ---------- §30: efeitos de módulo no acerto ----------

    private final List<com.tatakai.manager.catalog.entity.AssemblyItem> effectItems = new ArrayList<>();

    private void effect(String module, boolean onDie) {
        com.tatakai.manager.catalog.entity.AssemblyItem it = new com.tatakai.manager.catalog.entity.AssemblyItem();
        it.setModule(module);
        it.setQty(module.equals("Roubar Tempo") ? 2 : 1);
        it.setKind(com.tatakai.manager.catalog.entity.AssemblyItemKind.EFFECT);
        it.setOnDie(onDie);
        effectItems.add(it);
        lenient().when(profiles.effects(any(), any(), any())).thenAnswer(x -> effectItems);
        lenient().when(profiles.items(any(), any(), any())).thenAnswer(x -> effectItems);
        lenient().when(profiles.attribute(any(), any())).thenAnswer(x -> calc(RollSourceType.ATTRIBUTE_TEST, "Teste", 0));
    }

    private List<String> timelineTexts() {
        org.mockito.ArgumentCaptor<CombatEvent> cap = org.mockito.ArgumentCaptor.forClass(CombatEvent.class);
        org.mockito.Mockito.verify(timeline, org.mockito.Mockito.atLeastOnce()).save(cap.capture());
        return cap.getAllValues().stream().map(CombatEvent::getText).toList();
    }

    @Test
    @DisplayName("§30: Derrubar no acerto — alvo falha na resistência (FOR vs total do ataque): Derrubado + dano de Derrubada")
    void effectTakedown() {
        effect("Derrubar", false);
        queue.add(msg(15, 10, 5));
        queue.add(msg(12, 9, null)); // resistência 12 < 15
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        assertThat(cList).anyMatch(c -> c.getParticipantId().equals(pN.getId()) && c.getConditionKey().equals("DERRUBADO"));
        assertThat(npcSheet.getCurrentHp()).isEqualTo(30 - 5 - 1); // golpe + Derrubada (peso 0 → mín. 1)
    }

    @Test
    @DisplayName("§30: resistência igual ao ataque evita o efeito; Roubar Tempo tira PA no próximo turno")
    void effectResistedAndStealPa() {
        effect("Atordoar", false);
        effect("Roubar Tempo", false);
        queue.add(msg(15, 10, 5));
        queue.add(msg(15, 9, null)); // resiste ao Atordoar (empate)
        queue.add(msg(3, 2, null));  // falha no Roubar Tempo
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        assertThat(cList).noneMatch(c -> c.getConditionKey().equals("ATORDOADO"));
        assertThat(pN.getPaLossNext()).isEqualTo(2);
    }

    @Test
    @DisplayName("§30: efeito no dado só com 17+; crítico com Crítico Implacável aplica sem teste; sem regra vira aviso")
    void effectOnDieCritAndManual() {
        effect("Atordoar", true);
        effect("Interromper", false);
        queue.add(msg(15, 12, 5)); // natural 12: Atordoar no dado não dispara
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        assertThat(cList).noneMatch(c -> c.getConditionKey().equals("ATORDOADO"));
        assertThat(timelineTexts()).anyMatch(t -> t.contains("Interromper") && t.contains("manualmente"));

        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        int before = rollCalcs.size();
        modules.add("Crítico Implacável");
        queue.add(msg(25, 20, 5)); // crítico com Crítico Implacável: sem teste de resistência
        r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        assertThat(cList).anyMatch(c -> c.getParticipantId().equals(pN.getId()) && c.getConditionKey().equals("ATORDOADO"));
        assertThat(rollCalcs.size() - before).isEqualTo(1); // só o ataque
    }

    @Test
    @DisplayName("Vulnerável não reage, mas o ataque precisa de total ≥ 10: 9 erra, 10 acerta")
    void vulnerableNeedsNd10() {
        cond(pN, "VULNERAVEL");
        queue.add(msg(9, 8, 5));
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        assertThat(r.status()).isEqualTo(AttackStatus.RESOLVED); // sem reação: resolve na hora
        assertThat(r.targets().get(0).outcome()).isEqualTo(AttackOutcome.MISS);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(30);

        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(msg(10, 9, 5));
        r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        assertThat(r.targets().get(0).outcome()).isEqualTo(AttackOutcome.HIT);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(25);
    }

    @Test
    @DisplayName("Atordoado reage (sem Contra-ataque) e com desvantagem")
    void stunnedReactsWithDisadvantage() {
        cond(pN, "ATORDOADO");
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), master.getId());
        assertThat(r.status()).isEqualTo(AttackStatus.AWAITING_REACTIONS);
        AttackResponse.TargetResponse t = r.targets().get(0);
        assertThat(t.options()).filteredOn(o -> o.reaction() == ReactionType.COUNTER)
                .singleElement().satisfies(o -> assertThat(o.available()).isFalse());
        assertThatThrownBy(() -> service.respond(r.id(), t.id(), ReactionType.COUNTER, master.getId()))
                .isInstanceOf(InvalidCombatException.class);
        queue.add(msg(15, 10, 7));
        queue.add(msg(18, 15, null));
        service.respond(r.id(), t.id(), ReactionType.DODGE, master.getId());
        assertThat(lastAdv.get(lastAdv.size() - 1)).isEqualTo(-1);
    }

    @Test
    @DisplayName("Paralisado: não age; para reagir passa em Vontade ND 15 (falhou -> sem reação), e reage com desvantagem")
    void paralyzedReaction() {
        cond(pN, "PARALISADO");
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), master.getId());
        queue.add(msg(15, 10, 7));
        queue.add(msg(10, 9, null)); // Vontade 10 < 15: não reage
        AttackResponse.TargetResponse t = service.respond(r.id(), r.targets().get(0).id(), ReactionType.DODGE, master.getId())
                .targets().get(0);
        assertThat(t.reaction()).isEqualTo(ReactionType.NONE);
        assertThat(t.outcome()).isEqualTo(AttackOutcome.HIT);

        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        AttackResponse r2 = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), master.getId());
        queue.add(msg(15, 10, 7));
        queue.add(msg(16, 14, null)); // Vontade ok
        queue.add(msg(18, 15, null)); // esquiva
        AttackResponse.TargetResponse t2 = service.respond(r2.id(), r2.targets().get(0).id(), ReactionType.DODGE, master.getId())
                .targets().get(0);
        assertThat(t2.outcome()).isEqualTo(AttackOutcome.DODGED);
        assertThat(lastAdv.get(lastAdv.size() - 1)).isEqualTo(-1);

        cond(pA, "PARALISADO");
        pA.setPaCurrent(5);
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()))
                .isInstanceOf(InvalidCombatException.class);
    }

    @Test
    @DisplayName("§31: base do defensor soma Guarda/Penalidade na reação certa (previsto e rolagem)")
    void defenderBaseInReactions() {
        com.tatakai.manager.catalog.entity.AssemblyItem g = new com.tatakai.manager.catalog.entity.AssemblyItem();
        g.setModule("Guarda");
        g.setLabel("Guarda +3 em Defender");
        com.tatakai.manager.catalog.entity.AssemblyItem pen = new com.tatakai.manager.catalog.entity.AssemblyItem();
        pen.setModule("Penalidade");
        pen.setLabel("Penalidade −2 em Esquiva");
        pN.setActiveBaseId(UUID.randomUUID());
        lenient().when(profiles.baseProfile(eq(npcSheet), eq(pN.getActiveBaseId())))
                .thenReturn(com.tatakai.manager.combat.service.rules.BaseRules.profile("Fudo Dachi", List.of(g, pen), false));

        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        AttackResponse.TargetResponse t = service.list(enc.getId(), AttackStatus.AWAITING_REACTIONS, master.getId()).stream()
                .filter(x -> x.id().equals(r.id())).findFirst().get().targets().get(0);
        int defend = t.options().stream().filter(o -> o.reaction() == ReactionType.DEFEND).findFirst().get().predictedBonus();
        int dodge = t.options().stream().filter(o -> o.reaction() == ReactionType.DODGE).findFirst().get().predictedBonus();
        assertThat(defend - (com.tatakai.manager.roll.service.rules.RollRules.modOrZero(npcSheet.getCon()))).isEqualTo(3);
        assertThat(dodge - (com.tatakai.manager.roll.service.rules.RollRules.modOrZero(npcSheet.getDex()))).isEqualTo(-2);

        queue.add(msg(15, 10, 5));
        queue.add(msg(18, 15, null));
        service.respond(r.id(), t.id(), ReactionType.DEFEND, master.getId());
        assertThat(rollCalcs.get(rollCalcs.size() - 1).hit())
                .anyMatch(part -> part.source().startsWith("Guarda (base: Fudo Dachi)") && part.value() == 3);
    }

    @Test
    @DisplayName("Crítico Garantido = dano crítico no alvo (dados de dano de novo), não acerto crítico")
    void guaranteedCrit() {
        pA.setTeam(1);
        pB.setTeam(1);
        pN.setTeam(2); // NPC sozinho no time: ninguém reage por ele
        lenient().when(rolls.rollInternal(any(), anyString(), anyString(), any(), any()))
                .thenAnswer(x -> Roll.builder().total(4).build());
        cList.add(CombatCondition.builder().id(UUID.randomUUID()).participantId(pN.getId()).conditionKey("INCONSCIENTE")
                .note("PQ").expiresAt(ConditionExpiry.COUNTER).turnsRemaining(3).build());
        queue.add(msg(15, 10, 3));
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        assertThat(rollCalcs.get(rollCalcs.size() - 1).critMargin()).isEqualTo(20); // o acerto não muda
        assertThat(r.targets().get(0).damage()).isEqualTo(3 + 4);                  // 1d6 extra no mock = 4
        org.mockito.Mockito.verify(rolls).rollInternal(any(), org.mockito.ArgumentMatchers.eq("1d6"), anyString(), any(), any());

        // inconsciente por HP não garante
        cList.get(cList.size() - 1).setNote("HP");
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(msg(15, 10, 3));
        r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        assertThat(r.targets().get(0).damage()).isEqualTo(3);

        // ferimento não tratado no braço + ataque localizado no braço: dano crítico mesmo com reação (se conectar)
        cList.clear();
        npcSheet.getInjuries().add(PermanentInjury.builder().type(InjuryType.BLUNT).region("Braço esquerdo (Membro Inútil)")
                .severity(InjurySeverity.MINOR).build());
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        r = service.declare(enc.getId(), new CreateAttackRequest(pA.getId(), RollSourceType.TECHNIQUE, tech.getId(), null, null,
                AttackActionKind.MAJOR, List.of(pN.getId()), "braço", -2), player.getId());
        queue.add(msg(15, 10, 5));
        AttackResponse.TargetResponse t = service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId())
                .targets().get(0);
        assertThat(t.damage()).isEqualTo(5 + 4);
    }

    @Test
    @DisplayName("Alvo Inconsciente com aliado consciente: o aliado Defende/Contra-ataca no lugar dele (sem Esquiva)")
    void guardianReacts() {
        pA.setTeam(1);
        pB.setTeam(2);
        pN.setTeam(2);
        cList.add(CombatCondition.builder().id(UUID.randomUUID()).participantId(pB.getId()).conditionKey("INCONSCIENTE")
                .note("SP").expiresAt(ConditionExpiry.COUNTER).turnsRemaining(3).build());
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pB), player.getId());
        assertThat(r.status()).isEqualTo(AttackStatus.AWAITING_REACTIONS);
        AttackResponse.TargetResponse t = service.list(enc.getId(), AttackStatus.AWAITING_REACTIONS, master.getId()).get(0)
                .targets().get(0);
        assertThat(t.guardians()).singleElement().satisfies(g -> {
            assertThat(g.id()).isEqualTo(pN.getId());
            assertThat(g.options()).extracting(AttackResponse.Option::reaction)
                    .containsExactly(ReactionType.DEFEND, ReactionType.COUNTER, ReactionType.NONE);
        });
        assertThatThrownBy(() -> service.respond(r.id(), t.id(), ReactionType.DODGE, pN.getId(), master.getId()))
                .isInstanceOf(InvalidCombatException.class);
        assertThatThrownBy(() -> service.respond(r.id(), t.id(), ReactionType.DEFEND, null, master.getId()))
                .isInstanceOf(InvalidCombatException.class);

        queue.add(msg(15, 10, 10));  // ataque; aliado reagiu, então não há Crítico Garantido
        queue.add(msg(20, 15, null)); // Defender do NPC: 20 - 15 = 5 -> 75%
        AttackResponse.TargetResponse done = service.respond(r.id(), t.id(), ReactionType.DEFEND, pN.getId(), master.getId())
                .targets().get(0);
        assertThat(done.defenderId()).isEqualTo(pN.getId());
        assertThat(done.outcome()).isEqualTo(AttackOutcome.DEFENDED);
        assertThat(done.mitigationPct()).isEqualTo(75);
        assertThat(sheetB.getCurrentHp()).isEqualTo(40 - 2); // 10 × 25% = 2 de dano no alvo
    }

    // ---------- Criação Marcial: efeitos conforme o livro ----------

    @Test
    @DisplayName("Pressão Fixa: resistência contra ND 10 + mod. de FOR do atacante, não contra o teste")
    void fixedPressure() {
        effect("Atordoar", false);
        modules.add("Pressão Fixa");
        sheetA.setStr(30);
        int nd = 10 + com.tatakai.manager.roll.service.rules.RollRules.modOrZero(30);
        queue.add(msg(25, 15, 5));
        queue.add(msg(nd, 9, null)); // empata com o ND fixo: resiste (contra o teste 25 teria falhado)
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        assertThat(cList).noneMatch(c -> c.getConditionKey().equals("ATORDOADO"));
        assertThat(timelineTexts()).anyMatch(t -> t.contains("resistiu a Atordoar (" + nd + " vs " + nd + ")"));
    }

    @Test
    @DisplayName("Derrubar: o alvo resiste com o melhor entre Força e Destreza")
    void takedownBestAttribute() {
        effect("Derrubar", false);
        npcSheet.setStr(10);
        npcSheet.setDex(40);
        org.mockito.Mockito.reset(profiles);
        lenient().when(profiles.technique(any(), any(), any(), any())).thenAnswer(i -> calc(RollSourceType.TECHNIQUE, "Jab", techSp));
        lenient().when(profiles.effects(any(), any(), any())).thenAnswer(x -> effectItems);
        lenient().when(profiles.items(any(), any(), any())).thenAnswer(x -> effectItems);
        lenient().when(profiles.attribute(any(), any())).thenAnswer(x -> calc(RollSourceType.ATTRIBUTE_TEST, "Teste", 0));
        queue.add(msg(15, 10, 5));
        queue.add(msg(20, 18, null));
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        org.mockito.Mockito.verify(profiles).attribute(any(), org.mockito.ArgumentMatchers.eq(Attribute.DEX));
    }

    @Test
    @DisplayName("Aprofundar Ferida só age se o alvo já sangra; Marcar dá +1 aos aliados; Enfraquecido −2 de dano")
    void deepenMarkWeaken() {
        effect("Aprofundar Ferida", false);
        queue.add(msg(15, 10, 5)); // alvo sem Ferida: nenhum teste
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        assertThat(npcSheet.getOpenWounds()).isZero();

        // Marcado por pB (mesmo time de pA): pA ganha +1; Enfraquecido: −2 no dano
        pA.setTeam(1); pB.setTeam(1); pN.setTeam(2);
        cList.add(CombatCondition.builder().id(UUID.randomUUID()).participantId(pN.getId()).conditionKey("MARCADO")
                .sourceParticipantId(pB.getId()).expiresAt(ConditionExpiry.END_OF_ROUND).build());
        cond(pA, "ENFRAQUECIDO");
        effectItems.clear();
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(msg(15, 10, 5));
        r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        Calc used = rollCalcs.get(rollCalcs.size() - 1);
        assertThat(used.hit()).anyMatch(p -> p.source().equals("Alvo Marcado") && p.value() == 1);
        assertThat(used.damage()).anyMatch(p -> p.source().equals("Enfraquecido") && p.value() == -2);
    }

    // ---------- §38: técnicas de Reação ----------

    private com.tatakai.manager.catalog.entity.AssemblyItem item(String module, String label, AssemblyItemKind kind) {
        com.tatakai.manager.catalog.entity.AssemblyItem it = new com.tatakai.manager.catalog.entity.AssemblyItem();
        it.setModule(module);
        it.setLabel(label);
        it.setKind(kind);
        it.setQty(1);
        return it;
    }

    @Test
    @DisplayName("§38: técnica de Reação substitui a Esquiva com Reforço, gasta o SP dela e deixa Abertura no sucesso")
    void reactionTechnique() {
        CharacterTechnique au = CharacterTechnique.builder().id(UUID.randomUUID()).sheet(npcSheet).kind(MoveKind.TECHNIQUE)
                .state(TechniqueState.ACTIVE).name("Aú").build();
        var rt = new RollProfileService.CoreTechnique(au, null, "Aú", 3, List.of(
                item("Reforço", "Reforço +2 em Esquiva", AssemblyItemKind.MODULE),
                item("Abertura", "Abertura", AssemblyItemKind.MODULE)), false);
        lenient().when(profiles.coreTechniques(eq(npcSheet), eq(TechniqueCore.REACTION))).thenReturn(List.of(rt));
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        AttackResponse.TargetResponse t = service.list(enc.getId(), AttackStatus.AWAITING_REACTIONS, master.getId()).get(0)
                .targets().get(0);
        assertThat(t.techniques()).singleElement().satisfies(o -> {
            assertThat(o.reaction()).isEqualTo(ReactionType.DODGE);
            assertThat(o.spCost()).isEqualTo(3);
            assertThat(o.available()).isTrue();
        });
        int sp = npcSheet.getCurrentSp();
        queue.add(msg(15, 10, 5));
        queue.add(msg(18, 15, null)); // esquiva 18 > 15
        AttackResponse.TargetResponse done = service.respond(r.id(), t.id(), ReactionType.NONE, null, au.getId(), null,
                master.getId()).targets().get(0);
        assertThat(done.reaction()).isEqualTo(ReactionType.DODGE);
        assertThat(done.outcome()).isEqualTo(AttackOutcome.DODGED);
        assertThat(done.reactionTechniqueName()).isEqualTo("Aú");
        assertThat(npcSheet.getCurrentSp()).isEqualTo(sp - 3);
        assertThat(rollCalcs.get(rollCalcs.size() - 1).hit()).anyMatch(p -> p.source().startsWith("Reforço (Aú)") && p.value() == 2);
        assertThat(cList).anyMatch(c -> c.getParticipantId().equals(pN.getId()) && c.getConditionKey().equals("ABERTURA")
                && pA.getId().equals(c.getSourceParticipantId()));
    }

    @Test
    @DisplayName("1.5: maestria Acerto da técnica de Reação soma no teste de reação, uma vez")
    void reactionTechniqueMasteryHit() {
        CharacterTechnique au = CharacterTechnique.builder().id(UUID.randomUUID()).sheet(npcSheet).kind(MoveKind.TECHNIQUE)
                .state(TechniqueState.ACTIVE).name("Aú").bonuses(List.of(com.tatakai.manager.martial.entity.MasteryBonus.HIT)).build();
        var rt = new RollProfileService.CoreTechnique(au, null, "Aú", 3, List.of(
                item("Reforço", "Reforço +2 em Esquiva", AssemblyItemKind.MODULE)), false);
        lenient().when(profiles.coreTechniques(eq(npcSheet), eq(TechniqueCore.REACTION))).thenReturn(List.of(rt));
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        AttackResponse.TargetResponse t = service.list(enc.getId(), AttackStatus.AWAITING_REACTIONS, master.getId()).get(0)
                .targets().get(0);
        queue.add(msg(15, 10, 5));
        queue.add(msg(18, 15, null));
        service.respond(r.id(), t.id(), ReactionType.NONE, null, au.getId(), null, master.getId());
        var hit = rollCalcs.get(rollCalcs.size() - 1).hit();
        assertThat(hit).filteredOn(p -> p.source().equals("Bonificação HIT (Aú)")).singleElement().satisfies(p -> assertThat(p.value()).isEqualTo(1));
        assertThat(hit).filteredOn(p -> p.source().startsWith("Reforço (Aú)")).hasSize(1);
    }

    @Test
    @DisplayName("1.5: técnica de núcleo Reação ou Preparação não pode ser declarada como ataque")
    void declareRefusesReactionAndPreparation() {
        for (TechniqueCore core : List.of(TechniqueCore.REACTION, TechniqueCore.PREPARATION)) {
            lenient().when(profiles.core(any(), any(), any())).thenReturn(core);
            org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                    service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()))
                    .isInstanceOf(InvalidCombatException.class).hasMessageContaining("não é um ataque");
        }
    }

    @Test
    @DisplayName("1.5: base com Agressão Obrigatória recusa Defender e Esquiva, e Reação Proibida veta o tipo")
    void baseVetoesReactions() {
        com.tatakai.manager.catalog.entity.AssemblyItem ag = new com.tatakai.manager.catalog.entity.AssemblyItem();
        ag.setModule("Agressão Obrigatória");
        pN.setActiveBaseId(UUID.randomUUID());
        lenient().when(profiles.baseProfile(eq(npcSheet), eq(pN.getActiveBaseId())))
                .thenReturn(com.tatakai.manager.combat.service.rules.BaseRules.profile("Muay", List.of(ag), false));
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        AttackResponse.TargetResponse t = service.list(enc.getId(), AttackStatus.AWAITING_REACTIONS, master.getId()).stream()
                .filter(x -> x.id().equals(r.id())).findFirst().get().targets().get(0);
        assertThat(t.options()).filteredOn(o -> o.reaction() == ReactionType.DEFEND || o.reaction() == ReactionType.DODGE)
                .allMatch(o -> !o.available());
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                service.respond(r.id(), t.id(), ReactionType.DEFEND, master.getId()))
                .isInstanceOf(InvalidCombatException.class).hasMessageContaining("não permitida");
    }

    @Test
    @DisplayName("§38: Redução Escalonada sobe a mitigação do Defender; Bloqueio Punitivo fere o atacante")
    void defendTechnique() {
        CharacterTechnique gb = CharacterTechnique.builder().id(UUID.randomUUID()).sheet(npcSheet).kind(MoveKind.TECHNIQUE)
                .state(TechniqueState.ACTIVE).name("Gedan Barai").build();
        var rt = new RollProfileService.CoreTechnique(gb, null, "Gedan Barai", 2, List.of(
                item("Redução Escalonada", "Redução Escalonada", AssemblyItemKind.MODULE),
                item("Bloqueio Punitivo", "Bloqueio Punitivo", AssemblyItemKind.MODULE)), false);
        lenient().when(profiles.coreTechniques(eq(npcSheet), eq(TechniqueCore.REACTION))).thenReturn(List.of(rt));
        lenient().when(rolls.rollInternal(any(), anyString(), anyString(), any(), any()))
                .thenAnswer(x -> Roll.builder().total(3).build());
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        queue.add(msg(15, 10, 8));
        queue.add(msg(16, 14, null)); // defende por 1: 50% -> Redução Escalonada 75%
        int hpA = sheetA.getCurrentHp();
        AttackResponse.TargetResponse done = service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, null,
                gb.getId(), null, master.getId()).targets().get(0);
        assertThat(done.outcome()).isEqualTo(AttackOutcome.DEFENDED);
        assertThat(done.mitigationPct()).isEqualTo(75);
        assertThat(sheetA.getCurrentHp()).isLessThan(hpA); // 1d4 (3) + FOR do defensor
    }

    // ---------- §40: golpes básicos restantes ----------

    private CreateAttackRequest basicOn(BasicAttack b, AttackActionKind kind, String region, EncounterParticipant t) {
        lenient().when(profiles.basic(any(), any(), any())).thenAnswer(i -> new Calc(RollSourceType.BASIC_ATTACK, null,
                b.label, null, b, 1, 20, 0, new ArrayList<>(),
                b.dealsDamage() ? new RollRules.Dice(b.count, b.sides) : null, new ArrayList<>()));
        lenient().when(profiles.attribute(any(), any())).thenAnswer(x -> calc(RollSourceType.ATTRIBUTE_TEST, "Teste", 0));
        return new CreateAttackRequest(pA.getId(), RollSourceType.BASIC_ATTACK, null, null, b, kind,
                List.of(t.getId()), region, null);
    }

    private void hold(EncounterParticipant victim, String key, EncounterParticipant holder, String note) {
        cList.add(CombatCondition.builder().id(UUID.randomUUID()).participantId(victim.getId()).conditionKey(key)
                .sourceParticipantId(holder.getId()).note(note).expiresAt(ConditionExpiry.MANUAL).build());
    }

    private boolean holds(EncounterParticipant victim, String key) {
        return cList.stream().anyMatch(c -> c.getParticipantId().equals(victim.getId()) && key.equals(c.getConditionKey()));
    }

    @Test
    @DisplayName("§40: Mordida e Empurrão cabem em Ação Menor; Pisão só contra Derrubado")
    void quickBasicsAndStomp() {
        assertThat(service.declare(enc.getId(), basicOn(BasicAttack.MORDIDA, AttackActionKind.MINOR_OFFENSIVE, null, pN),
                player.getId()).reservedPa()).isEqualTo(2);
        pA.setPaCurrent(5);
        assertThat(service.declare(enc.getId(), basicOn(BasicAttack.EMPURRAO, AttackActionKind.MINOR_OFFENSIVE, null, pN),
                player.getId()).reservedPa()).isEqualTo(2);
        pA.setPaCurrent(5);
        assertThatThrownBy(() -> service.declare(enc.getId(), basicOn(BasicAttack.ENCONTRAO, AttackActionKind.MINOR_OFFENSIVE,
                null, pN), player.getId())).isInstanceOf(InvalidCombatException.class);
        assertThatThrownBy(() -> service.declare(enc.getId(), basicOn(BasicAttack.PISAO, AttackActionKind.MAJOR, null, pN),
                player.getId())).isInstanceOf(InvalidCombatException.class).hasMessageContaining("Derrubado");
        cond(pN, "DERRUBADO");
        assertThat(service.declare(enc.getId(), basicOn(BasicAttack.PISAO, AttackActionKind.MAJOR, null, pN),
                player.getId()).reservedPa()).isEqualTo(3);
    }

    @Test
    @DisplayName("§40: Empurrão sem dano; alvo falha na FOR → empurrado e o Clinch se desfaz")
    void shove() {
        hold(pN, "CLINCH", pA, "INICIOU");
        hold(pA, "CLINCH", pN, null);
        int hp = npcSheet.getCurrentHp();
        AttackResponse r = fight(basicOn(BasicAttack.EMPURRAO, AttackActionKind.MAJOR, null, pN), ReactionType.NONE,
                msg(15, 10, null), msg(5, 5, null));
        assertThat(r.targets().get(0).outcome()).isEqualTo(AttackOutcome.HIT);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(hp);
        assertThat(holds(pN, "CLINCH") || holds(pA, "CLINCH")).isFalse();
    }

    @Test
    @DisplayName("§40: Encontrão derruba quem falha; falha crítica derruba o atacante")
    void bullRush() {
        fight(basicOn(BasicAttack.ENCONTRAO, AttackActionKind.MAJOR, null, pN), ReactionType.NONE,
                msg(15, 10, null), msg(5, 5, null));
        assertThat(holds(pN, "DERRUBADO")).isTrue();
        fight(basicOn(BasicAttack.ENCONTRAO, AttackActionKind.MAJOR, null, pB), ReactionType.NONE, msg(1, 1, null), null);
        assertThat(holds(pA, "DERRUBADO")).isTrue();
    }

    @Test
    @DisplayName("§40: Mordida — quem agarra o mordedor falha na Mental (ND 12) e solta")
    void bite() {
        hold(pA, "AGARRADO", pN, "ARM");
        fight(basicOn(BasicAttack.MORDIDA, AttackActionKind.MAJOR, null, pN), ReactionType.NONE,
                msg(15, 10, 1), msg(5, 5, null));
        assertThat(holds(pA, "AGARRADO")).isFalse();
    }

    @Test
    @DisplayName("§40: Cabeçada na face tira 2 PA (1× por rodada); falha crítica −1 PQ; Chute com falha crítica prende a perna")
    void headbuttAndKick() {
        npcSheet.setCurrentKp(5);
        fight(basicOn(BasicAttack.CABECADA, AttackActionKind.MAJOR, "Face", pN), ReactionType.NONE, msg(15, 10, 2), null);
        assertThat(pN.getPaLossNext()).isEqualTo(2);
        fight(basicOn(BasicAttack.CABECADA, AttackActionKind.MAJOR, "Face", pN), ReactionType.NONE, msg(15, 10, 2), null);
        assertThat(pN.getPaLossNext()).isEqualTo(2);
        sheetA.setCurrentKp(5);
        fight(basicOn(BasicAttack.CABECADA, AttackActionKind.MAJOR, null, pN), ReactionType.NONE, msg(1, 1, null), null);
        assertThat(sheetA.getCurrentKp()).isEqualTo(4);
        fight(basicOn(BasicAttack.CHUTE, AttackActionKind.MAJOR, null, pN), ReactionType.NONE, msg(1, 1, null), null);
        assertThat(cList.stream().anyMatch(c -> c.getParticipantId().equals(pA.getId()) && "AGARRADO".equals(c.getConditionKey())
                && pN.getId().equals(c.getSourceParticipantId()) && "LEG".equals(c.getNote()))).isTrue();
    }

    // ---------- §41: Criação Marcial — módulos automáticos ----------

    private AssemblyItem mod(String module, int cost, AssemblyItemKind kind) {
        AssemblyItem i = item(module, module, kind);
        i.setCost(cost);
        return i;
    }

    @Test
    @DisplayName("§41: 1 alvo sem Varredura; Tardia; Uso Restrito; Exige Base")
    void declareLimits() {
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pB, pN), player.getId()))
                .isInstanceOf(InvalidCombatException.class).hasMessageContaining("um alvo");
        techItems.add(mod("Tardia", -1, AssemblyItemKind.LIMITATION));
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()))
                .hasMessageContaining("Tardia");
        enc.setRound(3);
        techItems.add(mod("Uso Restrito", -3, AssemblyItemKind.LIMITATION));
        service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        pA.setPaCurrent(5);
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()))
                .hasMessageContaining("Uso Restrito");
        techItems.clear();
        techItems.add(mod("Exige Base", -1, AssemblyItemKind.LIMITATION));
        assertThatThrownBy(() -> service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId()))
                .hasMessageContaining("Exige Base");
    }

    @Test
    @DisplayName("§41: Montinho soma 1d4 + Peso e derruba quem cai; Golpe no Fôlego (só SP) vai para o SP")
    void pileOnAndBreath() {
        lenient().when(rolls.rollInternal(any(), anyString(), anyString(), any(), any()))
                .thenAnswer(x -> Roll.builder().total(3).build());
        sheetA.setWeightKg(60); // Mod. de Peso 0
        npcSheet.setCurrentSp(20);
        techItems.add(mod("Montinho", 1, AssemblyItemKind.MODULE));
        techItems.add(mod("Fôlego (só no SP)", 0, AssemblyItemKind.MODULE));
        AttackResponse.TargetResponse t = duel(ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(t.damage()).isEqualTo(8);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(30);
        assertThat(npcSheet.getCurrentSp()).isEqualTo(12);
        assertThat(holds(pA, "DERRUBADO")).isTrue();
    }

    @Test
    @DisplayName("§41: Dano Persistente deixa metade do dano para o próximo turno")
    void persistentDamage() {
        techItems.add(mod("Dano Persistente", 4, AssemblyItemKind.MODULE));
        duel(ReactionType.NONE, msg(15, 10, 6), null);
        CombatCondition c = cList.stream().filter(x -> x.getParticipantId().equals(pN.getId())
                && "DANO_PERSISTENTE".equals(x.getConditionKey())).findFirst().orElseThrow();
        assertThat(c.getIntensity()).isEqualTo(3);
        assertThat(c.getTurnsRemaining()).isEqualTo(2);
    }

    @Test
    @DisplayName("§41: Sequência faz um 2º acerto contra a mesma reação, com metade do dano")
    void sequence() {
        techItems.add(mod("Sequência", 3, AssemblyItemKind.MODULE));
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(msg(15, 10, 6));
        queue.add(msg(9, 9, null));   // Esquiva do alvo: 9
        queue.add(msg(12, 12, 4));    // 2º acerto: 12 > 9 → metade de 4
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        AttackResponse.TargetResponse t = service.respond(r.id(), r.targets().get(0).id(), ReactionType.DODGE, master.getId())
                .targets().get(0);
        assertThat(t.outcome()).isEqualTo(AttackOutcome.HIT);
        assertThat(t.damage()).isEqualTo(8);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(22);
    }

    @Test
    @DisplayName("§41: Risco derruba quem erra; Exposta deixa Vulnerável")
    void riskAndExposed() {
        techItems.add(mod("Risco", -1, AssemblyItemKind.LIMITATION));
        duel(ReactionType.DODGE, msg(10, 10, 5), msg(15, 15, null));
        assertThat(holds(pA, "DERRUBADO")).isTrue();
        techItems.clear();
        techItems.add(mod("Exposta", -3, AssemblyItemKind.LIMITATION));
        duel(ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(holds(pA, "VULNERAVEL")).isTrue();
    }

    @Test
    @DisplayName("§41: Contragolpe — o Golpe vira o Contra-ataque, com o gasto e o dano dele")
    void counterStrike() {
        CharacterTechnique npcTech = CharacterTechnique.builder().id(UUID.randomUUID()).sheet(npcSheet)
                .kind(MoveKind.TECHNIQUE).state(TechniqueState.ACTIVE).name("Contra-Jab").build();
        lenient().when(profiles.coreTechniques(any(), org.mockito.ArgumentMatchers.eq(TechniqueCore.STRIKE)))
                .thenAnswer(x -> x.getArgument(0) == npcSheet ? List.of(new com.tatakai.manager.roll.service.RollProfileService
                        .CoreTechnique(npcTech, null, "Contra-Jab", 2, List.of(mod("Contragolpe", 3, AssemblyItemKind.MODULE)), false))
                        : List.of());
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(msg(10, 10, 5));    // ataque
        queue.add(msg(16, 16, null)); // reação: 16 ≥ 1,5 × 10 → sem dano
        queue.add(msg(5, 5, 4));      // dano do revide (perfil da técnica)
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        AttackResponse.TargetResponse t = service.respond(r.id(), r.targets().get(0).id(), ReactionType.COUNTER, null,
                npcTech.getId(), null, master.getId()).targets().get(0);
        assertThat(t.outcome()).isEqualTo(AttackOutcome.COUNTERED);
        assertThat(t.counterDamage()).isEqualTo(4);
        assertThat(npcSheet.getCurrentSp()).isEqualTo(3); // gasto da técnica (2), não 1 SP
    }

    @Test
    @DisplayName("§41: Encadear aborta o golpe e declara outra técnica sem PA, com +25% de SP")
    void chainAttack() {
        techItems.add(mod("Encadear", 2, AssemblyItemKind.MODULE));
        modules.add("Encadear");
        CharacterTechnique tech2 = CharacterTechnique.builder().id(UUID.randomUUID()).sheet(sheetA)
                .kind(MoveKind.TECHNIQUE).state(TechniqueState.ACTIVE).name("Cruzado").build();
        lenient().when(techniques.findById(tech2.getId())).thenReturn(Optional.of(tech2));
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        assertThat(sheetA.getCurrentSp()).isEqualTo(8);
        AttackResponse c = service.chain(r.id(), tech2.getId(), null, player.getId());
        assertThat(c.id()).isNotEqualTo(r.id());
        assertThat(c.reservedPa()).isZero();
        assertThat(c.reservedSp()).isEqualTo(3);
        assertThat(sheetA.getCurrentSp()).isEqualTo(5);
        assertThat(attackList.stream().filter(x -> x.getId().equals(r.id())).findFirst().orElseThrow().getStatus())
                .isEqualTo(AttackStatus.CANCELLED);
        assertThat(pA.getPaCurrent()).isEqualTo(2);
    }

    @Test
    @DisplayName("§41: Arremesso no chão duro (+2d4 e 1 PQ) e Esmagar só com superfície")
    void throwAndCrush() {
        lenient().when(rolls.rollInternal(any(), anyString(), anyString(), any(), any()))
                .thenAnswer(x -> Roll.builder().total(3).build());
        lenient().when(profiles.attribute(any(), any())).thenAnswer(x -> calc(RollSourceType.ATTRIBUTE_TEST, "Teste", 0));
        enc.setFloor(Floor.HARD);
        npcSheet.setCurrentKp(5);
        npcSheet.setWeightKg(60);
        techItems.add(mod("Derrubar", 2, AssemblyItemKind.EFFECT));
        techItems.add(mod("Arremesso", 2, AssemblyItemKind.MODULE));
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(msg(15, 10, 5));
        queue.add(msg(2, 2, null)); // resistência falha
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        assertThat(npcSheet.getCurrentKp()).isEqualTo(4);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(30 - 5 - 2 - 3); // golpe, Derrubada (2 + Peso 0), Arremesso

        techItems.clear();
        techItems.add(mod("Esmagar", 2, AssemblyItemKind.EFFECT));
        cList.clear();
        pA.setPaCurrent(5);
        queue.add(msg(15, 10, 1));
        r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        assertThat(npcSheet.getCurrentKp()).isEqualTo(4); // sem superfície: nada
        pA.setPaCurrent(5);
        queue.add(msg(15, 10, 1));
        queue.add(msg(2, 2, null));
        r = service.declare(enc.getId(), new CreateAttackRequest(pA.getId(), RollSourceType.TECHNIQUE, tech.getId(), null,
                null, AttackActionKind.MAJOR, List.of(pN.getId()), null, null, null, null, null, null, true), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        assertThat(npcSheet.getCurrentKp()).isEqualTo(3);
    }

    // ---------- §42: armas ----------

    private final com.tatakai.manager.catalog.service.WeaponCatalog weaponCatalog = new com.tatakai.manager.catalog.service.WeaponCatalog();

    /** Põe a arma em mãos de A e faz o perfil dela ser o do ataque. */
    private InventoryItem wield(String key, int loaded) {
        com.tatakai.manager.catalog.service.WeaponCatalog.Def w = weaponCatalog.find(key).orElseThrow();
        InventoryItem i = InventoryItem.builder().id(UUID.randomUUID()).sheet(sheetA).name(w.name()).quantity(1)
                .weaponKey(key).location(ItemLocation.HAND).loaded(loaded).build();
        sheetA.getInventory().add(i);
        lenient().when(profiles.weaponOf(any(), any(), any(), any())).thenAnswer(x -> new Calc(RollSourceType.BASIC_ATTACK,
                i.getId(), w.name(), null, BasicAttack.ARMA, 1, 20, 0, new ArrayList<>(),
                com.tatakai.manager.roll.service.rules.RollRules.Dice.parse(w.dice()), new ArrayList<>(), w));
        return i;
    }

    private CreateAttackRequest shoot(InventoryItem i, String region, Double distance) {
        return new CreateAttackRequest(pA.getId(), RollSourceType.BASIC_ATTACK, i.getId(), null, BasicAttack.ARMA,
                AttackActionKind.MAJOR, List.of(pN.getId()), region, null, null, null, null, null, null, distance);
    }

    @Test
    @DisplayName("§42: lâmina abre Ferida e não tira PQ no queixo; Defender com arma evita a Ferida")
    void bladeWounds() {
        InventoryItem faca = wield("FACA", 0);
        npcSheet.setCurrentKp(5);
        fight(shoot(faca, "queixo", null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(npcSheet.getOpenWounds()).isEqualTo(1);
        assertThat(npcSheet.getCurrentKp()).isEqualTo(5);
        // o NPC defende com um bastão: reduziu algum dano → sem Ferida
        npcSheet.getInventory().add(InventoryItem.builder().id(UUID.randomUUID()).sheet(npcSheet).name("Bastão")
                .quantity(1).weaponKey("BASTAO").location(ItemLocation.HAND).build());
        fight(shoot(faca, null, null), ReactionType.DEFEND, msg(15, 10, 6), msg(5, 5, null));
        assertThat(npcSheet.getOpenWounds()).isEqualTo(1);
        // Defensiva: +2 no Defender
        assertThat(rollCalcs.get(rollCalcs.size() - 1).hit()).anyMatch(x -> x.source().startsWith("Arma Defensiva"));
    }

    @Test
    @DisplayName("§42: arma de fogo gasta munição, reação com desvantagem, trava no 1 natural; sem munição → 400")
    void firearm() {
        InventoryItem glock = wield("GLOCK", 2);
        fight(shoot(glock, null, 10.0), ReactionType.DODGE, msg(15, 10, 9), msg(5, 5, null));
        assertThat(glock.getLoaded()).isEqualTo(1);
        assertThat(lastAdv.get(lastAdv.size() - 1)).isEqualTo(-1); // Esquiva com desvantagem
        assertThat(npcSheet.getOpenWounds()).isEqualTo(1);
        AttackResponse jam = fight(shoot(glock, null, 10.0), ReactionType.NONE, msg(3, 1, 9), null);
        assertThat(jam.targets().get(0).outcome()).isEqualTo(AttackOutcome.MISS);
        assertThat(glock.isJammed()).isTrue();
        pA.setPaCurrent(5);
        assertThatThrownBy(() -> service.declare(enc.getId(), shoot(glock, null, 10.0), player.getId()))
                .hasMessageContaining("travada");
        glock.setJammed(false);
        assertThatThrownBy(() -> service.declare(enc.getId(), shoot(glock, null, 10.0), player.getId()))
                .hasMessageContaining("sem munição");
        glock.setLoaded(15);
        assertThatThrownBy(() -> service.declare(enc.getId(), shoot(glock, null, 150.0), player.getId()))
                .hasMessageContaining("Fora de alcance");
    }

    @Test
    @DisplayName("§42: Rajada acerta mais projéteis conforme a margem; Pesada deixa a Esquiva com desvantagem")
    void burstAndHeavy() {
        lenient().when(rolls.rollInternal(any(), anyString(), anyString(), any(), any()))
                .thenAnswer(x -> Roll.builder().total(3).build());
        npcSheet.setCurrentHp(100);
        npcSheet.setHpMax(100);
        InventoryItem mp5 = wield("MP5", 30);
        AttackResponse r = fight(shoot(mp5, null, 10.0), ReactionType.DODGE, msg(20, 15, 10), msg(13, 13, null));
        assertThat(r.targets().get(0).damage()).isEqualTo(10 + 2 * 6); // 3 projéteis: +2 × (2d12+1d10 = 3+3)
        assertThat(mp5.getLoaded()).isEqualTo(27);
        sheetA.getInventory().clear();
        InventoryItem grande = wield("ESPADA_GRANDE", 0);
        fight(shoot(grande, null, null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(holds(pA, "PESO_DO_ARCO")).isTrue();
    }

    // ---------- §43: proteções e equipamento ----------

    private void wear(CharacterSheet s, String key) {
        s.getInventory().add(InventoryItem.builder().id(UUID.randomUUID()).sheet(s).name(key).quantity(1)
                .equipmentKey(key).location(ItemLocation.WORN).build());
    }

    @Test
    @DisplayName("§43: colete anti-faca reduz a lâmina (zerou: sem Ferida); capacete tira 1 PQ na têmpora; luvas")
    void protections() {
        wear(npcSheet, "COLETE_ANTIFACA");
        InventoryItem faca = wield("FACA", 0);
        AttackResponse r = fight(shoot(faca, null, null), ReactionType.NONE, msg(15, 10, 6), null);
        assertThat(r.targets().get(0).damage()).isEqualTo(2);
        assertThat(npcSheet.getOpenWounds()).isEqualTo(1);
        r = fight(shoot(faca, null, null), ReactionType.NONE, msg(15, 10, 3), null);
        assertThat(r.targets().get(0).damage()).isZero();
        assertThat(npcSheet.getOpenWounds()).isEqualTo(1);
        // nas pernas o colete não cobre
        r = fight(shoot(faca, "joelho", null), ReactionType.NONE, msg(15, 10, 3), msg(15, 10, null));
        assertThat(r.targets().get(0).damage()).isEqualTo(3);

        sheetA.getInventory().clear();
        wear(sheetA, "LUVAS_MMA");
        wear(npcSheet, "LUVAS_BOXE");
        rollCalcs.clear();
        fight(basic(AttackActionKind.MAJOR, pN), ReactionType.DEFEND, msg(15, 10, 6), msg(5, 5, null));
        assertThat(rollCalcs.get(0).damage()).anyMatch(x -> x.source().equals("Luvas de MMA") && x.value() == -3);
        assertThat(rollCalcs.get(1).hit()).anyMatch(x -> x.source().equals("Luvas de Boxe") && x.value() == 2);
    }

    @Test
    @DisplayName("§41/§42: Contragolpe aplica Efeitos no atacante; Transpassar divide o dano no 2º alvo; Supressão aplica SUPRIMIDO")
    void counterStrikeEffectsPierceAndSuppression() {
        lenient().when(profiles.attribute(any(), any())).thenAnswer(x -> calc(RollSourceType.ATTRIBUTE_TEST, "Teste", 0));
        CharacterTechnique npcTech = CharacterTechnique.builder().id(UUID.randomUUID()).sheet(npcSheet)
                .kind(MoveKind.TECHNIQUE).state(TechniqueState.ACTIVE).name("Rasteira Contra").build();
        lenient().when(profiles.coreTechniques(any(), org.mockito.ArgumentMatchers.eq(TechniqueCore.STRIKE)))
                .thenAnswer(x -> x.getArgument(0) == npcSheet ? List.of(new com.tatakai.manager.roll.service.RollProfileService
                        .CoreTechnique(npcTech, null, "Rasteira Contra", 2, List.of(
                                mod("Contragolpe", 3, AssemblyItemKind.MODULE),
                                mod("Derrubar", 2, AssemblyItemKind.EFFECT)), false))
                        : List.of());
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(msg(10, 10, 5));    // ataque de A
        queue.add(msg(16, 16, null)); // reação Contragolpe do NPC
        queue.add(msg(14, 10, 4));    // dano do revide
        queue.add(msg(5, 5, null));   // A falha em resistir a Derrubar (5 vs 14)
        AttackResponse r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.COUNTER, null, npcTech.getId(), null, master.getId());
        assertThat(holds(pA, "DERRUBADO")).isTrue();

        // Transpassar: 2 alvos, 2º recebe metade do dano
        cList.clear();
        techItems.clear();
        techItems.add(mod("Transpassar", 2, AssemblyItemKind.MODULE));
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(msg(15, 10, 8));
        r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pB, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        AttackResponse done = service.respond(r.id(), r.targets().get(1).id(), ReactionType.NONE, master.getId());
        assertThat(done.targets().get(0).damage()).isEqualTo(8);
        assertThat(done.targets().get(1).damage()).isEqualTo(4);

        // Supressão: deixa SUPRIMIDO quem falha no teste de Mental, dando desvantagem no próximo ataque
        techItems.clear();
        techItems.add(mod("Supressão", 3, AssemblyItemKind.MODULE));
        pA.setPaCurrent(5);
        sheetA.setCurrentSp(10);
        queue.add(msg(15, 10, 4));
        queue.add(msg(5, 5, null)); // NPC falha em Mental vs 15
        r = service.declare(enc.getId(), technique(AttackActionKind.MAJOR, pN), player.getId());
        service.respond(r.id(), r.targets().get(0).id(), ReactionType.NONE, master.getId());
        assertThat(holds(pN, "SUPRIMIDO")).isTrue();
    }

    @Test
    @DisplayName("§42: Dominância com arma de 1 mão dá −1 no lado de trás (sem bônus de guarda); Mira Estável dá +2 sem mover")
    void weaponDominanceAndSteadyAim() {
        InventoryItem glock = wield("GLOCK", 15);
        UUID baseId = UUID.randomUUID();
        pA.setActiveBaseId(baseId);
        AssemblyItem steady = item("Mira Estável", "Mira Estável", AssemblyItemKind.MODULE);
        lenient().when(profiles.baseProfile(sheetA, baseId))
                .thenReturn(com.tatakai.manager.combat.service.rules.BaseRules.profile("Postura de Tiro", List.of(steady), false));
        rollCalcs.clear();
        CreateAttackRequest req = new CreateAttackRequest(pA.getId(), RollSourceType.BASIC_ATTACK, glock.getId(), null,
                BasicAttack.ARMA, AttackActionKind.MAJOR, List.of(pN.getId()), null, null, StrikeSide.BACK, null, null, null, null, 10.0);
        fight(req, ReactionType.NONE, msg(15, 10, 6), null);
        Calc used = rollCalcs.get(0);
        assertThat(used.hit()).anyMatch(x -> x.source().startsWith("Mira Estável") && x.value() == 2);
        assertThat(used.hit()).anyMatch(x -> x.source().equals("Dominância: lado não dominante −1") && x.value() == -1);
        assertThat(used.hit()).noneMatch(x -> x.source().startsWith("Guarda:"));
    }

    @Test
    @DisplayName("§47 Artes Clássicas: Karatê (Foco +2/+2 consumido), Boxe (Embalo 5 Crítico Garantido e reseta), Capoeira (Ritmo 5 SP/2 e dado +1)")
    void classicalArtsKarateBoxeCapoeira() {
        lenient().when(rolls.rollInternal(any(), anyString(), anyString(), any(), any()))
                .thenAnswer(x -> Roll.builder().total(4).build());
        // 1) Karatê: FOCO = 1 dá +2 acerto, +2 dano e consome FOCO
        CharacterArt karate = art(sheetA, "Karatê", "Trocação", Graduation.BEGINNER, List.of("Socos"), List.of());
        counterRows.add(CombatCounter.builder().id(UUID.randomUUID()).participantId(pA.getId())
                .counterKey("FOCO").value(1).build());
        rollCalcs.clear();
        fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(part(rollCalcs.get(0), "Foco (Zanshin) +2").value()).isEqualTo(2);
        assertThat(rollCalcs.get(0).damage()).anyMatch(x -> x.source().equals("Foco (Zanshin) +2") && x.value() == 2);
        assertThat(counterRows).noneMatch(c -> "FOCO".equals(c.getCounterKey()) && c.getValue() > 0);
        assertThat(karate).isNotNull();

        // 2) Boxe: EMBALO = 5 dá +5 acerto/dano, Crítico Garantido (+4 dado extra) e reseta EMBALO para 0
        artsOf.get(sheetA.getId()).clear();
        art(sheetA, "Boxe", "Trocação", Graduation.BEGINNER, List.of("Socos"), List.of());
        counterRows.clear();
        counterRows.add(CombatCounter.builder().id(UUID.randomUUID()).participantId(pA.getId())
                .counterKey("EMBALO").value(5).build());
        rollCalcs.clear();
        AttackResponse r = fight(soco(null), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(part(rollCalcs.get(0), "Embalo +5").value()).isEqualTo(5);
        assertThat(r.targets().get(0).damage()).isEqualTo(5 + 4);
        assertThat(counterRows).allMatch(c -> c.getValue() == 0);

        // 3) Capoeira: RITMO = 5 na técnica de Capoeira custa metade do SP (4 -> 2), sobe o dado (1d6 -> 1d8) e dá +2 acerto / +3 dano / +1 vantagem
        artsOf.get(sheetA.getId()).clear();
        CharacterArt cap = art(sheetA, "Capoeira", "Raspagem", Graduation.BEGINNER, List.of("Chutes"), List.of("Desvio"));
        tech.setCharacterArt(cap);
        techSp = 4;
        counterRows.add(CombatCounter.builder().id(UUID.randomUUID()).participantId(pA.getId())
                .counterKey("RITMO").value(5).build());
        rollCalcs.clear();
        r = fight(technique(AttackActionKind.MAJOR, pN), ReactionType.NONE, msg(15, 10, 6), null);
        assertThat(r.reservedSp()).isEqualTo(2);
        assertThat(rollCalcs.get(0).dice().text()).isEqualTo("1d8");
        assertThat(part(rollCalcs.get(0), "Ritmo +2").value()).isEqualTo(2);
        assertThat(rollCalcs.get(0).damage()).anyMatch(x -> x.source().equals("Ritmo (3 PR) +3") && x.value() == 3);
    }

    @Test
    @DisplayName("§47 Artes Clássicas: Muay Thai (+3 RD contundente), Judô (Kuzushi no erro inimigo), BJJ (−3 em pé) e Sumo/Wrestling contadores por alvo")
    void classicalArtsMuayThaiJudoBjjSumoWrestling() {
        // 1) Jiu-Jitsu Brasileiro em pé sofre −3 em Soco; Muay Thai defensor reduz 3 de dano contundente
        art(sheetA, "Jiu-Jitsu Brasileiro", "Submissão", Graduation.BEGINNER, List.of(), List.of());
        art(npcSheet, "Muay Thai", "Trocação", Graduation.BEGINNER, List.of(), List.of());
        rollCalcs.clear();
        AttackResponse r = fight(soco(null), ReactionType.NONE, msg(15, 10, 7), null);
        assertThat(part(rollCalcs.get(0), "Arte Suave: trocação em pé −3").value()).isEqualTo(-3);
        assertThat(r.targets().get(0).damage()).isEqualTo(4); // 7 - 3 (Preparando a Arma)

        // 2) Judô: atacante que erra golpe corpo-a-corpo contra defensor de Judô fica DESEQUILIBRADO
        artsOf.get(npcSheet.getId()).clear();
        art(npcSheet, "Judô", "Derrubada", Graduation.BEGINNER, List.of(), List.of("Desvio"));
        fight(soco(null), ReactionType.DODGE, msg(10, 8, 5), msg(16, 14, null));
        assertThat(holds(pA, "DESEQUILIBRADO")).isTrue();

        // 3) Sumo e Wrestling: acertar incrementa TERRENO_PERDIDO e LUTA_EM_CADEIA por alvo
        artsOf.get(sheetA.getId()).clear();
        art(sheetA, "Sumo", "Empurrão", Graduation.BEGINNER, List.of("Socos"), List.of());
        CharacterArt wr = art(sheetA, "Wrestling", "Derrubada", Graduation.BEGINNER, List.of(), List.of());
        tech.setCharacterArt(wr);
        counterRows.clear();
        fight(technique(AttackActionKind.MAJOR, pN), ReactionType.NONE, msg(15, 10, 5), null);
        assertThat(counterRows).anyMatch(c -> "TERRENO_PERDIDO".equals(c.getCounterKey())
                && pN.getId().equals(c.getTargetParticipantId()) && c.getValue() == 1);
        assertThat(counterRows).anyMatch(c -> "LUTA_EM_CADEIA".equals(c.getCounterKey())
                && pN.getId().equals(c.getTargetParticipantId()) && c.getValue() == 1);
    }

    @Test
    @DisplayName("§43: Luvas de boxe bloqueiam mirar nos Olhos e Coquilha converte dano em Genitais para SP")
    void boxingGlovesBlockEyeAimAndGroinGuardConvertsToSp() {
        // 1) Soco mirando em Olhos vestindo Luvas de Boxe lança InvalidCombatException
        wear(sheetA, "LUVAS_BOXE");
        CreateAttackRequest socoOlhos = new CreateAttackRequest(pA.getId(), RollSourceType.BASIC_ATTACK, null, null,
                BasicAttack.SOCO, AttackActionKind.MAJOR, List.of(pN.getId()), "Olhos", -4);
        assertThatThrownBy(() -> service.declare(enc.getId(), socoOlhos, player.getId()))
                .isInstanceOf(InvalidCombatException.class)
                .hasMessageContaining("Luvas de Boxe: socos não podem mirar nos Olhos");

        // 2) Golpe acertando Genitais num alvo de Coquilha desconta apenas SP e preserva HP
        sheetA.getInventory().clear();
        wear(npcSheet, "COQUILHA");
        npcSheet.setCurrentHp(30);
        npcSheet.setCurrentSp(10);
        npcSheet.setSpMax(10);

        CreateAttackRequest socoGenitais = new CreateAttackRequest(pA.getId(), RollSourceType.BASIC_ATTACK, null, null,
                BasicAttack.SOCO, AttackActionKind.MAJOR, List.of(pN.getId()), "Genitais", null);
        AttackResponse r = fight(socoGenitais, ReactionType.NONE, msg(15, 10, 8), null);

        assertThat(r.targets().get(0).outcome()).isEqualTo(AttackOutcome.HIT);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(30);
        // perda fixa de 5 SP, não o dano do golpe (8)
        assertThat(npcSheet.getCurrentSp()).isEqualTo(5);
    }

    private AttackResponse groinStrike(int willTotal, RollMessage atk) {
        npcSheet.setCurrentHp(30);
        npcSheet.setCurrentSp(20);
        npcSheet.setSpMax(20);
        CreateAttackRequest soco = new CreateAttackRequest(pA.getId(), RollSourceType.BASIC_ATTACK, null, null,
                BasicAttack.SOCO, AttackActionKind.MAJOR, List.of(pN.getId()), "Genitais", null);
        return fight(soco, ReactionType.NONE, atk, msg(willTotal, 10, null));
    }

    @Test
    @DisplayName("Coquilha: golpe nos Genitais tira só 5 SP fixos, sem dano de HP nem Vulnerável")
    void groinGuardLosesFlatFiveSpRegardlessOfDamage() {
        wear(npcSheet, "COQUILHA");
        groinStrike(5, msg(15, 10, 9));
        assertThat(npcSheet.getCurrentSp()).isEqualTo(15);
        assertThat(npcSheet.getCurrentHp()).isEqualTo(30);
        assertThat(cList).noneMatch(c -> "VULNERAVEL".equals(c.getConditionKey()));
    }

    @Test
    @DisplayName("Coquilha: nem no crítico há Teste de Vontade ou Vulnerável")
    void groinGuardSkipsWillEvenOnCritical() {
        wear(npcSheet, "COQUILHA");
        groinStrike(5, msg(25, 20, 9));
        assertThat(npcSheet.getCurrentSp()).isEqualTo(15);
        assertThat(cList).noneMatch(c -> "VULNERAVEL".equals(c.getConditionKey()));
    }

    @Test
    @DisplayName("Genitais: perde 5 SP e, se falhar no Teste de Vontade ND 14, fica Vulnerável")
    void groinStrikeCostsSpAndVulnerableOnFailedWill() {
        groinStrike(13, msg(15, 10, 5));
        assertThat(npcSheet.getCurrentSp()).isEqualTo(15);
        assertThat(cList).anyMatch(c -> c.getParticipantId().equals(pN.getId()) && "VULNERAVEL".equals(c.getConditionKey())
                && c.getExpiresAt() == ConditionExpiry.END_OF_TARGET_TURN);
    }

    @Test
    @DisplayName("Genitais: passar no Teste de Vontade evita o Vulnerável, mas o SP já foi")
    void groinStrikeWillSuccessAvoidsVulnerable() {
        groinStrike(14, msg(15, 10, 5));
        assertThat(npcSheet.getCurrentSp()).isEqualTo(15);
        assertThat(cList).noneMatch(c -> "VULNERAVEL".equals(c.getConditionKey()));
    }

    @Test
    @DisplayName("Genitais: no crítico o alvo falha sozinho no Teste de Vontade")
    void groinCriticalFailsWillAutomatically() {
        groinStrike(30, msg(25, 20, 5));
        assertThat(cList).anyMatch(c -> c.getParticipantId().equals(pN.getId()) && "VULNERAVEL".equals(c.getConditionKey()));
    }

    private AttackResponse localized(String region, RollMessage atk, RollMessage other) {
        npcSheet.setCurrentHp(30);
        npcSheet.setCurrentSp(20);
        npcSheet.setSpMax(20);
        CreateAttackRequest soco = new CreateAttackRequest(pA.getId(), RollSourceType.BASIC_ATTACK, null, null,
                BasicAttack.SOCO, AttackActionKind.MAJOR, List.of(pN.getId()), region, null);
        return fight(soco, ReactionType.NONE, atk, other);
    }

    private boolean has(String key, ConditionExpiry ex) {
        return cList.stream().anyMatch(c -> c.getParticipantId().equals(pN.getId()) && key.equals(c.getConditionKey())
                && (ex == null || c.getExpiresAt() == ex));
    }

    @Test
    @DisplayName("2.2 Olhos: Meio-Cego por 1 rodada; já Meio-Cego, fica Cego; crítico dura até o tratamento")
    void eyesBlind() {
        localized("Olhos", msg(15, 10, 5), null);
        assertThat(has("MEIO_CEGO", ConditionExpiry.END_OF_ROUND)).isTrue();
        cList.clear();
        localized("Olhos", msg(25, 20, 5), null);
        assertThat(has("MEIO_CEGO", ConditionExpiry.MANUAL)).isTrue();
    }

    @Test
    @DisplayName("2.2 Diafragma: perde 1/4 do SP atual")
    void diaphragmQuarterSp() {
        localized("Diafragma", msg(15, 10, 5), null);
        assertThat(npcSheet.getCurrentSp()).isEqualTo(15);
    }

    @Test
    @DisplayName("2.2 Têmpora e Coxa: efeito do crítico (Atordoado / Derrubado); sem crítico, nada")
    void criticalEffects() {
        localized("Têmpora", msg(15, 10, 5), null);
        assertThat(has("ATORDOADO", null)).isFalse();
        localized("Têmpora", msg(25, 20, 5), null);
        assertThat(has("ATORDOADO", null)).isTrue();
        cList.clear();
        localized("Coxa", msg(25, 20, 5), null);
        assertThat(has("DERRUBADO", null)).isTrue();
    }

    @Test
    @DisplayName("2.2 Joelho: Quebra de Base; falha no teste de Destreza ND 12 derruba")
    void kneeBreaksBase() {
        localized("Joelho", msg(15, 10, 5), msg(12, 10, null));
        assertThat(has("QUEBRA_DE_BASE", null)).isTrue();
        assertThat(has("DERRUBADO", null)).isFalse();
        cList.clear();
        localized("Joelho", msg(15, 10, 5), msg(11, 10, null));
        assertThat(has("DERRUBADO", null)).isTrue();
    }
}
