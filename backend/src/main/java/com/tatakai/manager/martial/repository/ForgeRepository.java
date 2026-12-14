package com.tatakai.manager.martial.repository;

import com.tatakai.manager.martial.entity.Forge;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ForgeRepository extends JpaRepository<Forge, UUID> {
    List<Forge> findBySheetIdAndCompletedAtIsNullOrderByStartedAt(UUID sheetId);
}
