package com.tatakai.manager.progression.repository;

import com.tatakai.manager.progression.entity.TraitTraining;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TraitTrainingRepository extends JpaRepository<TraitTraining, UUID> {
    List<TraitTraining> findBySheetIdOrderByCreatedAt(UUID sheetId);

    Optional<TraitTraining> findBySheetIdAndCharacterTraitId(UUID sheetId, UUID characterTraitId);

    Optional<TraitTraining> findBySheetIdAndNameIgnoreCase(UUID sheetId, String name);
}
