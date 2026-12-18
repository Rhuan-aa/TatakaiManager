package com.tatakai.manager.progression.repository;

import com.tatakai.manager.progression.entity.TrainingEntry;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TrainingEntryRepository extends JpaRepository<TrainingEntry, UUID> {
    List<TrainingEntry> findBySheetIdOrderByCreatedAt(UUID sheetId);

    List<TrainingEntry> findBySheetIdAndTimeSkipId(UUID sheetId, UUID timeSkipId);

    List<TrainingEntry> findBySheetIdAndTechniqueIdAndStatus(UUID sheetId, UUID techniqueId,
                                                             com.tatakai.manager.progression.entity.TrainingEntryStatus status);

    List<TrainingEntry> findBySheetIdAndCharacterArtIdAndStatus(UUID sheetId, UUID characterArtId,
                                                                com.tatakai.manager.progression.entity.TrainingEntryStatus status);

    long countBySheetIdAndTarget(UUID sheetId, String target);
}
