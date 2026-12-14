package com.tatakai.manager.trait;

import com.tatakai.manager.combat.entity.Encounter;
import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.combat.repository.CombatConditionRepository;
import com.tatakai.manager.combat.repository.CombatEventRepository;
import com.tatakai.manager.combat.repository.EncounterParticipantRepository;
import com.tatakai.manager.combat.service.VitalService;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitEvent;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.tatakai.manager.trait.FakeTraits.registry;
import static com.tatakai.manager.trait.FakeTraits.sheet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class TraitEventHooksTest {

    private final List<String> seen = new ArrayList<>();
    private final CharacterSheet s = sheet("T");
    private final EncounterParticipant p = EncounterParticipant.builder().id(UUID.randomUUID()).name("A").build();
    private final Encounter e = Encounter.builder().id(UUID.randomUUID()).build();

    private VitalService vital() {
        var traits = registry(new FakeTraits.Fake() {
            public String key() { return "T"; }
            public void on(TraitEvent ev, EventCtx c) {
                seen.add(ev + (c.detail() == null ? "" : " " + c.detail()));
                c.combat().add("N", 1);
            }
        });
        return new VitalService(mock(EncounterParticipantRepository.class), mock(CombatConditionRepository.class),
                mock(CombatEventRepository.class), mock(com.tatakai.manager.sheet.service.SheetActivityLogService.class),
                mock(com.tatakai.manager.roll.service.RollService.class),
                new com.tatakai.manager.catalog.service.ConditionCatalog(),
                mock(com.tatakai.manager.roll.service.RollProfileService.class), traits,
                mock(CharacterSheetRepository.class));
    }

    @Test
    void hpThresholdPorPatamarCruzado() {
        s.setHpMax(100);
        s.setCurrentHp(60);
        vital().applyHp(e, p, s, -40, VitalService.Ctx.of(null, null, "x"));
        assertThat(seen).containsExactly("HP_THRESHOLD 1/2", "HP_THRESHOLD 1/4");
    }

    @Test
    void estadoPersisteComNovoMapa() {
        var vital = vital();
        vital.traitEvent(e, TraitEvent.COMBAT_START, p, s, null, null, null, 0, null);
        var first = p.getTraitState();
        vital.traitEvent(e, TraitEvent.TURN_START, p, s, null, null, null, 0, null);
        assertThat(first).isNotNull();
        assertThat(p.getTraitState()).isNotSameAs(first).isNotEqualTo(first);
    }
}
