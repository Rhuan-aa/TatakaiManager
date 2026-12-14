package com.tatakai.manager.trait.plugins;

import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.combat.entity.ReactionType;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.*;
import com.tatakai.manager.trait.plugins.epic.*;
import com.tatakai.manager.trait.plugins.legendary.BiologiaVampiricaTrait;
import com.tatakai.manager.trait.plugins.rare.*;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OndaDoisDefesaTest {

    private static CharacterSheet sheet() {
        return CharacterSheet.builder().str(60).dex(40).con(60).intl(40).cha(40).men(60).hpMax(100).currentHp(100)
                .spMax(40).currentSp(40).heightM(1.50).build();
    }

    private final CharacterSheet s = sheet();
    private final Actor me = new Actor(EncounterParticipant.builder().id(UUID.randomUUID()).build(), s,
            Set.of("VULNERAVEL", "AGARRADO"));
    private final Actor foe = new Actor(EncounterParticipant.builder().id(UUID.randomUUID()).team(2).build(),
            sheet(), Set.of("AGARRADO"));
    private final TraitPort port = Mockito.mock(TraitPort.class);
    private final TraitState combat = TraitState.detached();

    private void fire(TraitPlugin p, TraitEvent ev, String detail) {
        EventCtx c = new EventCtx(me, foe, 1, detail, 0, port);
        c.scope(combat, TraitState.detached());
        p.on(ev, c);
    }

    private Contribution ask(TraitPlugin p, Query.Kind kind, UnaryOperator<Query.QueryBuilder> more) {
        Contribution out = new Contribution();
        p.modify(more.apply(Query.of(kind, me, foe).owner(me).role(Query.Role.SELF).round(1).combat(combat)).build(), out);
        return out;
    }

    private static int sum(Contribution c, String cat) {
        return c.parts(cat).stream().mapToInt(x -> x.value()).sum();
    }

    private UseCtx use(Actor target, String option) {
        return new UseCtx(me, target, option, 0, combat, TraitState.detached(), port);
    }

    private ActionCtx ctx() {
        return new ActionCtx(me, combat, TraitState.detached(), true, false, 1);
    }

    @Test
    void ossagemDevolveDano() {
        var p = new OssagemTrait();
        fire(p, TraitEvent.DEFEND_SUCCESS, "ARMA");
        verifyNoInteractions(port);
        fire(p, TraitEvent.DEFEND_SUCCESS, "SOCO");
        verify(port).hp(eq(foe), intThat(v -> v < 0));
    }

    @Test
    void mandibulaDeFerro() {
        var p = new MandibulaDeFerroTrait();
        UnaryOperator<Query.QueryBuilder> chin = q -> q.detail("PQ:queixo");
        assertThat(ask(p, Query.Kind.INCOMING_DAMAGE, chin).reduction()).isEqualTo(1);
        assertThat(ask(p, Query.Kind.INCOMING_DAMAGE, chin).reduction()).isZero();
        assertThat(ask(p, Query.Kind.INCOMING_DAMAGE, q -> q.detail("PQ:joelho").round(2)).reduction()).isZero();
    }

    @Test
    void menteCompartimentada() {
        var p = new MenteCompartimentadaTrait();
        var a = p.actions(ctx()).getFirst();
        assertThat(a.options()).extracting(TraitAction.Option::id).containsExactly("VULNERAVEL");
        p.use("GUARDAR", use(null, "VULNERAVEL"));
        verify(port).removeCondition(me, "VULNERAVEL");
        assertThat(ask(p, Query.Kind.CONDITION_BLOCK, q -> q.detail("VULNERAVEL")).cancelled()).isTrue();
        fire(p, TraitEvent.COMBAT_END, null);
        verify(port).mentalFatigue(2);
        s.setMentalFatigue(100);
        assertThat(p.actions(ctx()).getFirst().available()).isFalse();
    }

    @Test
    void agarraoSupremo() {
        var p = new AgarraoSupremoTrait();
        assertThat(ask(p, Query.Kind.ESCAPE, q -> q.role(Query.Role.TARGET)).flags()).anyMatch(f -> f.startsWith("PRE_TEST_STR_"));
        when(port.roll(eq("1d6"), anyString())).thenReturn(4);
        p.use("ESPREMER", use(foe, null));
        verify(port).hp(eq(foe), intThat(v -> v < -4));
        assertThatThrownBy(() -> p.use("ESPREMER", use(new Actor(null, sheet(), Set.of()), null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deslocamento() {
        var p = new DeslocamentoAutoControladoTrait();
        var a = p.actions(ctx()).getFirst();
        assertThat(a.sp()).isEqualTo(2);
        assertThat(a.pa()).isZero();
        p.use("DESMONTAR", use(null, null));
        verify(port).removeCondition(me, "AGARRADO");
    }

    @Test
    void elasticidadeResistenciaPeleVisao() {
        assertThat(ask(new ElasticidadeSuperiorTrait(), Query.Kind.RESIST_EFFECT, q -> q.detail("Chave de braço")).advantage())
                .isEqualTo(1);
        assertThat(ask(new ResistenciaAmbientalTrait(), Query.Kind.INCOMING_DAMAGE, q -> q.damageType("ENV")).damageFactor())
                .isEqualTo(0.5);
        var pele = new PeleEspessaTrait();
        assertThat(ask(pele, Query.Kind.INCOMING_DAMAGE, q -> q.damageType("SLASH")).reduction()).isGreaterThan(3);
        assertThat(ask(pele, Query.Kind.OPENS_WOUND, q -> q.damageType("PIERCE").raw(3)).cancelled()).isTrue();
        assertThat(ask(pele, Query.Kind.OPENS_WOUND, q -> q.damageType("PIERCE").raw(3).critical(true)).cancelled()).isFalse();
        assertThat(ask(pele, Query.Kind.OPENS_WOUND, q -> q.damageType("PIERCE").raw(99)).cancelled()).isFalse();
        var visao = new VisaoPerifericaTrait();
        Actor hidden = new Actor(foe.participant(), foe.sheet(), Set.of("FURTIVO"));
        assertThat(ask(visao, Query.Kind.ATTACK_HIT, q -> q.self(hidden).role(Query.Role.TARGET)).advantage()).isEqualTo(-1);
        assertThat(ask(visao, Query.Kind.REACTION, q -> q.other(hidden)).advantage()).isEqualTo(1);
    }

    @Test
    void morfologiaEsguia() {
        var p = new MorfologiaEsguiaTrait();
        assertThat(ask(p, Query.Kind.INCOMING_DAMAGE, q -> q.reaction(ReactionType.DODGE).margin(3)).damageFactor()).isEqualTo(0.5);
        assertThat(ask(p, Query.Kind.INCOMING_DAMAGE, q -> q.reaction(ReactionType.DODGE).margin(7)).damageFactor()).isEqualTo(0.75);
        assertThat(ask(p, Query.Kind.INCOMING_DAMAGE, q -> q.reaction(ReactionType.DODGE).margin(8)).damageFactor()).isEqualTo(1.0);
        assertThat(ask(p, Query.Kind.INCOMING_DAMAGE, q -> q).damageFactor()).isEqualTo(1.0);
    }

    @Test
    void extensaoENanismo() {
        assertThat(ask(new ExtensaoDoCorpoTrait(), Query.Kind.SP_COST, q -> q.armed(true)).spDelta()).isEqualTo(-2);
        assertThat(ask(new ExtensaoDoCorpoTrait(), Query.Kind.SP_COST, q -> q).spDelta()).isZero();
        Actor tall = new Actor(null, CharacterSheet.builder().heightM(1.90).build(), Set.of());
        assertThat(sum(ask(new NanismoTrait(), Query.Kind.REACTION, q -> q.other(tall).reaction(ReactionType.DODGE)), "HIT"))
                .isEqualTo(2);
    }

    @Test
    void biologiaVampirica() {
        var p = new BiologiaVampiricaTrait();
        assertThatThrownBy(() -> p.use("BEBER", use(foe, "HP"))).isInstanceOf(IllegalArgumentException.class);
        foe.sheet().setOpenWounds(1);
        when(port.roll(eq("1d8"), anyString())).thenReturn(5);
        p.use("BEBER", use(foe, "HP"));
        verify(port).hp(eq(me), intThat(v -> v > 5));
        for (int i = 0; i < 9; i++) p.use("BEBER", use(foe, "FOR"));
        assertThat(sum(ask(p, Query.Kind.ATTACK_DAMAGE, q -> q.attribute(Attribute.STR)), "DAMAGE")).isPositive();
        assertThat(p.counters(ctx()).getFirst().value()).isEqualTo(10);
        reset(port);
        fire(p, TraitEvent.WOUND_OPENED, null);
        fire(p, TraitEvent.WOUND_OPENED, null);
        verify(port, times(1)).hp(me, 2);
    }

    @Test
    void memoriaMuscular() {
        var p = new MemoriaMuscularProfundaTrait();
        UnaryOperator<Query.QueryBuilder> soco = q -> q.basic(com.tatakai.manager.combat.entity.BasicAttack.SOCO);
        for (int i = 0; i < 4; i++) fire(p, TraitEvent.HIT, "SOCO");
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT, soco), "HIT")).isEqualTo(3);
        assertThat(ask(p, Query.Kind.SP_COST, soco).spDelta()).isEqualTo(-2);
        assertThat(sum(ask(p, Query.Kind.ATTACK_DAMAGE, soco), "DAMAGE")).isEqualTo(2);
        fire(p, TraitEvent.MISS, "SOCO");
        assertThat(sum(ask(p, Query.Kind.ATTACK_HIT, soco), "HIT")).isEqualTo(2);
        assertThat(sum(ask(p, Query.Kind.ATTACK_DAMAGE, soco), "DAMAGE")).isZero();
    }
}
