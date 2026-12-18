package com.tatakai.manager.npc.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Interação de um NPC: tipo (categoria), título, descrição (opcional) e custo em pontos de ócio.
 */
public record NpcInteractionDto(

        @Size(max = 50)
        @Pattern(regexp = "^[^<>]*$", message = "tipo contém caracteres inválidos")
        String type,

        @NotBlank(message = "o título da interação é obrigatório")
        @Size(max = 100)
        @Pattern(regexp = "^[^<>]*$", message = "interação contém caracteres inválidos")
        String name,

        @Size(max = 2000)
        @Pattern(regexp = "^[^<>]*$", message = "descrição contém caracteres inválidos")
        String description,

        @NotNull(message = "o custo em pontos de ócio é obrigatório")
        @Min(value = 0, message = "o custo não pode ser negativo")
        @Max(value = 9999, message = "o custo é muito alto")
        Short idlePointCost,

        @Pattern(regexp = "^(STR|DEX|CON|INT|CHA|MEN|HP|SP|KP|TECHNIQUE|GRADUATION|TRAIT|KNOWLEDGE)?$", message = "alvo de treino inválido")
        String trainingTarget,

        @Pattern(regexp = "^[0-9a-fA-F-]{0,36}$", message = "arte inválida")
        String artId,

        @Size(max = 100)
        @Pattern(regexp = "^[^<>]*$", message = "referência inválida")
        String refName

) {
    public NpcInteractionDto(String type, String name, String description, Short idlePointCost) {
        this(type, name, description, idlePointCost, null, null, null);
    }

    public NpcInteractionDto(String type, String name, String description, Short idlePointCost, String trainingTarget) {
        this(type, name, description, idlePointCost, trainingTarget, null, null);
    }

    public NpcInteractionDto(String type, String name, String description, Short idlePointCost, String trainingTarget,
                             String artId) {
        this(type, name, description, idlePointCost, trainingTarget, artId, null);
    }
}
