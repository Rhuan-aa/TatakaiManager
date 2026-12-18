package com.tatakai.manager.combat.service;

import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.combat.entity.AttackTarget;
import com.tatakai.manager.combat.entity.Encounter;
import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.combat.entity.EncounterStatus;
import com.tatakai.manager.combat.entity.PendingAttack;
import com.tatakai.manager.combat.exception.EncounterNotFoundException;
import com.tatakai.manager.combat.repository.*;
import com.tatakai.manager.combat.dto.response.CombatUpdateMessage;
import com.tatakai.manager.shared.exception.AccessDeniedException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Exclui um encontro inteiro (sem premiar ninguém): o Mestre descarta a luta sem precisar "Fechar luta". */
@Service
@Transactional
public class EncounterDeleteService {

    private final EncounterRepository encounters;
    private final EncounterParticipantRepository participants;
    private final CombatConditionRepository conditions;
    private final CombatCounterRepository counters;
    private final CombatEventRepository timeline;
    private final PendingAttackRepository attacks;
    private final AttackTargetRepository targets;
    private final CampaignMemberRepository members;
    private final CombatService combat;
    private final ApplicationEventPublisher publisher;

    public EncounterDeleteService(EncounterRepository encounters, EncounterParticipantRepository participants,
                                  CombatConditionRepository conditions, CombatCounterRepository counters,
                                  CombatEventRepository timeline, PendingAttackRepository attacks,
                                  AttackTargetRepository targets, CampaignMemberRepository members,
                                  CombatService combat, ApplicationEventPublisher publisher) {
        this.encounters = encounters;
        this.participants = participants;
        this.conditions = conditions;
        this.counters = counters;
        this.timeline = timeline;
        this.attacks = attacks;
        this.targets = targets;
        this.members = members;
        this.combat = combat;
        this.publisher = publisher;
    }

    public void delete(UUID encounterId, UUID userId) {
        Encounter e = encounters.findById(encounterId)
                .orElseThrow(() -> new EncounterNotFoundException("Encontro não encontrado"));
        if (!members.existsByCampaignIdAndUserIdAndRole(e.getCampaignId(), userId, Role.MASTER)) {
            throw new AccessDeniedException("Apenas o Mestre da campanha pode fazer isso");
        }
        // luta em andamento: encerra antes, para limpar Adrenalina, condições de combate e efeitos de Bomba
        if (e.getStatus() != EncounterStatus.ENDED) combat.end(encounterId, userId);
        List<EncounterParticipant> ps = participants.findByEncounterIdOrderByOrderIndex(encounterId);
        List<UUID> pids = ps.stream().map(EncounterParticipant::getId).toList();
        List<PendingAttack> as = attacks.findByEncounterIdOrderByCreatedAtDesc(encounterId);
        List<AttackTarget> ts = as.isEmpty() ? List.of()
                : targets.findByAttackIdIn(as.stream().map(PendingAttack::getId).toList());
        targets.deleteAll(ts);
        attacks.deleteAll(as);
        conditions.deleteAll(conditions.findByParticipantIdIn(pids));
        counters.deleteAll(counters.findByParticipantIdIn(pids));
        timeline.deleteAll(timeline.findByEncounterIdOrderByCreatedAtAsc(encounterId));
        participants.deleteAll(ps);
        encounters.delete(e);
        publisher.publishEvent(new CombatUpdateMessage(e.getCampaignId(), encounterId, "DELETE"));
    }
}
