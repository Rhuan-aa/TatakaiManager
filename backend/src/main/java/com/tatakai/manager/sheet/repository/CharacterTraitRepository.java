package com.tatakai.manager.sheet.repository;

import com.tatakai.manager.sheet.entity.CharacterTrait;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CharacterTraitRepository extends JpaRepository<CharacterTrait, UUID> {
    List<CharacterTrait> findByTraitKeyIsNull();
}
