package com.tatakai.manager.sheet.dto.request;

import jakarta.validation.constraints.Pattern;

/** `option`: Kit de Cutman (HP = 2d6 HP, padrão; WOUNDS = fecha as Feridas) ou o atributo do Ciclo (§55). */
public record UseConsumableRequest(@Pattern(regexp = "^(HP|WOUNDS|STR|DEX|CON)$") String option) {
}
