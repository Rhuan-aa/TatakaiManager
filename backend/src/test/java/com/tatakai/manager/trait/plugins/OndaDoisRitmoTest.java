package com.tatakai.manager.trait.plugins;

import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.*;
import com.tatakai.manager.trait.plugins.epic.*;
import com.tatakai.manager.trait.plugins.legendary.RegeneracaoSobreHumanaTrait;
import com.tatakai.manager.trait.plugins.rare.*;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OndaDoisRitmoTest {

    private final CharacterSheet s = CharacterSheet.builder().str(40).dex(40).con(40).intl(40).cha(40).men(40)
            .hpMax(100).currentHp(100).spMax(40).currentSp(40).build();
    private final Actor me = new Actor(EncounterParticipant.builder().build(), s, Set.of());
    private final TraitPort port = Mockito.mock(TraitPort.class);
    private final TraitState combat = TraitState.detached();

    private void fire(TraitPlugin p, TraitEvent ev, String detail) {
        EventCtx c = new EventCtx(me, null, round, detail, 0, port);
        c.scope(combat, TraitState.detached());
        p.on(ev, c);
    }

    private int round = 1;

    private Contribution ask(TraitPlugin p, Query.Kind kind, Attribute a) {
        Contribution out = new Contribution();
        p.modify(Query.of(kind, me, null).role(Query.Role.SELF).attribute(a).combat(combat).build(), out);
        return out;
    }

    private static int sum(Contribution c, String cat) {
        return c.parts(cat).stream().mapToInt(x -> x.value()).sum();
    }

    @Test
    void estressado() {
        var p = new EstressadoTrait();
        for (int i = 0; i < 4; i++) fire(p, TraitEvent.ROUND_END, null);
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT, Attribute.DEX), "HIT")).isEqualTo(2);
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT, Attribute.STR), "HIT")).isZero();
        for (int i = 0; i < 9; i++) fire(p, TraitEvent.ROUND_END, null);
        var counter = p.counters(new ActionCtx(me, combat, TraitState.detached(), true, false, 1)).getFirst();
        assertThat(counter.value()).isEqualTo(6);
        assertThat(counter.max()).isEqualTo(6);
    }

    @Test
    void acumuloDeEstresse() {
        var p = new AcumuloDeEstresseTrait();
        var ctx = new ActionCtx(me, combat, TraitState.detached(), true, false, 1);
        fire(p, TraitEvent.ROUND_END, null);
        assertThat(p.actions(ctx).getFirst().available()).isFalse();
        for (int i = 0; i < 3; i++) {
            fire(p, TraitEvent.GOT_HIT, "BLUNT");
            fire(p, TraitEvent.ROUND_END, null);
        }
        assertThat(sum(ask(p, Query.Kind.ATTACK_DAMAGE, null), "DAMAGE")).isEqualTo(6);
        assertThat(p.actions(ctx).getFirst().available()).isTrue();
        p.use("ROMPER", new UseCtx(me, null, null, 0, combat, TraitState.detached(), port));
        assertThat(ask(p, Query.Kind.ATTACK_DAMAGE, null).diceFactor()).isEqualTo(1);
        fire(p, TraitEvent.TURN_END, null); // turno em que rompeu: nada acaba
        fire(p, TraitEvent.TURN_START, null);
        assertThat(ask(p, Query.Kind.ATTACK_DAMAGE, null).diceFactor()).isEqualTo(2);
        fire(p, TraitEvent.HIT, null);
        assertThat(ask(p, Query.Kind.ATTACK_DAMAGE, null).diceFactor()).isEqualTo(1);
        fire(p, TraitEvent.TURN_END, null);
        assertThat(sum(ask(p, Query.Kind.ATTACK_DAMAGE, null), "DAMAGE")).isZero();
        verify(port).addCondition(eq(me), eq("DESORIENTADO"), any(), any(), any());
    }

    @Test
    void sangueEspesso() {
        s.setOpenWounds(2);
        fire(new SangueEspessoTrait(), TraitEvent.TURN_START, null);
        verify(port, times(1)).closeWound(me);
    }

    @Test
    void regeneracao() {
        var p = new RegeneracaoSobreHumanaTrait();
        s.setCurrentHp(50);
        when(port.roll(eq("1d4"), anyString())).thenReturn(3);
        fire(p, TraitEvent.TURN_START, null);
        verify(port).hp(eq(me), intThat(v -> v > 3));
        verify(port).sp(me, -3);
        verify(port).closeWound(me);
        reset(port);
        s.setCurrentSp(2);
        fire(p, TraitEvent.TURN_START, null);
        verifyNoInteractions(port);
        s.setCurrentSp(40);
        p.use("SUSPENDER", new UseCtx(me, null, null, 0, combat, TraitState.detached(), port));
        fire(p, TraitEvent.TURN_START, null);
        verifyNoInteractions(port);
    }

    @Test
    void semPresenca() {
        var p = new SemPresencaTrait();
        fire(p, TraitEvent.ROUND_END, null);
        fire(p, TraitEvent.HIT, null); // agiu nesta rodada
        fire(p, TraitEvent.ROUND_END, null);
        fire(p, TraitEvent.TURN_START, null);
        verifyNoInteractions(port);
        fire(p, TraitEvent.ROUND_END, null);
        fire(p, TraitEvent.ROUND_END, null);
        fire(p, TraitEvent.TURN_START, null);
        verify(port).addCondition(eq(me), eq("FURTIVO"), any(), any(), any());
        assertThat(ask(p, Query.Kind.ATTRIBUTE_TEST, Attribute.CHA).advantage()).isEqualTo(-1);
        assertThat(ask(p, Query.Kind.ATTRIBUTE_TEST, Attribute.STR).advantage()).isZero();
    }

    @Test
    void corpoDoCombatente() {
        var p = new CorpoDoCombatenteTrait();
        fire(p, TraitEvent.GOT_HIT, "BLUNT"); // rodada 1: ainda não
        round = 3;
        for (int i = 0; i < 7; i++) fire(p, TraitEvent.GOT_HIT, "BLUNT");
        Contribution c = new Contribution();
        p.modify(Query.of(Query.Kind.INCOMING_DAMAGE, me, null).role(Query.Role.SELF).damageType("BLUNT")
                .combat(combat).build(), c);
        assertThat(c.reduction()).isEqualTo(5);
        verify(port, times(1)).pendingOvercome(1);
        s.setCurrentHp(10);
        fire(p, TraitEvent.ROUND_END, null);
        fire(p, TraitEvent.ROUND_END, null);
        verify(port, times(2)).pendingOvercome(1);
    }

    @Test
    void coracaoDeAtleta() {
        var p = new CoracaoDeAtletaTrait();
        TraitMods.Builder b = new TraitMods.Builder();
        p.mods(b, s);
        assertThat(b.build().spFloor()).isGreaterThan(10);
        s.setCurrentSp(-11);
        fire(p, TraitEvent.COMBAT_END, null);
        verify(port).physicalFatigue(2);
        verify(port).sp(me, 11);
        var a = p.actions(new ActionCtx(me, combat, TraitState.detached(), true, false, 1)).getFirst();
        assertThat(a.pa()).isEqualTo(2);
        assertThat(a.maxUses()).isEqualTo(1);
        p.use("RESPIRACAO", new UseCtx(me, null, null, 0, combat, TraitState.detached(), port));
        verify(port).sp(eq(me), intThat(v -> v > 0 && v < 11));
    }
}
