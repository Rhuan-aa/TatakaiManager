package com.tatakai.manager.trait.plugins;

import com.tatakai.manager.combat.entity.CombatAction;
import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.*;
import com.tatakai.manager.trait.plugins.common.*;
import com.tatakai.manager.trait.plugins.divine.FisicoPerfeitoTrait;
import com.tatakai.manager.trait.plugins.epic.*;
import com.tatakai.manager.trait.plugins.legendary.*;
import com.tatakai.manager.trait.plugins.rare.*;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OndaDoisAtaqueTest {

    private final CharacterSheet s = CharacterSheet.builder().str(60).dex(40).con(60).intl(40).cha(40).men(60)
            .hpMax(100).currentHp(100).spMax(40).currentSp(40).weightKg(80).build();
    private final Actor me = new Actor(EncounterParticipant.builder().id(UUID.randomUUID()).build(), s, Set.of());
    private final Actor foe = new Actor(EncounterParticipant.builder().id(UUID.randomUUID()).team(2).build(),
            CharacterSheet.builder().build(), Set.of());
    private final TraitPort port = Mockito.mock(TraitPort.class);
    private final TraitState combat = TraitState.detached();
    private final UUID tech = UUID.randomUUID();

    private void fire(TraitPlugin p, TraitEvent ev, String detail, int amount) {
        EventCtx c = new EventCtx(me, foe, 1, detail, amount, port);
        c.scope(combat, TraitState.detached());
        p.on(ev, c);
    }

    private void fire(TraitPlugin p, TraitEvent ev) {
        fire(p, ev, null, 0);
    }

    private Contribution ask(TraitPlugin p, Query.Kind kind, UnaryOperator<Query.QueryBuilder> more) {
        Contribution out = new Contribution();
        p.modify(more.apply(Query.of(kind, me, foe).owner(me).role(Query.Role.SELF).combat(combat)).build(), out);
        return out;
    }

    private Contribution ask(TraitPlugin p, Query.Kind kind) {
        return ask(p, kind, q -> q);
    }

    private static int sum(Contribution c, String cat) {
        return c.parts(cat).stream().mapToInt(x -> x.value()).sum();
    }

    private void use(TraitPlugin p, String id, String option) {
        p.use(id, new UseCtx(me, foe, option, 0, combat, TraitState.detached(), port));
    }

    private ActionCtx ctx() {
        return new ActionCtx(me, combat, TraitState.detached(), true, false, 1);
    }

    @Test
    void paGratisUmaVez() {
        var maos = new MaosRapidasTrait();
        assertThat(ask(maos, Query.Kind.PA_COST, q -> q.action(CombatAction.RELOAD)).paOverride()).isZero();
        assertThat(ask(maos, Query.Kind.PA_COST, q -> q.action(CombatAction.DRAW)).paOverride()).isNull();
        var fibra = new FibraRapidaTrait();
        combat.put("USOU", 0); // no jogo cada plugin tem seu prefixo
        assertThat(ask(fibra, Query.Kind.PA_COST, q -> q.action(CombatAction.MINOR_OFFENSIVE)).paOverride()).isEqualTo(1);
        assertThat(ask(fibra, Query.Kind.PA_COST, q -> q.action(CombatAction.MINOR_OFFENSIVE)).paOverride()).isNull();
        fire(fibra, TraitEvent.TURN_START);
        assertThat(ask(fibra, Query.Kind.PA_COST, q -> q.action(CombatAction.MINOR_OFFENSIVE)).paOverride()).isEqualTo(1);
    }

    @Test
    void bracosLongos() {
        use(new BracosLongosTrait(), "GRANDES_BRACOS", null);
        verify(port).log(anyString());
    }

    @Test
    void compassoInterno() {
        var p = new CompassoInternoTrait();
        fire(p, TraitEvent.HIT, tech.toString(), 0);
        UnaryOperator<Query.QueryBuilder> other = q -> q.technique(true).sourceId(UUID.randomUUID());
        assertThat(ask(p, Query.Kind.PA_COST, other).paOverride()).isEqualTo(2);
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT, other), "HIT")).isEqualTo(2);
        fire(p, TraitEvent.MISS);
        assertThat(ask(p, Query.Kind.PA_COST, other).paOverride()).isNull();
    }

    @Test
    void decisivo() {
        var p = new DecisivoTrait();
        fire(p, TraitEvent.TURN_START);
        for (int i = 0; i < 4; i++) fire(p, TraitEvent.HIT);
        verify(port, times(2)).pa(me, 1);
        use(p, "SIMULTANEO", null);
        assertThat(ask(p, Query.Kind.PA_COST, q -> q.action(CombatAction.MAJOR)).paOverride()).isZero();
        assertThat(ask(p, Query.Kind.REACTION, q -> q.role(Query.Role.TARGET)).advantage()).isEqualTo(-1);
        fire(p, TraitEvent.HIT);
        assertThat(ask(p, Query.Kind.REACTION, q -> q.role(Query.Role.TARGET)).advantage()).isZero();
    }

    @Test
    void glutao() {
        var p = new GlutaoTrait();
        fire(p, TraitEvent.COMBAT_START);
        int reserve = p.counters(ctx()).getFirst().value();
        assertThat(reserve).isPositive();
        UnaryOperator<Query.QueryBuilder> opt = q -> q.options(List.of("GLUTAO.RESERVA"));
        assertThat(sum(ask(p, Query.Kind.ATTACK_DAMAGE, opt), "DAMAGE")).isEqualTo(3);
        fire(p, TraitEvent.HIT);
        verify(port).sp(me, 1);
        assertThat(p.counters(ctx()).getFirst().value()).isEqualTo(reserve - 1);
        fire(p, TraitEvent.COMBAT_END);
        verify(port).weightKg(-0.2);
    }

    @Test
    void nascidoDosTrovoes() {
        var p = new NascidoDosTrovoesTrait();
        for (int i = 0; i < 3; i++) use(p, "CARREGAR", null);
        var out = ask(p, Query.Kind.ATTACK_DAMAGE, q -> q.options(List.of("NASCIDO_DOS_TROVOES.DESCARREGAR:3")));
        assertThat(out.dice()).containsExactly(new RollRules.Dice(3, 6));
        fire(p, TraitEvent.HIT);
        verify(port).attributeTest(eq(foe), any(), eq(15), anyString());
        verify(port).addCondition(eq(foe), eq("DESORIENTADO"), any(), any(), any());
        assertThat(p.counters(ctx()).getFirst().value()).isZero();
    }

    @Test
    void equilibrioSuperiorPrimeiroAcerto() {
        var p = new EquilibrioSuperiorTrait();
        assertThat(sum(ask(p, Query.Kind.ATTACK_DAMAGE), "DAMAGE")).isPositive();
        fire(p, TraitEvent.HIT);
        assertThat(sum(ask(p, Query.Kind.ATTACK_DAMAGE), "DAMAGE")).isZero();
    }

    @Test
    void fisicoPerfeitoAjustes() {
        var p = new FisicoPerfeitoTrait();
        ask(p, Query.Kind.ATTACK_HIT, q -> q.options(List.of("FISICO_PERFEITO.AJUSTE:FLUIDEZ")));
        when(port.roll(eq("1d6"), anyString())).thenReturn(4);
        when(port.attributeTest(eq(foe), any(), anyInt(), anyString())).thenReturn(false);
        fire(p, TraitEvent.HIT, "SOCO", 9);
        verify(port).pa(me, 1);
        verify(port).hp(foe, -4);
        verify(port).addCondition(eq(foe), eq("DERRUBADO"), any(), any(), any());
    }

    @Test
    void regenteInterno() {
        var p = new RegenteInternoTrait();
        use(p, "MARCHA", "FORCAR");
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT), "HIT")).isEqualTo(2);
        assertThat(sum(ask(p, Query.Kind.ATTACK_DAMAGE), "DAMAGE")).isEqualTo(4);
        assertThat(ask(p, Query.Kind.SP_COST).spDelta()).isEqualTo(3);
        use(p, "MARCHA", "POUPAR");
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT), "HIT")).isEqualTo(-3);
        fire(p, TraitEvent.TURN_START);
        verify(port).sp(me, 3);
    }

    @Test
    void vinculoPsicomuscular() {
        var p = new VinculoPsicomuscularTrait();
        use(p, "NIVEL", "3");
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT), "HIT")).isPositive();
        assertThat(sum(ask(p, Query.Kind.ATTACK_DAMAGE), "DAMAGE")).isPositive();
        assertThat(ask(p, Query.Kind.ATTACK_DAMAGE).flags()).contains("DIE_UP");
        fire(p, TraitEvent.TURN_END);
        verify(port).sp(me, -6);
        verify(port).openWounds(me, 2);
        fire(p, TraitEvent.COMBAT_END);
        verify(port).physicalFatigue(1);
        var order = p.actions(ctx()).stream().filter(a -> a.id().equals("ORDEM")).findFirst().orElseThrow();
        assertThat(order.sp()).isEqualTo(1);
        use(p, "ORDEM", "FIQUE_DE_PE");
        assertThat(ask(p, Query.Kind.CONDITION_BLOCK, q -> q.detail("ATORDOADO")).cancelled()).isTrue();
        fire(p, TraitEvent.TURN_START);
        assertThat(ask(p, Query.Kind.CONDITION_BLOCK, q -> q.detail("ATORDOADO")).cancelled()).isFalse();
    }

    @Test
    void degrauDeDado() {
        assertThat(RollRules.stepUp(new RollRules.Dice(1, 6))).isEqualTo(new RollRules.Dice(1, 8));
        assertThat(RollRules.stepUp(new RollRules.Dice(3, 20))).isEqualTo(new RollRules.Dice(3, 20));
    }
}
