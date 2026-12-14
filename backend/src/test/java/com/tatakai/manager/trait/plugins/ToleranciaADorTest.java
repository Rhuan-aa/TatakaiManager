package com.tatakai.manager.trait.plugins;

import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.trait.plugin.*;
import com.tatakai.manager.trait.plugins.common.ToleranciaADorTrait;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ToleranciaADorTest {
    private final Actor me = new Actor(EncounterParticipant.builder().id(UUID.randomUUID()).build(),
            CharacterSheet.builder().build(), Set.of());

    private Contribution ask(String detail) {
        Contribution out = new Contribution();
        new ToleranciaADorTrait().modify(Query.of(Query.Kind.RESIST_EFFECT, me, null).owner(me)
                .role(Query.Role.SELF).detail(detail).build(), out);
        return out;
    }

    @Test
    void cancelaSoOEfeitoDosGenitais() {
        assertThat(ask("Genitais").cancelled()).isTrue();
        assertThat(ask("Derrubar").cancelled()).isFalse();
    }
}
