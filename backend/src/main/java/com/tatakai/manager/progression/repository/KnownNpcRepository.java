package com.tatakai.manager.progression.repository;

import com.tatakai.manager.progression.entity.KnownNpc;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface KnownNpcRepository extends JpaRepository<KnownNpc, UUID> {
    List<KnownNpc> findBySheetIdOrderByCreatedAt(UUID sheetId);

    boolean existsBySheetIdAndNpcId(UUID sheetId, UUID npcId);
}
