package com.tatakai.manager.npc.entity;

/** Didática do NPC como instrutor (livro, Treino): define o bônus ao ensinar uma técnica. */
public enum Didactics {
    /** Sem Aptidão: d100 no servidor, 1–40 vale 0 e 41–100 vale +1. */
    NONE,
    /** Educador: +1 fixo. */
    EDUCATOR,
    /** Sábio: +2 fixo. */
    SAGE
}
