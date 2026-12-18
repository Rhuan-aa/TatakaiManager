package com.tatakai.manager.roll.entity;

/** Variáveis que o editor de equação pode somar; o valor é sempre resolvido no servidor. */
public enum RollVariable {
    STR("FOR"), DEX("DES"), CON("CON"), INT("INT"), CHA("CAR"), MEN("MEN"), TAL("TAL"),
    WEIGHT("Peso"), FAME("Fama"), UNDERWORLD_FAME("Fama do submundo"), HEAT("Calor"),
    FATIGUE_PHYSICAL("Desgaste Físico"), FATIGUE_MENTAL("Desgaste Mental"), ADRENALINE("Adrenalina");

    private final String label;

    RollVariable(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
