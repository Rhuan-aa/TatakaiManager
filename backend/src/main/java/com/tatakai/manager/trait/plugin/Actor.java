package com.tatakai.manager.trait.plugin;

import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.sheet.entity.CharacterSheet;

import java.util.Set;
import java.util.UUID;

/** Quem age ou sofre; participant é null fora de combate. */
public record Actor(EncounterParticipant participant, CharacterSheet sheet, Set<String> conditions) {
    public Actor {
        conditions = conditions == null ? Set.of() : conditions;
    }
    public Integer team() {
        return participant == null ? null : participant.getTeam();
    }
    public int adrenaline() {
        return participant == null ? 0 : participant.getAdrenaline();
    }
    public UUID id() {
        return participant != null ? participant.getId() : sheet == null ? null : sheet.getId();
    }
}
