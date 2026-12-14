package com.tatakai.manager.trait.plugins;

import com.tatakai.manager.combat.entity.BasicAttack;
import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.*;
import com.tatakai.manager.trait.plugins.epic.LutadorSonambuloTrait;
import com.tatakai.manager.trait.plugins.legendary.MonstrificacaoTrait;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OndaQuatroTransformacaoTest {

    private final CharacterSheet s = CharacterSheet.builder().str(40).con(40).hpMax(80).currentHp(0)
            .spMax(40).currentSp(0).kpMax(6).currentKp(0).build();
    private final Actor me = new Actor(EncounterParticipant.builder().id(UUID.randomUUID()).build(), s, Set.of());
    private final Actor foe = new Actor(EncounterParticipant.builder().id(UUID.randomUUID()).team(2).build(),
            CharacterSheet.builder().build(), Set.of());
    private final TraitPort port = Mockito.mock(TraitPort.class);
    private final TraitState combat = TraitState.detached();
    private final TraitState sheet = TraitState.detached();

    private void fire(TraitPlugin p, TraitEvent ev, String detail) {
        EventCtx c = new EventCtx(me, foe, 1, detail, 0, port);
        c.scope(combat, sheet);
        p.on(ev, c);
    }

    private Contribution ask(TraitPlugin p, Query.Kind kind, UnaryOperator<Query.QueryBuilder> more) {
        Contribution out = new Contribution();
        p.modify(more.apply(Query.of(kind, me, foe).owner(me).role(Query.Role.SELF).combat(combat).sheet(sheet))
                .build(), out);
        return out;
    }

    private void use(TraitPlugin p, String id, String option) {
        p.use(id, new UseCtx(me, null, option, 0, combat, sheet, port));
    }

    private Contribution knockout(TraitPlugin p, String cause) {
        return ask(p, Query.Kind.BEFORE_KNOCKOUT, q -> q.detail(cause));
    }

    @Test
    void sonambulo() {
        var p = new LutadorSonambuloTrait();
        Contribution first = knockout(p, "HP");
        assertThat(first.cancelled()).isTrue();
        assertThat(first.flags()).isEmpty();
        fire(p, TraitEvent.KNOCKOUT_AVERTED, "HP");
        verify(port).kp(me, 3);
        verify(port).sp(me, 20);
        verify(port).hp(me, 20);
        assertThat(knockout(p, "SP").cancelled()).isFalse(); // queda em transe é definitiva
        Contribution third = knockout(p, "SP");
        assertThat(third.cancelled()).isTrue();
        assertThat(third.flags()).containsExactly("WILL_TO_STAY_16");
        fire(p, TraitEvent.KNOCKOUT_AVERTED, "SP");
        verify(port).sp(me, 10);
        fire(p, TraitEvent.TURN_START, null);
        verify(port, never()).addCondition(any(), anyString(), any(), any(), any());
        fire(p, TraitEvent.TURN_START, null);
        verify(port).addCondition(eq(me), eq("INCONSCIENTE"), any(), any(), any());
    }

    @Test
    void formaMonstro() {
        var p = new MonstrificacaoTrait();
        s.setStr(48);
        s.setCurrentHp(80);
        var ctx = new ActionCtx(me, combat, sheet, true, false, 1);
        assertThat(p.actions(ctx).getFirst().available()).isFalse();
        s.setCurrentHp(15);
        var form = p.actions(ctx).getFirst();
        assertThat(form.available()).isTrue();
        assertThat(form.pa()).isEqualTo(1);
        use(p, "FORMA", null);
        verify(port).tempHp(me, 20);
        assertThat(ask(p, Query.Kind.INCOMING_DAMAGE, q -> q.damageType("SLASH")).reduction()).isEqualTo(1);
        assertThat(ask(p, Query.Kind.ATTACK_DAMAGE, q -> q.basic(BasicAttack.SOCO)).dice()).hasSize(1);
        assertThat(ask(p, Query.Kind.ATTACK_HIT, q -> q.attribute(Attribute.STR)).parts("HIT")).isNotEmpty();
        fire(p, TraitEvent.HIT, "SOCO");
        verify(port).openWounds(foe, 1);
        when(port.roll(eq("1d6"), anyString())).thenReturn(4);
        fire(p, TraitEvent.TURN_START, null);
        verify(port).hp(eq(me), intThat(v -> v >= 4));
        verify(port).closeWound(me);
        fire(p, TraitEvent.TURN_START, null);
        verify(port).tempHp(me, 0);
        verify(port).physicalFatigue(2);
        assertThat(sheet.get("MARCAS")).isEqualTo(1);
    }

    @Test
    void mutacoesEEstagios() {
        var p = new MonstrificacaoTrait();
        for (int i = 0; i < 3; i++) use(p, "MUTACAO", "CARAPACA");
        assertThat(sheet.get("MUT.CARAPACA")).isEqualTo(3);
        assertThat(sheet.get("ESTAGIO")).isEqualTo(1);
        assertThat(ask(p, Query.Kind.INCOMING_DAMAGE, q -> q.damageType("BLUNT")).reduction()).isEqualTo(6);
        var outside = new ActionCtx(me, combat, sheet, false, false, 0);
        assertThat(p.actions(outside)).filteredOn(a -> a.id().equals("MUTACAO")).allMatch(TraitAction::masterOnly);
        var vt = p.actions(outside).stream().filter(a -> a.id().equals("VT")).findFirst().orElseThrow();
        assertThat(vt.available()).isTrue();
        use(p, "VT", "STR");
        verify(port).attribute(Attribute.STR, 2);
        use(p, "MUTACAO", "COURO");
        assertThat(ask(p, Query.Kind.INCOMING_DAMAGE, q -> q.damageType("ENV")).damageFactor()).isEqualTo(0.5);
        use(p, "MUTACAO", "ARTICULACOES");
        assertThat(ask(p, Query.Kind.ESCAPE, q -> q.detail("AGARRADO")).parts("HIT")).extracting(x -> x.value())
                .containsExactly(2);
        use(p, "MUTACAO", "PULMAO");
        fire(p, TraitEvent.TURN_START, null);
        verify(port).sp(me, 2);
    }
}
