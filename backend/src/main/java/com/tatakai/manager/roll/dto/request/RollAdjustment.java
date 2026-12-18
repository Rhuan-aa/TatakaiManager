package com.tatakai.manager.roll.dto.request;

import com.tatakai.manager.roll.entity.RollVariable;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Ajuste da equação de um ataque (acerto ou dano). VALUE = número com rótulo; VARIABLE = variável da ficha
 * (value = multiplicador, padrão 1); DICE = value dados de `sides` faces; REMOVE = zera a parcela de nome `label`.
 */
public record RollAdjustment(
        @NotNull @Pattern(regexp = "HIT|DAMAGE") String part,
        @NotNull Kind kind,
        @Size(max = 60) @Pattern(regexp = "^[^<>]*$") String label,
        RollVariable variable,
        @Min(-99) @Max(99) Integer value,
        Integer sides) {

    public enum Kind { VALUE, VARIABLE, DICE, REMOVE }
}
