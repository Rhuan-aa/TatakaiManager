package com.tatakai.manager.progression.service.rules;

/** Regras puras de Conhecimento (capítulo Conhecimento): níveis 0 (sem) a 4 (Especialista). */
public final class KnowledgeRules {

    public static final int MAX_LEVEL = 4;
    private static final int[] COST = {5, 10, 15, 20};
    private static final int[] COST_RESTRICTED = {8, 15, 23, 30};

    private KnowledgeRules() { }

    /** Pontos de estudo para alcançar `targetLevel` (1..4); nulo acima do máximo. Nível 0 custa como o 1º. */
    public static Integer cost(int targetLevel, boolean restricted) {
        if (targetLevel > MAX_LEVEL) return null;
        int i = Math.max(targetLevel, 1) - 1;
        return restricted ? COST_RESTRICTED[i] : COST[i];
    }

    /** Inteligência mínima para alcançar o nível: Avançado 20, Especialista 30. */
    public static int minInt(int targetLevel) {
        return targetLevel >= 4 ? 30 : targetLevel == 3 ? 20 : 0;
    }

    public static int bonus(int level) {
        return Math.max(0, Math.min(level, MAX_LEVEL));
    }

    /** Conhecimentos Básicos no início: 1 + Modificador de Inteligência. */
    public static int initialCount(int intMod) {
        return 1 + Math.max(0, intMod);
    }
}
