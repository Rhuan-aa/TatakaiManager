package com.tatakai.manager.campaign.entity;

/** Regras opcionais configuráveis por campanha. */
public enum OptionalRule {
    MAX_RANDOM_ATTRIBUTES, TRAIT_METHOD, DIVINE_INTERVENTION, MAX_RANDOM_CLAN, HEIGHT_CATEGORIES,
    KNOCKOUT_SEQUEL, BURNOUT, CRITICAL_CLASH, EVENTUAL_TRAITS, EXTRA_SPEC_SLOTS, GM_REROLLS, FREE_CREATION,
    /** Recarregar gasta munição do inventário (plano §50.2). */
    AMMO_STOCK,
    /** Rolagens de Pressão das Bombas no canal só do Mestre (§55). */
    PRIVATE_PRESSURE,
    /** Traços fora do pool de rolagem: params {@code excluded} = UUIDs separados por vírgula. */
    TRAIT_POOL
}
