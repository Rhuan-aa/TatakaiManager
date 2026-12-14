package com.tatakai.manager.trait;

import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Actor;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.service.TraitRegistry;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static com.tatakai.manager.trait.FakeTraits.plain;
import static com.tatakai.manager.trait.FakeTraits.registry;
import static com.tatakai.manager.trait.FakeTraits.sheet;
import static org.assertj.core.api.Assertions.assertThat;

class TraitActionLookupTest {

    @Test
    void custoVemDoPluginEBotaoConcedidoResolveAChave() {
        TraitRegistry r = registry(plain("G", "A"), new FakeTraits.Fake() {
            public String key() { return "A"; }
            public List<TraitAction> actions(ActionCtx c) {
                return List.of(TraitAction.button("X", "Usar").cost(1, 2));
            }
        });
        CharacterSheet s = sheet("G");
        ActionCtx ctx = ActionCtx.of(new Actor(null, s, Set.of()), true, false, 1);
        var found = r.action(ctx, "G", "A/X").orElseThrow();
        assertThat(found.getKey()).isEqualTo("A");
        assertThat(found.getValue().pa()).isEqualTo(1);
        assertThat(found.getValue().sp()).isEqualTo(2);
        assertThat(r.action(ctx, "G", "NADA")).isEmpty();
        assertThat(r.action(ctx, "A", "NADA")).isEmpty();
    }
}
