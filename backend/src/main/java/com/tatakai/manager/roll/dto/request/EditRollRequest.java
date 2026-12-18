package com.tatakai.manager.roll.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Correção de uma rolagem já feita: troca o valor da parcela não-dado `source` (ou cria a parcela, em `part`
 * HIT/DAMAGE; padrão HIT). Dados não mudam. O motivo é obrigatório e fica no histórico.
 */
public record EditRollRequest(
        @NotBlank @Size(max = 100) @Pattern(regexp = "^[^<>]*$") String source,
        @Min(-999) @Max(999) int value,
        @Pattern(regexp = "HIT|DAMAGE") String part,
        @NotBlank @Size(max = 200) @Pattern(regexp = "^[^<>]*$") String reason) {}
