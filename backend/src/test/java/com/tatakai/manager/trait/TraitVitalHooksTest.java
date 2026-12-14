package com.tatakai.manager.trait;

import com.tatakai.manager.combat.entity.ConditionExpiry;
import com.tatakai.manager.combat.entity.Encounter;
import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.combat.repository.CombatConditionRepository;
import com.tatakai.manager.combat.repository.CombatEventRepository;
import com.tatakai.manager.combat.repository.EncounterParticipantRepository;
import com.tatakai.manager.combat.service.VitalService;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Query;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.tatakai.manager.trait.FakeTraits.registry;
import static com.tatakai.manager.trait.FakeTraits.sheet;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TraitVitalHooksTest {

    @Test
    void condicaoBloqueadaPorTracoNaoEAplicada() {
        var participants = mock(EncounterParticipantRepository.class);
        var conditions = mock(CombatConditionRepository.class);
        var sheets = mock(CharacterSheetRepository.class);
        var traits = registry(new FakeTraits.Fake() {
            public String key() { return "T"; }
            public void modify(Query q, Contribution out) {
                if (q.kind() == Query.Kind.CONDITION_BLOCK && "X".equals(q.detail())) out.cancel("imune");
            }
        });
        CharacterSheet s = sheet("T");
        EncounterParticipant p = EncounterParticipant.builder().id(UUID.randomUUID()).sheetId(s.getId()).name("A").build();
        Encounter e = Encounter.builder().id(UUID.randomUUID()).build();
        when(sheets.findById(s.getId())).thenReturn(Optional.of(s));
        when(participants.findByEncounterIdOrderByOrderIndex(e.getId())).thenReturn(List.of(p));
        var vital = new VitalService(participants, conditions, mock(CombatEventRepository.class),
                mock(com.tatakai.manager.sheet.service.SheetActivityLogService.class),
                mock(com.tatakai.manager.roll.service.RollService.class),
                new com.tatakai.manager.catalog.service.ConditionCatalog(),
                mock(com.tatakai.manager.roll.service.RollProfileService.class), traits, sheets);

        vital.addCondition(e, p, "X", ConditionExpiry.MANUAL, null, null);

        verify(conditions, never()).save(any());
    }
}
