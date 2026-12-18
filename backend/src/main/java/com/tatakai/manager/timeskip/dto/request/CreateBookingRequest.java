package com.tatakai.manager.timeskip.dto.request;

import com.tatakai.manager.progression.entity.RestQuality;
import com.tatakai.manager.timeskip.entity.SoloActivityType;
import com.tatakai.manager.timeskip.entity.TimeSkip;
import com.tatakai.manager.timeskip.service.BookingService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Agendamento de um slot: com NPC ({@code npcId} + {@code interactionName}), atividade
 * solo fixa ({@code soloActivityType} + {@code description}) ou atividade solo
 * customizada do TimeSkip ({@code activityId}) — mutuamente exclusivos, validado em
 * {@code BookingService}.
 */
public record CreateBookingRequest(

        UUID npcId,

        @NotNull(message = "o dia é obrigatório")
        @Min(value = 1, message = "dia inválido")
        Short dayNumber,

        @NotNull(message = "o slot é obrigatório")
        @Min(value = 1, message = "slot inválido")
        @Max(value = 13, message = "slot inválido")
        Short slotNumber,

        String interactionName,

        SoloActivityType soloActivityType,

        UUID activityId,

        String description,

        /** TREINO: STR, DEX, CON, INT, CHA, MEN, HP, SP, KP, TECHNIQUE ou GRADUATION. */
        String trainingTarget,

        /** TREINO de técnica: id da técnica na ficha. */
        UUID techniqueId,

        /** REPOUSO: qualidade. */
        RestQuality restQuality,

        /** TREINO de graduação: id da arte na ficha. */
        UUID characterArtId,

        /** TREINO de traço: id do traço da ficha (evolução). */
        UUID characterTraitId,

        /** TREINO: nome do alvo escolhido (ex.: "Técnica: Jab (Boxe)"), mostrado a todos na Agenda. */
        @jakarta.validation.constraints.Size(max = 100, message = "o rótulo do alvo é longo demais")
        @jakarta.validation.constraints.Pattern(regexp = "^[^<>]*$", message = "caracteres inválidos")
        String targetLabel,

        /** TREINO de conhecimento: chave do conhecimento a estudar. */
        @jakarta.validation.constraints.Size(max = 60)
        String knowledgeKey,

        /** Estudo: nível (1..4) do material de apoio; vazio = sem material. */
        @Min(1) @Max(4)
        Short materialLevel

) {
    public CreateBookingRequest(UUID npcId, Short dayNumber, Short slotNumber, String interactionName,
                                SoloActivityType soloActivityType, UUID activityId, String description,
                                String trainingTarget, UUID techniqueId, RestQuality restQuality, UUID characterArtId,
                                UUID characterTraitId, String targetLabel) {
        this(npcId, dayNumber, slotNumber, interactionName, soloActivityType, activityId, description, trainingTarget,
                techniqueId, restQuality, characterArtId, characterTraitId, targetLabel, null, null);
    }

    public CreateBookingRequest(UUID npcId, Short dayNumber, Short slotNumber, String interactionName,
                                SoloActivityType soloActivityType, UUID activityId, String description,
                                String trainingTarget, UUID techniqueId, RestQuality restQuality, UUID characterArtId,
                                UUID characterTraitId) {
        this(npcId, dayNumber, slotNumber, interactionName, soloActivityType, activityId, description, trainingTarget,
                techniqueId, restQuality, characterArtId, characterTraitId, null, null, null);
    }

    public CreateBookingRequest(UUID npcId, Short dayNumber, Short slotNumber, String interactionName,
                                SoloActivityType soloActivityType, UUID activityId, String description,
                                String trainingTarget, UUID techniqueId, RestQuality restQuality, UUID characterArtId) {
        this(npcId, dayNumber, slotNumber, interactionName, soloActivityType, activityId, description, trainingTarget,
                techniqueId, restQuality, characterArtId, null, null, null, null);
    }
}
