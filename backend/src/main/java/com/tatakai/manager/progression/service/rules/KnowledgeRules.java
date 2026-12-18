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

    /** Professor: Educador 2, Sábio 3; Sem Aptidão rola d100 (1–40 vale 0, 41–100 vale 1). */
    public static int teacherPoints(com.tatakai.manager.npc.entity.Didactics d, int d100) {
        if (d == com.tatakai.manager.npc.entity.Didactics.EDUCATOR) return 2;
        if (d == com.tatakai.manager.npc.entity.Didactics.SAGE) return 3;
        return d100 > 40 ? 1 : 0;
    }

    /** Material de nível `materialLevel` rende 1 ponto se for do nível a alcançar ou superior (fonte mínima). */
    public static int materialPoints(int materialLevel, int targetLevel) {
        return materialLevel >= targetLevel ? 1 : 0;
    }

    /** O professor só leva o aluno até o próprio nível: precisa ter o nível a alcançar. */
    public static boolean teacherCanTeach(int teacherLevel, int targetLevel) {
        return teacherLevel >= targetLevel;
    }

    /** Novo estado após somar `gained` pontos: sobe quando alcança o custo e a Inteligência permite; zera o contador. */
    public record Progress(int level, int points, boolean leveled, boolean blockedByInt) {}

    public static Progress apply(int level, int points, boolean restricted, int gained, int intScore) {
        int target = level + 1;
        Integer cost = cost(target, restricted);
        if (cost == null) return new Progress(level, points, false, false);
        int total = points + gained;
        if (total < cost) return new Progress(level, total, false, false);
        if (intScore < minInt(target)) return new Progress(level, total, false, true);
        return new Progress(target, 0, true, false);
    }
}
