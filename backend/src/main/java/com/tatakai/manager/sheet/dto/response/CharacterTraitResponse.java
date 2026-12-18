package com.tatakai.manager.sheet.dto.response;

import com.tatakai.manager.catalog.entity.TraitAcquisition;
import com.tatakai.manager.catalog.entity.TraitCategory;
import com.tatakai.manager.catalog.entity.TraitRarity;

import java.util.UUID;

public record CharacterTraitResponse(
        UUID id, UUID traitId, int traitVersion, String name, TraitRarity rarity, TraitCategory category,
        String description, TraitAcquisition acquiredIn, boolean gainsApplied,
        com.tatakai.manager.build.entity.BuildGains buildGains,  // só quando gainsApplied
        String traitKey,
        com.tatakai.manager.trait.plugin.Coverage coverage, String note,
        java.util.List<com.tatakai.manager.trait.plugin.TraitCounter> counters,
        java.util.List<com.tatakai.manager.trait.plugin.TraitAction> actions,
        String kind
) {}
