package com.tatakai.manager.npc.repository;

import com.tatakai.manager.npc.entity.NpcAffinity;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NpcAffinityRepository extends JpaRepository<NpcAffinity, UUID> {
    List<NpcAffinity> findByCampaignId(UUID campaignId);

    Optional<NpcAffinity> findByCampaignIdAndUserIdAndNpcId(UUID campaignId, UUID userId, UUID npcId);
}
