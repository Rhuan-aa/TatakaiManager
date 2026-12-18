package com.tatakai.manager.progression.dto.response;

import com.tatakai.manager.catalog.entity.TraitRarity;

import java.util.UUID;

/** `cost` nulo = raridade máxima (não evolui por treino); `ready` = pontos completos, falta o Requisito. */
public record TraitTrainingResponse(UUID id, UUID characterTraitId, String name, TraitRarity fromRarity, int points,
                                    Integer cost, boolean ready) {}
