package com.tatakai.manager.trait;

import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Actor;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.trait.plugin.TraitPlugin;
import com.tatakai.manager.trait.service.TraitRegistry;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.tatakai.manager.trait.FakeTraits.plain;
import static com.tatakai.manager.trait.FakeTraits.registry;
import static com.tatakai.manager.trait.FakeTraits.sheet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TraitRegistryTest {

    private static Actor actor(int team, String... keys) {
        EncounterParticipant p = EncounterParticipant.builder().id(UUID.randomUUID()).team(team).build();
        return new Actor(p, sheet(keys), Set.of());
    }

    @Test
    void concessaoTemporariaValeAteRodada() {
        TraitRegistry reg = registry(plain("DNA"), plain("GARRAS"));
        Actor a = actor(1, "DNA");
        a.participant().setTraitState(new java.util.HashMap<>(java.util.Map.of("DNA.GRANT.GARRAS", 2)));
        assertThat(reg.of(a.sheet(), a.participant())).extracting(TraitPlugin::key).containsExactly("DNA", "GARRAS");
        reg.expireGrants(a.participant(), 1);
        assertThat(reg.of(a.sheet(), a.participant())).hasSize(2);
        reg.expireGrants(a.participant(), 2);
        assertThat(reg.of(a.sheet(), a.participant())).extracting(TraitPlugin::key).containsExactly("DNA");
    }

    @Test
    void chaveDuplicadaFalhaNoBoot() {
        assertThatThrownBy(() -> registry(plain("A"), plain("A"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void ofUneGrantsSemRepetirEmOrdemDeChave() {
        TraitRegistry r = registry(plain("B", "A", "C"), plain("C"), plain("A"));
        assertThat(r.of(sheet("B", "A"))).extracting(TraitPlugin::key).containsExactly("A", "B", "C");
    }

    @Test
    void fichaSemChaveNaoTemPlugin() {
        CharacterSheet s = sheet((String) null);
        assertThat(registry(plain("A")).of(s)).isEmpty();
    }

    @Test
    void modsSomaEUsaMaximoNosEspacos() {
        TraitPlugin a = new FakeTraits.Fake() {
            public String key() { return "A"; }
            public void mods(TraitMods.Builder m, CharacterSheet s) { m.carryFactor(2).techniqueSlotsBonus(1).paPerTurn(1); }
        };
        TraitPlugin b = new FakeTraits.Fake() {
            public String key() { return "B"; }
            public void mods(TraitMods.Builder m, CharacterSheet s) { m.carryFactor(0.5).techniqueSlotsBonus(2).paPerTurn(1); }
        };
        TraitMods mods = registry(a, b).mods(sheet("A", "B"));
        assertThat(mods.carryFactor()).isEqualTo(1.0);
        assertThat(mods.techniqueSlotsBonus()).isEqualTo(2);
        assertThat(mods.paPerTurn()).isEqualTo(2);
        assertThat(TraitMods.NONE.forgeCostFactor()).isEqualTo(3);
    }

    /** Escreve uma parcela com o papel que recebeu. */
    private static TraitPlugin roleEcho(String key) {
        return new FakeTraits.Fake() {
            public String key() { return key; }
            public void modify(Query q, Contribution out) { out.part(q.role().name(), 1); }
        };
    }

    @Test
    void modifyPassaPapelCerto() {
        TraitRegistry r = registry(roleEcho("A"));
        Actor self = actor(1, "A"), target = actor(2, "A"), friend = actor(1, "A"), foe = actor(2, "A");
        Contribution c = r.modify(Query.of(Query.Kind.ATTACK_HIT, self, target).build(),
                List.of(self, target, friend, foe));
        for (String role : List.of("SELF", "TARGET", "ALLY", "ENEMY")) {
            assertThat(c.parts(role)).hasSize(1);
        }
        assertThat(c.parts("SELF").get(0).source()).isEqualTo("Traço: Traço A");
    }

    @Test
    void pluginComErroNaoDerrubaConsulta() {
        TraitPlugin broken = new FakeTraits.Fake() {
            public String key() { return "B"; }
            public void modify(Query q, Contribution out) {
                out.part("HIT", 99);
                throw new IllegalStateException("boom");
            }
        };
        Contribution c = registry(roleEcho("A"), broken)
                .modify(Query.of(Query.Kind.ATTACK_HIT, actor(1, "A", "B"), null).build(), List.of());
        assertThat(c.parts("SELF")).hasSize(1);
        assertThat(c.parts("HIT")).isEmpty();
    }

    private static TraitPlugin once() {
        return new FakeTraits.Fake() {
            public String key() { return "A"; }
            public List<TraitAction> actions(ActionCtx c) {
                return List.of(TraitAction.button("X", "Usar").uses(1, TraitAction.Per.COMBAT));
            }
        };
    }

    @Test
    void usoEsgotadoFicaIndisponivel() {
        TraitRegistry r = registry(once());
        Actor a = actor(1, "A");
        ActionCtx ctx = ActionCtx.of(a, true, false, 1);
        assertThat(r.actions(ctx, "A").get(0).usesLeft()).isEqualTo(1);

        r.use(ctx, "A", "X", null, null, 0, null);

        TraitAction after = r.actions(ctx, "A").get(0);
        assertThat(after.available()).isFalse();
        assertThat(after.usesLeft()).isZero();
        assertThatThrownBy(() -> r.use(ctx, "A", "X", null, null, 0, null)).isInstanceOf(IllegalArgumentException.class);

        r.resetUses(a, TraitAction.Per.COMBAT);
        assertThat(r.actions(ctx, "A").get(0).available()).isTrue();
    }

    @Test
    void usoValidaOpcaoEQuantidade() {
        TraitRegistry r = registry(once());
        ActionCtx ctx = ActionCtx.of(actor(1, "A"), true, false, 1);
        assertThatThrownBy(() -> r.use(ctx, "A", "X", null, null, 3, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> r.use(ctx, "A", "NAO_EXISTE", null, null, 0, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static TraitPlugin withButton(String key) {
        return new FakeTraits.Fake() {
            public String key() { return key; }
            public List<TraitAction> actions(ActionCtx c) { return List.of(TraitAction.button("X", "Usar")); }
        };
    }

    @Test
    void viewsTrazCoberturaESoMostraBotoesAoPrivilegiado() {
        TraitRegistry r = registry(withButton("A"));
        Actor a = actor(1, "A");
        FakeTraits.give(a.sheet(), null);
        var views = r.views(a, true, true, 1);
        assertThat(views.get(0).coverage()).isEqualTo(Coverage.AUTO);
        assertThat(views.get(0).note()).isEqualTo("nota A");
        assertThat(views.get(0).actions()).extracting(TraitAction::id).containsExactly("X");
        assertThat(views.get(1).coverage()).isEqualTo(Coverage.TEXT);
        assertThat(views.get(1).actions()).isEmpty();
        assertThat(r.views(a, true, false, 1).get(0).actions()).isEmpty();
    }

    @Test
    void botaoDeTracoConcedidoUsaPeloTracoQueConcede() {
        TraitRegistry r = registry(plain("G", "A"), withButton("A"), plain("Z"));
        Actor a = actor(1, "G", "Z");
        assertThat(r.views(a, true, true, 1).get(0).actions()).extracting(TraitAction::id).containsExactly("A/X");
        ActionCtx ctx = ActionCtx.of(a, true, false, 1);
        assertThat(r.use(ctx, "G", "A/X", null, null, 0, null).id()).isEqualTo("X");
        assertThatThrownBy(() -> r.use(ctx, "Z", "A/X", null, null, 0, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
