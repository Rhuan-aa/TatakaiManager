package com.tatakai.manager.progression.service.rules;

import com.tatakai.manager.progression.entity.RestQuality;
import com.tatakai.manager.progression.entity.TrainingVenue;
import com.tatakai.manager.sheet.entity.BodyType;
import com.tatakai.manager.sheet.entity.FatigueBand;
import com.tatakai.manager.sheet.service.rules.SheetRules;

import java.util.List;
import java.util.Set;

/** Regras puras de treino e Repouso fora de combate (spec §9.2, RN-PROG-01..06, RN-ATR-06). */
public final class TrainingRules {

    public static final String TECHNIQUE = "TECHNIQUE";
    public static final String GRADUATION = "GRADUATION";
    /** Traço ou Spec (pontos acumulados em `TraitTraining`). */
    public static final String TRAIT = "TRAIT";
    /** Aprendizagem de uma arte (6 treinos no dojo). */
    public static final String ART = "ART";
    /** Estudo de um Conhecimento (rende pontos de estudo e treina INT). */
    public static final String KNOWLEDGE = "KNOWLEDGE";
    public static final List<String> TARGETS =
            List.of("STR", "DEX", "CON", "INT", "CHA", "MEN", "HP", "SP", "KP", TECHNIQUE, GRADUATION, TRAIT, ART, KNOWLEDGE);
    private static final Set<String> MENTAL = Set.of("INT", "CHA", "MEN");

    private TrainingRules() {
    }

    /** Resultado de um treino: ganho (pendente), se foi Pleno, Desgaste causado e se foi bloqueado. */
    public record Outcome(int gain, boolean full, int fatigue, boolean lost, String note) {}

    public static boolean isMental(String target) {
        return MENTAL.contains(target);
    }

    /** RN-PROG-01. PQ: 1 a cada 4º treino de PQ (`kpIndex` é a contagem 1-based deste treino), sem TAL. */
    public static int baseGain(String target, int tal, BodyType bt, int kpIndex) {
        if ("KP".equals(target)) return kpIndex % 4 == 0 ? 1 : 0;
        int base = switch (target) {
            case "CHA", "HP", "SP" -> 2;
            default -> 1;
        };
        return base + SheetRules.modQ(tal) / 2 + bodyBonus(target, bt);
    }

    /** +1 de treino do tipo corporal: Endomorfo CON, Mesomorfo FOR, Ectomorfo DES. */
    static int bodyBonus(String target, BodyType bt) {
        if (bt == null) return 0;
        return switch (bt) {
            case ENDOMORPH -> "CON".equals(target) ? 1 : 0;
            case MESOMORPH -> "STR".equals(target) ? 1 : 0;
            case ECTOMORPH -> "DEX".equals(target) ? 1 : 0;
            case PERFECT -> 0; // o bônus vem do traço (FisicoPerfeitoTrait)
        };
    }

    /** Treinos Plenos por semana e alvo físico (RN-PROG-03). ponytail: Platô e Lotada ficam para depois. */
    public static int weeklyFullLimit(TrainingVenue v) {
        if (v == null) return 3;
        return switch (v) {
            case FIELD -> 2;
            case COMMON_GYM, FIGHT_GYM -> 3;
            case HIGH_PERFORMANCE -> 4;
            case UNLIMITED -> Integer.MAX_VALUE;
        };
    }

    /**
     * Um treino de atributo/recurso. `nthToday`: 1-based no dia e alvo (Sobrecarga); `fullsThisWeek`: Plenos já
     * feitos na semana neste alvo; `band`: faixa de Desgaste do tipo antes do treino.
     */
    public static Outcome train(String target, int tal, BodyType bt, int nthToday, int fullsThisWeek, int kpIndex,
                                FatigueBand band, TrainingVenue venue) {
        return train(target, tal, bt, nthToday, fullsThisWeek, kpIndex, band, venue, false);
    }

    /** Plenos por semana e alvo físico: local, Estação portátil, bônus de Ciclo/Abstinência, Teto de 4 (§55). */
    public static int fullLimit(TrainingVenue venue, boolean portableKit, FatigueBand band, int bonus) {
        if (venue == TrainingVenue.UNLIMITED) return Integer.MAX_VALUE; // sem teto; Exaustão ainda impede o Pleno em `train`
        int base = weeklyFullLimit(venue) + (venue == TrainingVenue.FIELD && portableKit ? 1 : 0) + bonus;
        return Math.max(1, Math.min(4, base) - (band == FatigueBand.DRAINED ? 1 : 0));
    }

    /**
     * Um treino de atributo/recurso. `nthToday`: 1-based no dia e alvo (Sobrecarga); `fullsThisWeek`: Plenos já
     * feitos na semana neste alvo; `band`: faixa de Desgaste do tipo antes do treino; `portableKit`: se há Estação portátil para o
     * alvo (Kit de Treino Portátil: FOR/CON/DES; Corda de Pular: SP/DES), conferido pelo chamador.
     */
    public static Outcome train(String target, int tal, BodyType bt, int nthToday, int fullsThisWeek, int kpIndex,
                                FatigueBand band, TrainingVenue venue, boolean portableKit) {
        return train(target, tal, bt, nthToday, fullsThisWeek, kpIndex, band, venue, portableKit, 0);
    }

    public static Outcome train(String target, int tal, BodyType bt, int nthToday, int fullsThisWeek, int kpIndex,
                                FatigueBand band, TrainingVenue venue, boolean portableKit, int bonus) {
        return train(target, tal, bt, nthToday, fullsThisWeek, kpIndex, band, venue, portableKit, bonus, false);
    }

    /** `perfect` (Tipo Corporal Perfeito): treino de pescoço vale 2 para o PQ e o 2º treino do dia não tem Sobrecarga. */
    public static Outcome train(String target, int tal, BodyType bt, int nthToday, int fullsThisWeek, int kpIndex,
                                FatigueBand band, TrainingVenue venue, boolean portableKit, int bonus, boolean perfect) {
        if (band == FatigueBand.COLLAPSE) return new Outcome(0, false, 0, true, "Colapso: treino bloqueado");
        boolean mental = isMental(target);
        int fatigue = nthToday == 2 && !perfect ? 2 : 1;
        if (nthToday >= 3) return new Outcome(0, false, fatigue, false, "Sobrecarga: 3º treino do dia no alvo");

        int gain = baseGain(target, tal, perfect ? null : bt, perfect ? kpIndex * 2 : kpIndex);
        boolean full = true;
        if (!mental) {
            full = fullsThisWeek < fullLimit(venue, portableKit, band, bonus);
        } else if (band == FatigueBand.DRAINED) {
            gain = Math.max(0, gain - 1);
        }
        if (band == FatigueBand.EXHAUSTED) full = false;
        if (!full) gain = "KP".equals(target) ? 0 : gain / 2;
        return new Outcome(gain, full, fatigue, false, full ? null : "Treino Parcial");
    }

    /**
     * Bônus de didática ao aprender técnica/base (livro, Treino): Educador +1, Sábio +2; Sem Aptidão (ou nulo) usa o
     * d100 rolado no servidor: 1–40 vale 0, 41–100 vale +1.
     */
    public static int didacticsBonus(com.tatakai.manager.npc.entity.Didactics d, int d100) {
        if (d == com.tatakai.manager.npc.entity.Didactics.EDUCATOR) return 1;
        if (d == com.tatakai.manager.npc.entity.Didactics.SAGE) return 2;
        return d100 <= 40 ? 0 : 1;
    }

    /** Pontos de graduação de um treino com Sensei: Educador 2, Sábio 3; Sem Aptidão não oferece (0). */
    public static int senseiPoints(com.tatakai.manager.npc.entity.Didactics d) {
        if (d == com.tatakai.manager.npc.entity.Didactics.EDUCATOR) return 2;
        if (d == com.tatakai.manager.npc.entity.Didactics.SAGE) return 3;
        return 0;
    }

    /** RN-ATR-06: ganho por treino que cruzaria 3→4, 6→7 ou 9→10 para no topo da faixa. */
    public static int barrierCap(int before, int gain) {
        int after = before + gain;
        for (int top : new int[]{3, 6, 9}) {
            if (before <= top && after > top) return top - before;
        }
        return gain;
    }

    /** Qualidade com Kit e traço (não somam): traço sobe até Confortável, ou força Tratado. */
    public static RestQuality restQuality(RestQuality q, boolean firstAidKit, int traitSteps, boolean traitTreated) {
        if (traitTreated) return RestQuality.TREATED;
        RestQuality kit = firstAidKit && (q == RestQuality.SIMPLE || q == RestQuality.COMFORTABLE) ? RestQuality.TREATED : q;
        int up = Math.min(q.ordinal() + traitSteps, RestQuality.COMFORTABLE.ordinal());
        return up > kit.ordinal() ? RestQuality.values()[up] : kit;
    }

    /** Dado do Repouso subido `steps` passos (d6→d8→d10→d12). */
    public static int restDie(RestQuality q, int steps) {
        return Math.min(12, restDie(q) + 2 * steps);
    }

    public static int restDie(RestQuality q) {
        return switch (q) {
            case PRECARIOUS -> 6;
            case SIMPLE -> 8;
            case COMFORTABLE -> 10;
            case TREATED -> 12;
        };
    }

    /** Desgaste recuperado por Repouso (por tipo). */
    public static int restFatigueRecovery(RestQuality q) {
        return switch (q) {
            case PRECARIOUS -> 0;
            case SIMPLE, COMFORTABLE -> 1;
            case TREATED -> 2;
        };
    }

    /** RN-PROG-04: Repouso Precário reduz 1 por treino (mín. 1). */
    public static int precarious(int gain) {
        return gain <= 0 ? gain : Math.max(1, gain - 1);
    }

    /**
     * Dias de 1..totalDays que dariam +1 Desgaste Físico por falta de Repouso (§51.2): sem REPOUSO e com treino/forja
     * ou o dia cheio (slots 1..slotsPerDay ocupados). Espelha {@code TrainingService.processDay}.
     */
    public static int unrestedDays(List<com.tatakai.manager.timeskip.entity.Booking> mine, int totalDays, int slotsPerDay) {
        int count = 0;
        for (int day = 1; day <= totalDays; day++) {
            boolean rested = false, works = false;
            int used = 0;
            for (var b : mine) {
                if (b.getTimeSkipDay().getDayNumber() != day) continue;
                var lesson = b.getNpcId() != null && b.getSoloActivityType() == com.tatakai.manager.timeskip.entity.SoloActivityType.TREINO
                        && b.getTrainingTarget() != null; // aula com NPC conta como treino
                var solo = b.getNpcId() == null || lesson ? b.getSoloActivityType() : null;
                if (solo == com.tatakai.manager.timeskip.entity.SoloActivityType.REPOUSO && b.getRestQuality() != null) rested = true;
                if (solo == com.tatakai.manager.timeskip.entity.SoloActivityType.TREINO && b.getTrainingTarget() != null
                        || solo == com.tatakai.manager.timeskip.entity.SoloActivityType.FORJA) works = true;
                if (b.getSlotNumber() <= 4) used += Math.max(1, (int) b.getIdlePointCost());
            }
            if (!rested && (works || used >= slotsPerDay)) count++;
        }
        return count;
    }
}
