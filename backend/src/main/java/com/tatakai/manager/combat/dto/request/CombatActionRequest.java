package com.tatakai.manager.combat.dto.request;

import com.tatakai.manager.combat.entity.CombatAction;
import com.tatakai.manager.combat.entity.Guard;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CombatActionRequest(
        @NotNull UUID participantId,
        @NotNull CombatAction action,
        @Min(0) @Max(99) Integer spCost,
        Boolean slow,
        @Size(max = 100) @Pattern(regexp = "^[^<>]*$", message = "Caracteres < e > não são permitidos") String label,
        UUID targetParticipantId,
        Guard guard,
        UUID baseId,
        /** Estabilizar com kit médico ou conhecimento de medicina: vantagem */
        Boolean medical,
        /** Ação Preparada com técnica de núcleo Preparação (§38) */
        UUID techniqueId,
        @Size(max = 100) String variation,
        /** Sacar/guardar, recarregar, engatilhar, destravar, trocar modo: o item do inventário (§42) */
        UUID itemId,
        /** Sacar arma de Empunhadura Variável com as duas mãos */
        Boolean twoHanded,
        /** Ação genérica (Maior, Menor, Livre) com custo de PA customizado, 0..9 */
        @Min(0) @Max(9) Integer paCost,
        /** Ação genérica que pede rolagem: expressão NdM+K, validada e rolada no servidor */
        @Size(max = 40) String rollExpression,
        /** Teste de Vontade: dificuldade (ND) 1..40; padrão 12 */
        @Min(1) @Max(40) Integer nd,
        /** Ação TRAIT: o botão que o plugin do traço declarou (o custo vem do plugin, nunca daqui) */
        @Size(max = 60) @Pattern(regexp = "^[A-Z0-9_]*$") String traitKey,
        @Size(max = 120) @Pattern(regexp = "^[A-Z0-9_/]*$") String traitAction,
        @Size(max = 40) @Pattern(regexp = "^[A-Z0-9_]*$") String option,
        @Min(0) @Max(99) Integer quantity) {

    public CombatActionRequest(UUID participantId, CombatAction action, Integer spCost, Boolean slow, String label,
                               UUID targetParticipantId, Guard guard, UUID baseId, Boolean medical, UUID techniqueId,
                               String variation, UUID itemId, Boolean twoHanded, Integer paCost, String rollExpression,
                               Integer nd) {
        this(participantId, action, spCost, slow, label, targetParticipantId, guard, baseId, medical, techniqueId,
                variation, itemId, twoHanded, paCost, rollExpression, nd, null, null, null, null);
    }

    public CombatActionRequest(UUID participantId, CombatAction action, Integer spCost, Boolean slow, String label,
                               UUID targetParticipantId, Guard guard, UUID baseId, Boolean medical, UUID techniqueId,
                               String variation, UUID itemId, Boolean twoHanded) {
        this(participantId, action, spCost, slow, label, targetParticipantId, guard, baseId, medical, techniqueId,
                variation, itemId, twoHanded, null, null, null);
    }

    public CombatActionRequest(UUID participantId, CombatAction action, Integer spCost, Boolean slow, String label,
                               UUID targetParticipantId, Guard guard, UUID baseId, Boolean medical, UUID techniqueId,
                               String variation) {
        this(participantId, action, spCost, slow, label, targetParticipantId, guard, baseId, medical, techniqueId,
                variation, null, null, null, null, null);
    }

    public CombatActionRequest(UUID participantId, CombatAction action, Integer spCost, Boolean slow, String label,
                               UUID targetParticipantId, Guard guard, UUID baseId, Boolean medical) {
        this(participantId, action, spCost, slow, label, targetParticipantId, guard, baseId, medical, null, null, null, null, null, null, null);
    }

    public CombatActionRequest(UUID participantId, CombatAction action, Integer spCost, Boolean slow, String label,
                               UUID targetParticipantId, Guard guard, UUID baseId) {
        this(participantId, action, spCost, slow, label, targetParticipantId, guard, baseId, null, null, null, null, null, null, null, null);
    }

    public CombatActionRequest(UUID participantId, CombatAction action, Integer spCost, Boolean slow, String label,
                               UUID targetParticipantId) {
        this(participantId, action, spCost, slow, label, targetParticipantId, null, null, null, null, null, null, null, null, null, null);
    }

    public CombatActionRequest(UUID participantId, CombatAction action, Integer spCost, Boolean slow, String label) {
        this(participantId, action, spCost, slow, label, null, null, null);
    }

    public CombatActionRequest(UUID participantId, CombatAction action, Integer spCost, Boolean slow, String label,
                               UUID targetParticipantId, Guard guard, UUID baseId, Boolean medical, UUID techniqueId,
                               String variation, UUID itemId, Boolean twoHanded, Integer paCost, String rollExpression) {
        this(participantId, action, spCost, slow, label, targetParticipantId, guard, baseId, medical, techniqueId,
                variation, itemId, twoHanded, paCost, rollExpression, null);
    }
}
