package com.tatakai.manager.trait.dto;

import com.tatakai.manager.catalog.entity.TraitRarity;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitCounter;

import java.util.List;
import java.util.UUID;

/** Um traço da ficha como o front desenha, sem tela própria por traço. */
public record TraitView(UUID id, String traitKey, String name, TraitRarity rarity, Coverage coverage, String note,
                        List<TraitCounter> counters, List<TraitAction> actions) {}
