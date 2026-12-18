package com.tatakai.manager.combat;

import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.combat.entity.Encounter;
import com.tatakai.manager.combat.entity.EncounterStatus;
import com.tatakai.manager.combat.repository.*;
import com.tatakai.manager.combat.service.CombatService;
import com.tatakai.manager.combat.service.EncounterDeleteService;
import com.tatakai.manager.shared.exception.AccessDeniedException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EncounterDeleteServiceTest {

    @Mock EncounterRepository encounters;
    @Mock EncounterParticipantRepository participants;
    @Mock CombatConditionRepository conditions;
    @Mock CombatCounterRepository counters;
    @Mock CombatEventRepository timeline;
    @Mock PendingAttackRepository attacks;
    @Mock AttackTargetRepository targets;
    @Mock CampaignMemberRepository members;
    @Mock CombatService combat;
    @Mock ApplicationEventPublisher publisher;

    private EncounterDeleteService service() {
        return new EncounterDeleteService(encounters, participants, conditions, counters, timeline, attacks, targets,
                members, combat, publisher);
    }

    @Test
    @DisplayName("Excluir luta: só o Mestre (403); encerrada some sem premiar ninguém; em andamento é encerrada antes")
    void delete() {
        UUID cid = UUID.randomUUID(), uid = UUID.randomUUID();
        Encounter ended = Encounter.builder().id(UUID.randomUUID()).campaignId(cid).status(EncounterStatus.ENDED).build();
        Encounter live = Encounter.builder().id(UUID.randomUUID()).campaignId(cid).status(EncounterStatus.ACTIVE).build();
        when(encounters.findById(ended.getId())).thenReturn(Optional.of(ended));
        when(encounters.findById(live.getId())).thenReturn(Optional.of(live));
        when(members.existsByCampaignIdAndUserIdAndRole(cid, uid, Role.MASTER)).thenReturn(false, true, true);
        when(participants.findByEncounterIdOrderByOrderIndex(any())).thenReturn(List.of());
        when(attacks.findByEncounterIdOrderByCreatedAtDesc(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service().delete(ended.getId(), uid)).isInstanceOf(AccessDeniedException.class);
        verify(encounters, never()).delete(any());

        service().delete(ended.getId(), uid);
        verify(encounters).delete(ended);
        verify(combat, never()).end(any(), any());

        service().delete(live.getId(), uid);
        verify(combat).end(live.getId(), uid);
        verify(encounters).delete(live);
    }
}
