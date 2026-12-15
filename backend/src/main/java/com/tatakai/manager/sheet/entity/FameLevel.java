package com.tatakai.manager.sheet.entity;

/** Nível de Fama (livro, Fama e Patrocínio) e seu Modificador de Fama. */
public enum FameLevel {
    UNKNOWN(0), LOCAL(1), REGIONAL(2), NATIONAL(3), WORLD(5);

    private final int modifier;

    FameLevel(int modifier) {
        this.modifier = modifier;
    }

    public int modifier() {
        return modifier;
    }
}
