package com.tatakai.manager.martial.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** learning = pedido de Aprendizagem pela Agenda (6 treinos no dojo antes de a arte ficar ativa). */
public record CharacterArtRequest(@NotNull UUID artId, Boolean learning) {
    public CharacterArtRequest(UUID artId) {
        this(artId, null);
    }
}
