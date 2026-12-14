package com.tatakai.manager.trait.plugins;

import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.*;
import com.tatakai.manager.trait.plugins.common.*;
import com.tatakai.manager.trait.plugins.epic.EspiritoDeLutaTrait;
import com.tatakai.manager.trait.plugins.rare.*;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OndaDoisAuraTest {

    private static CharacterSheet sheet(int cha, int men) {
        return CharacterSheet.builder().str(40).dex(40).con(40).intl(40).cha(cha).men(men).hpMax(100).currentHp(100).build();
    }

    private static Actor actor(CharacterSheet s, int team) {
        return new Actor(EncounterParticipant.builder().id(UUID.randomUUID()).team(team).build(), s, Set.of());
    }

    private final Actor me = actor(sheet(80, 80), 1);
    private final Actor ally = actor(sheet(10, 20), 1);
    private final Actor foe = actor(sheet(10, 20), 2);
    private final TraitPort port = Mockito.mock(TraitPort.class);
    private final TraitState combat = TraitState.detached();

    private void fire(TraitPlugin p, TraitEvent ev, String detail) {
        EventCtx c = new EventCtx(me, null, 1, detail, 0, port);
        c.scope(combat, TraitState.detached());
        p.on(ev, c);
    }

    private Contribution ask(TraitPlugin p, Query.Kind kind, Query.Role role, Actor self, Actor other, int round, String detail) {
        Contribution out = new Contribution();
        p.modify(Query.of(kind, self, other).owner(me).role(role).round(round).detail(detail).combat(combat).build(), out);
        return out;
    }

    private static int sum(Contribution c, String cat) {
        return c.parts(cat).stream().mapToInt(x -> x.value()).sum();
    }

    private UseCtx use(Actor target) {
        return new UseCtx(me, target, null, 0, combat, TraitState.detached(), port);
    }

    @Test
    void presencaImponente() {
        var p = new PresencaImponenteTrait();
        when(port.enemies()).thenReturn(List.of(foe));
        when(port.willTest(eq(foe), anyInt(), anyString())).thenReturn(false);
        fire(p, TraitEvent.COMBAT_START, null);
        assertThat(sum(ask(p, Query.Kind.ADRENALINE_GAIN, Query.Role.ENEMY, foe, null, 1, null), "ADRENALINE")).isEqualTo(-2);
        assertThat(sum(ask(p, Query.Kind.ADRENALINE_GAIN, Query.Role.ENEMY, foe, null, 2, null), "ADRENALINE")).isZero();
    }

    @Test
    void provocador() {
        var p = new ProvocadorTrait();
        when(port.willTest(eq(foe), anyInt(), anyString())).thenReturn(false);
        p.use("PROVOCAR", use(foe));
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT, Query.Role.ENEMY, foe, ally, 1, null), "HIT")).isEqualTo(-2);
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT, Query.Role.TARGET, foe, me, 1, null), "HIT")).isZero();
        fire(p, TraitEvent.TURN_START, null);
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT, Query.Role.ENEMY, foe, ally, 2, null), "HIT")).isZero();
    }

    @Test
    void liderNato() {
        var p = new LiderNatoTrait();
        p.use("COMANDO", use(ally));
        Contribution preview = new Contribution();
        p.modify(Query.of(Query.Kind.ATTACK_HIT, ally, foe).role(Query.Role.ALLY).owner(me).preview(true).combat(combat)
                .build(), preview);
        int bonus = sum(preview, "HIT");
        assertThat(bonus).isBetween(1, 4);
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT, Query.Role.ALLY, ally, foe, 1, null), "HIT")).isEqualTo(bonus);
        assertThat(sum(ask(p, Query.Kind.REACTION, Query.Role.ALLY, ally, foe, 1, null), "HIT")).isZero();
    }

    @Test
    void intuicaoDeFraquezas() {
        var p = new IntuicaoDeFraquezasTrait();
        when(port.attributeTest(eq(me), any(), eq(18), anyString())).thenReturn(true);
        p.use("LEITURA", use(foe));
        assertThat(ask(p, Query.Kind.ATTACK_HIT, Query.Role.SELF, me, foe, 1, null).advantage()).isEqualTo(1);
        assertThat(ask(p, Query.Kind.REACTION, Query.Role.SELF, me, foe, 1, null).advantage()).isEqualTo(1);
        assertThat(ask(p, Query.Kind.ATTACK_HIT, Query.Role.SELF, me, ally, 1, null).advantage()).isZero();
    }

    @Test
    void presencaSerena() {
        var p = new PresencaSerenaTrait();
        assertThat(sum(ask(p, Query.Kind.WILL, Query.Role.ALLY, ally, null, 1, null), "HIT"))
                .isGreaterThan(2);
        assertThat(ask(p, Query.Kind.BEFORE_KNOCKOUT, Query.Role.ALLY, ally, null, 1, "HP").flags()).isEmpty();
        assertThat(ask(p, Query.Kind.BEFORE_KNOCKOUT, Query.Role.ALLY, ally, null, 1, "SP").flags()).contains("REWILL");
        assertThat(ask(p, Query.Kind.BEFORE_KNOCKOUT, Query.Role.ALLY, ally, null, 2, "SP").flags()).isEmpty();
    }

    @Test
    void espiritoDeLutaIntimida() {
        var p = new EspiritoDeLutaTrait();
        when(port.enemies()).thenReturn(List.of(foe));
        fire(p, TraitEvent.HP_THRESHOLD, "1/2");
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT, Query.Role.TARGET, foe, me, 1, null), "HIT")).isEqualTo(-1);
        fire(p, TraitEvent.HP_THRESHOLD, "1/8");
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT, Query.Role.TARGET, foe, me, 1, null), "HIT")).isEqualTo(-3);
        verify(port).willTest(eq(foe), eq(16), anyString());
    }
}
