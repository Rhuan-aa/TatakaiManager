package com.tatakai.manager.sheet;

import com.tatakai.manager.campaign.entity.Campaign;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.OptionalRule;
import com.tatakai.manager.campaign.service.CampaignRuleService;
import com.tatakai.manager.roll.entity.Roll;
import com.tatakai.manager.roll.entity.RollChannel;
import com.tatakai.manager.roll.service.RollService;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.BodyPart;
import com.tatakai.manager.sheet.entity.BombState;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.exception.InvalidCharacterSheetException;
import com.tatakai.manager.sheet.exception.SheetEntryNotFoundException;
import com.tatakai.manager.sheet.service.BombService;
import com.tatakai.manager.sheet.service.SheetActivityLogService;
import com.tatakai.manager.sheet.service.rules.BombRules;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
@DisplayName("§55 BombService — Pressão, Ciclos, Consequências e relógio")
class BombServiceTest {

    @Mock private RollService rolls;
    @Mock private SheetActivityLogService activityLog;
    @Mock private CampaignRuleService ruleService;

    private BombService bombs;
    private CharacterSheet s;
    private UUID campaignId;
    private final Map<String, Deque<Integer>> dice = new HashMap<>();
    private final List<String> rolled = new ArrayList<>();
    private final List<Integer> d20Advantage = new ArrayList<>();
    private final List<RollChannel> channels = new ArrayList<>();

    @BeforeEach
    void setUp() {
        Campaign c = Campaign.builder().id(UUID.randomUUID()).build();
        campaignId = c.getId();
        s = CharacterSheet.builder().id(UUID.randomUUID()).name("Rafael").spMax(40).currentSp(40).weightKg(70)
                .campaignMember(CampaignMember.builder().campaign(c).build()).build();
        lenient().when(rolls.rollInternal(any(), anyString(), anyString(), any(), any(), anyInt(), any()))
                .thenAnswer(i -> {
                    String expr = i.getArgument(1);
                    rolled.add(expr);
                    if ("1d20".equals(expr)) d20Advantage.add(i.getArgument(5));
                    channels.add(i.getArgument(6));
                    Deque<Integer> q = dice.get(expr);
                    return Roll.builder().total(q == null || q.isEmpty() ? 20 : q.poll()).build();
                });
        bombs = new BombService(rolls, activityLog, ruleService, com.tatakai.manager.trait.FakeTraits.registry());
    }

    private void next(String expr, int... totals) {
        for (int t : totals) dice.computeIfAbsent(expr, k -> new ArrayDeque<>()).add(t);
    }

    private BombState state() {
        return s.getBombs();
    }

    private BombState.Cycle start(String key, String option) {
        bombs.startCycle(s, key, option, null, null);
        return state().getCycles().get(state().getCycles().size() - 1);
    }

    private void finish(BombState.Cycle c) {
        bombs.endEntry(s, c.getId(), null);
    }

    private void days(int n, boolean treated) {
        for (int i = 0; i < n; i++) bombs.onDay(s, treated, null);
    }

    private Optional<BombState.Effect> effect(String kind) {
        return state().getEffects().stream().filter(e -> kind.equals(e.getKind())).findFirst();
    }

    private void consequence(int d6) {
        next("1d6", d6);
        bombs.consequence(s, null);
    }

    @Test
    @DisplayName("Início de Ciclo: escolha obrigatória, sem duplicar, Hormônio no teto é recusado")
    void startRules() {
        assertThatThrownBy(() -> start("CICLO_LEVE", null)).isInstanceOf(InvalidCharacterSheetException.class);
        assertThatThrownBy(() -> start("CICLO_LEVE", "CON")).isInstanceOf(InvalidCharacterSheetException.class);
        start("CICLO_LEVE", "DEX");
        assertThatThrownBy(() -> start("CICLO_LEVE", "STR")).hasMessageContaining("já está em uso");
        BombRules.of(s).setGrowthLimiter(9);
        assertThatThrownBy(() -> start("HORMONIO", "STR")).hasMessageContaining("+9");
    }

    @Test
    @DisplayName("Veterinário adulterado em 1–2; Ciclos sobrepostos ficam stacked; Exaurido marca strained")
    void startFlags() {
        next("1d6", 2);
        assertThat(start("BOMBA_VETERINARIO", null).isAdulterated()).isTrue();
        s.setPhysicalFatigue(50);
        BombState.Cycle second = start("QUEIMADOR", null);
        assertThat(second.isStrained()).isTrue();
        assertThat(state().getCycles()).allMatch(BombState.Cycle::isStacked);
    }

    @Test
    @DisplayName("Rolagem de jogador é registrada com o papel dele, não como Mestre")
    void playerRollKeepsRole() {
        bombs.startCycle(s, "BOMBA_VETERINARIO", null, UUID.randomUUID(), com.tatakai.manager.sheet.entity.ActorRole.PLAYER);
        org.mockito.Mockito.verify(rolls).rollInternal(any(), org.mockito.ArgumentMatchers.eq("1d6"), anyString(), any(),
                org.mockito.ArgumentMatchers.eq(com.tatakai.manager.sheet.entity.ActorRole.PLAYER), anyInt(), any());
    }

    @Test
    @DisplayName("Fim de Ciclo: soma o Dado de Risco e testa o d20 (≤ Pressão = Consequência)")
    void cycleEnd() {
        BombRules.of(s).setPressure(2);
        next("1d8", 5);
        next("1d20", 8);
        finish(start("CICLO_PESADO", null));
        assertThat(state().getPressure()).isEqualTo(7);
        assertThat(rolled).containsExactly("1d8", "1d20");
        assertThat(d20Advantage).containsExactly(0);

        next("1d8", 1);
        next("1d20", 8);
        next("1d6", 5);
        finish(start("CICLO_PESADO", null));
        assertThat(state().isDependence()).isTrue();
        assertThat(state().getCycles()).isEmpty();
    }

    @Test
    @DisplayName("Duas bombas no mesmo fim: um d20 com desvantagem")
    void disadvantage() {
        BombState.Cycle a = start("CICLO_PESADO", null);
        start("QUEIMADOR", null);
        next("1d8", 2);
        finish(a);
        assertThat(d20Advantage).containsExactly(-1);
    }

    @Test
    @DisplayName("Hormônio: +3 no Limitador só com treino, até +9 na vida")
    void growth() {
        next("1d10", 1, 1);
        finish(start("HORMONIO", "STR"));
        assertThat(s.getLimiterAdjustments()).isNullOrEmpty();
        BombState.Cycle c = start("HORMONIO", "STR");
        c.setTrained(true);
        finish(c);
        assertThat(s.getLimiterAdjustments()).containsEntry("STR", 3);
        assertThat(state().getGrowthLimiter()).isEqualTo(3);
    }

    @Test
    @DisplayName("C1 Pavio Curto e C2 Insônia: +2 Mental e efeito de 7 dias que expira")
    void moodAndInsomnia() {
        consequence(1);
        consequence(2);
        assertThat(s.getMentalFatigue()).isEqualTo(2);
        assertThat(effect("PAVIO_CURTO")).isPresent();
        assertThat(effect("INSONIA")).get().extracting(BombState.Effect::getDaysLeft).isEqualTo(7);
        days(7, false);
        assertThat(state().getEffects()).isEmpty();
    }

    @Test
    @DisplayName("C3 Distensão: pendência; o Mestre escolhe o atributo físico")
    void distension() {
        consequence(3);
        UUID id = state().getPending().get(0).getId();
        assertThatThrownBy(() -> bombs.resolvePending(s, id, "MEN")).isInstanceOf(InvalidCharacterSheetException.class);
        bombs.resolvePending(s, id, "DEX");
        assertThat(state().getPending()).isEmpty();
        assertThat(effect("DISTENSAO")).get().satisfies(e -> {
            assertThat(e.getTarget()).isEqualTo("DEX");
            assertThat(e.getDaysLeft()).isEqualTo(14);
        });
    }

    @Test
    @DisplayName("C4 Coração Forçado: SP máx −10 (mín. 1) e volta quando a Pressão zera; Pressão nunca negativa")
    void forcedHeart() {
        s.setSpMax(8);
        s.setCurrentSp(8);
        BombRules.of(s).setPressure(3);
        consequence(4);
        assertThat(s.getSpMax()).isEqualTo(1);
        assertThat(s.getCurrentSp()).isEqualTo(1);
        bombs.setPressure(s, -5);
        assertThat(state().getPressure()).isZero();
        assertThat(s.getSpMax()).isEqualTo(8);
        assertThat(state().getEffects()).isEmpty();
    }

    @Test
    @DisplayName("Sequelas: Tendão (pendência, lesão −5 por 56 dias), Fígado e Coração Espesso")
    void sequels() {
        next("1d6", 6, 1);
        bombs.consequence(s, null);
        bombs.resolvePending(s, state().getPending().get(0).getId(), "LEFT_LEG");
        assertThat(s.getInjuries()).singleElement().satisfies(i -> {
            assertThat(i.getAffectedAttribute()).isEqualTo(Attribute.DEX);
            assertThat(i.getLimiterReduction()).isEqualTo(5);
            assertThat(i.getBodyPart()).isEqualTo(BodyPart.LEFT_LEG);
        });
        days(56, false);
        assertThat(s.getInjuries()).isEmpty();

        next("1d6", 6, 5);
        bombs.consequence(s, null);
        assertThat(s.getLimiterAdjustments()).containsEntry("SP", -10);
    }

    @Test
    @DisplayName("Fígado só sai ao zerar a Pressão se todas as semanas de queda foram tratadas")
    void liver() {
        BombRules.of(s).setPressure(4);
        next("1d6", 6, 3);
        bombs.consequence(s, null);
        assertThat(s.getInjuries()).singleElement().extracting("limiterReduction").isEqualTo(10);
        days(14, true);
        assertThat(state().getPressure()).isZero();
        assertThat(s.getInjuries()).isEmpty();

        BombRules.of(s).setPressure(4);
        next("1d6", 6, 3);
        bombs.consequence(s, null);
        days(14, false);
        assertThat(state().getPressure()).isZero();
        assertThat(s.getInjuries()).hasSize(1);
    }

    @Test
    @DisplayName("Relógio: Ciclo termina em 7 dias; não há queda durante o Ciclo; semana limpa −2, tratada −4")
    void clock() {
        BombRules.of(s).setPressure(10);
        next("1d8", 1);
        start("CICLO_PESADO", null);
        days(6, true);
        assertThat(state().getCycles()).hasSize(1);
        days(1, true);
        assertThat(state().getCycles()).isEmpty();
        assertThat(state().getPressure()).isEqualTo(11);
        days(7, false);
        assertThat(state().getPressure()).isEqualTo(9);
        days(7, true);
        assertThat(state().getPressure()).isEqualTo(5);
    }

    @Test
    @DisplayName("Abstinência: +1 Desgaste Mental por semana sem Ciclo")
    void withdrawal() {
        BombRules.of(s).setPressure(20);
        consequence(5);
        days(14, false);
        assertThat(s.getMentalFatigue()).isEqualTo(2);
    }

    @Test
    @DisplayName("Creatina: +0,2 kg só sem pote ativo; o mesmo item de Treino não vale 2× no dia")
    void creatine() {
        bombs.openCreatine(s);
        assertThat(s.getWeightKg()).isEqualTo(70.2);
        assertThatThrownBy(() -> bombs.openCreatine(s)).hasMessageContaining("duas vezes");
        days(1, false);
        bombs.openCreatine(s);
        assertThat(s.getWeightKg()).isEqualTo(70.2);
        assertThat(state().getEffects()).hasSize(1);
    }

    @Test
    @DisplayName("Bombas de Luta: riscos somados, um d20 com desvantagem; Adrenalina Sintética cobra o Desgaste")
    void fightBombs() {
        UUID enc = UUID.randomUUID();
        bombs.takeFight(s, "ANFETAMINA", null, 1);
        bombs.onCombatStart(s, enc);
        bombs.takeFight(s, "ADRENALINA_SINTETICA", enc, 2);
        next("1d4", 3);
        next("1d8", 4);
        bombs.onCombatEnd(s, enc, null);
        assertThat(state().getPressure()).isEqualTo(7);
        assertThat(d20Advantage).containsExactly(-1);
        assertThat(s.getPhysicalFatigue()).isEqualTo(2);
        assertThat(s.getMentalFatigue()).isEqualTo(2);
        assertThat(state().getFight()).isEmpty();

        bombs.takeFight(s, "ANFETAMINA", null, 1);
        next("1d4", 1);
        bombs.onRest(s, null);
        assertThat(state().getPressure()).isEqualTo(8);
    }

    @Test
    @DisplayName("Id desconhecido → 404; PRIVATE_PRESSURE manda as rolagens ao canal do Mestre; NPC é público")
    void unknownAndChannel() {
        assertThatThrownBy(() -> bombs.endEntry(s, UUID.randomUUID(), null))
                .isInstanceOf(SheetEntryNotFoundException.class);
        lenient().when(ruleService.isEnabled(campaignId, OptionalRule.PRIVATE_PRESSURE)).thenReturn(true);
        finish(start("QUEIMADOR", null));
        assertThat(channels).containsOnly(RollChannel.GM_PRIVATE);
        channels.clear();
        s.setCampaignMember(null);
        s.setNpcId(UUID.randomUUID());
        finish(start("QUEIMADOR", null));
        assertThat(channels).containsOnly(RollChannel.PUBLIC);
    }
}
