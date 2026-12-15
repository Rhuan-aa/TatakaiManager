package com.tatakai.manager.progression.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** NPC conhecido: `npcId` só na criação; na edição vale só a anotação. */
public record KnownNpcRequest(
        UUID npcId,

        @Size(max = 2000)
        @Pattern(regexp = "^[^<>]*$", message = "anotação contém caracteres inválidos")
        String note
) {}
