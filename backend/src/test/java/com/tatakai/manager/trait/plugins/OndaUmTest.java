package com.tatakai.manager.trait.plugins;

import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.combat.entity.ReactionType;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Actor;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.trait.plugin.TraitPlugin;
import com.tatakai.manager.trait.plugins.common.*;
import com.tatakai.manager.trait.plugins.divine.FisicoPerfeitoTrait;
import com.tatakai.manager.trait.plugins.epic.*;
import com.tatakai.manager.trait.plugins.legendary.*;
import com.tatakai.manager.trait.plugins.rare.*;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;

class OndaUmTest {

    private static TraitMods mods(TraitPlugin... ps) {
        TraitMods.Builder b = new TraitMods.Builder();
        for (TraitPlugin p : ps) p.mods(b, CharacterSheet.builder().build());
        return b.build();
    }

    private static Contribution ask(TraitPlugin p, Query.Kind kind, CharacterSheet s, int adrenaline,
                                    UnaryOperator<Query.QueryBuilder> more) {
        Actor a = new Actor(EncounterParticipant.builder().adrenaline(adrenaline).build(), s, Set.of());
        Contribution out = new Contribution();
        p.modify(more.apply(Query.of(kind, a, null).role(Query.Role.SELF)).build(), out);
        return out;
    }

    private static Contribution ask(TraitPlugin p, Query.Kind kind, UnaryOperator<Query.QueryBuilder> more) {
        return ask(p, kind, CharacterSheet.builder().build(), 0, more);
    }

    private static int sum(Contribution c, String category) {
        return c.parts(category).stream().mapToInt(x -> x.value()).sum();
    }

    @Test
    void modsComuns() {
        assertThat(mods(new AltaEstaminaTrait()).breatheBonusSp()).isEqualTo(2);
        assertThat(mods(new ResistenciaCorporalTrait()).physicalBandShift()).isEqualTo(1);
        assertThat(mods(new ResistenciaMentalTrait()).mentalBandShift()).isEqualTo(1);
        assertThat(mods(new SonoProfundoTrait()).extraFatigueRecovery()).isEqualTo(1);
        assertThat(mods(new VelocidadeElevadaTrait()).moveMeters()).isEqualTo(1.5);
    }

    @Test
    void modsRaros() {
        assertThat(mods(new AmbidestroTrait()).ambidextrous()).isTrue();
        assertThat(mods(new CriatividadeTrait()).forgeCostFactor()).isEqualTo(2);
        assertThat(mods(new FolegoSuperiorTrait()).techniqueSpDiscount()).isEqualTo(1);
        assertThat(mods(new ForcaAnormalTrait()).carryFactor()).isEqualTo(2);
        assertThat(mods(new ForcaAnormalTrait()).ignoresHeavy()).isTrue();
        assertThat(mods(new PassoLeveTrait()).moveMeters()).isEqualTo(1.5);
        assertThat(mods(new RecuperacaoRapidaTrait()).restDieSteps()).isEqualTo(1);
        assertThat(mods(new ResistenciaAFomeTrait()).restQualitySteps()).isEqualTo(1);
    }

    @Test
    void modsAltos() {
        assertThat(mods(new DuploEstiloTrait(), new TriploEstiloTrait()).techniqueSlotsBonus()).isEqualTo(2);
        TraitMods g = mods(new GigantismoTrait());
        assertThat(g.carryFactor()).isEqualTo(2);
        assertThat(g.weightModBonus()).isEqualTo(1);
        assertThat(g.moveMeters()).isEqualTo(-1.5);
        assertThat(mods(new NanismoTrait()).carryFactor()).isEqualTo(0.5);
        assertThat(mods(new DecisivoTrait()).paPerTurn()).isEqualTo(1);
        assertThat(mods(new RegeneracaoSobreHumanaTrait()).restFullHp()).isTrue();
        assertThat(mods(new BiologiaSuperAvancadaTrait()).mutationsBonus()).isEqualTo(2);
        CharacterSheet s = CharacterSheet.builder().intl(14).build();
        TraitMods.Builder b = new TraitMods.Builder();
        new GenioPerfeitoTrait().mods(b, s);
        assertThat(b.build().notebookSlotsBonus())
                .isEqualTo(com.tatakai.manager.sheet.service.rules.SheetRules.mod(14));
        assertThat(b.build().forgeSlots()).isEqualTo(2);
    }

    @Test
    void fisicoPerfeito() {
        FisicoPerfeitoTrait f = new FisicoPerfeitoTrait();
        assertThat(f.grants()).hasSize(31);
        TraitMods m = mods(f);
        assertThat(m.noLimiter()).containsExactlyInAnyOrder("STR", "DEX", "CON", "HP", "SP");
        assertThat(m.restTreated()).isTrue();
        assertThat(m.noAdrenaline()).isTrue();
    }

    @Test
    void iniciativaEscapeEVontade() {
        Contribution i = ask(new ArrancadaExplosivaTrait(), Query.Kind.INITIATIVE, q -> q);
        assertThat(sum(i, "HIT")).isEqualTo(2);
        assertThat(i.flags()).contains("TRAINED");
        for (String held : new String[]{"AGARRADO", "IMOBILIZADO"}) {
            assertThat(sum(ask(new ElasticidadeMedianaTrait(), Query.Kind.ESCAPE, q -> q.detail(held)), "HIT")).isEqualTo(2);
        }
        assertThat(ask(new ForcaDeVontadeTrait(), Query.Kind.WILL, q -> q).advantage()).isEqualTo(1);
        Contribution m = ask(new MentalmenteEstavelTrait(), Query.Kind.WILL, q -> q);
        assertThat(m.advantage()).isEqualTo(1);
        assertThat(sum(m, "HIT")).isEqualTo(2);
        assertThat(sum(ask(new MentalmenteEstavelTrait(), Query.Kind.ATTRIBUTE_TEST, q -> q.attribute(Attribute.MEN)), "HIT"))
                .isEqualTo(2);
        assertThat(sum(ask(new AdrenalinaExplosivaTrait(), Query.Kind.ADRENALINE_GAIN, q -> q), "ADRENALINE")).isEqualTo(1);
    }

    @Test
    void resistirReagirEDano() {
        for (String label : new String[]{"Derrubar", "Empurrar", "Quebrar Base"}) {
            assertThat(sum(ask(new PesFirmesTrait(), Query.Kind.RESIST_EFFECT, q -> q.detail(label)), "HIT")).isEqualTo(2);
        }
        assertThat(sum(ask(new PesFirmesTrait(), Query.Kind.RESIST_EFFECT, q -> q.detail("Atordoar")), "HIT")).isZero();
        assertThat(ask(new EquilibrioSuperiorTrait(), Query.Kind.RESIST_EFFECT, q -> q.detail("Derrubar")).advantage()).isEqualTo(1);
        assertThat(ask(new EquilibrioSuperiorTrait(), Query.Kind.WILL, q -> q.detail("PQ 0")).advantage()).isEqualTo(1);
        Contribution calm = ask(new InstintoSelvagemTrait(), Query.Kind.REACTION, q -> q.reaction(ReactionType.DODGE));
        assertThat(sum(calm, "HIT")).isEqualTo(1);
        assertThat(calm.advantage()).isZero();
        assertThat(ask(new InstintoSelvagemTrait(), Query.Kind.REACTION, CharacterSheet.builder().build(), 10,
                q -> q.reaction(ReactionType.DODGE)).advantage()).isEqualTo(1);
        assertThat(ask(new ReflexosDeAutodefesaTrait(), Query.Kind.REACTION, q -> q.reaction(ReactionType.COUNTER)).advantage())
                .isEqualTo(1);
        assertThat(ask(new OssagemTrait(), Query.Kind.INCOMING_DAMAGE, q -> q.damageType("BLUNT")).reduction()).isEqualTo(1);
        assertThat(ask(new OssagemTrait(), Query.Kind.INCOMING_DAMAGE, q -> q.damageType("SLASH")).reduction()).isZero();
    }

    @Test
    void espiritoDeLutaPorFaixaDeHp() {
        int[][] cases = {{80, 0}, {75, 1}, {50, 2}, {25, 4}, {12, 6}};
        for (int[] c : cases) {
            CharacterSheet s = CharacterSheet.builder().hpMax(100).currentHp(c[0]).build();
            assertThat(sum(ask(new EspiritoDeLutaTrait(), Query.Kind.ATTACK_DAMAGE, s, 0, q -> q), "DAMAGE"))
                    .as("HP " + c[0]).isEqualTo(c[1]);
        }
    }
}
