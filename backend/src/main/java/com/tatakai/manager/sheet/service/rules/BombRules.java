package com.tatakai.manager.sheet.service.rules;

import com.tatakai.manager.progression.entity.RestQuality;
import com.tatakai.manager.sheet.entity.BombState;
import com.tatakai.manager.sheet.entity.CharacterSheet;

import java.util.Set;

/** Regras puras das Bombas (§55, capítulo de Consumíveis). */
public final class BombRules {

    public static final int CYCLE_DAYS = 7;
    public static final int GROWTH_CAP = 9;

    private BombRules() {
    }

    public static BombState of(CharacterSheet s) {
        if (s.getBombs() == null) s.setBombs(new BombState());
        return s.getBombs();
    }

    /** d20 da Pressão com desvantagem: 2+ bombas juntas, Ciclos sobrepostos ou uso com Desgaste Exaurido/Colapso. */
    public static boolean disadvantage(int bombs, boolean stacked, boolean strained) {
        return bombs >= 2 || stacked || strained;
    }

    public static int decay(int treatedDays) {
        return treatedDays >= 7 ? 4 : 2;
    }

    public static RestQuality restQuality(RestQuality q, int degreesWorse, boolean insomnia) {
        int level = Math.max(0, q.ordinal() - degreesWorse);
        if (insomnia) level = Math.min(level, RestQuality.SIMPLE.ordinal());
        return RestQuality.values()[level];
    }

    public static int growthGain(int accumulated) {
        return Math.max(0, Math.min(3, GROWTH_CAP - accumulated));
    }

    public static String consequence(int d6) {
        return switch (d6) {
            case 1 -> "PAVIO_CURTO";
            case 2 -> "INSONIA";
            case 3 -> "DISTENSAO";
            case 4 -> "CORACAO_FORCADO";
            case 5 -> "DEPENDENCIA";
            default -> "SEQUELA";
        };
    }

    public static String sequel(int d6) {
        return d6 <= 2 ? "TENDAO" : d6 <= 4 ? "FIGADO" : "CORACAO_ESPESSO";
    }

    /** Alvos com +1 Treino Pleno no Ciclo. */
    public static Set<String> cycleTargets(BombState.Cycle c) {
        return switch (c.getKey()) {
            case "CICLO_LEVE" -> c.getChoice() == null ? Set.of() : Set.of(c.getChoice());
            case "CICLO_PESADO", "BOMBA_VETERINARIO" -> Set.of("STR", "CON", "HP");
            case "SANGUE_TURBINADO" -> Set.of("SP");
            case "QUEIMADOR" -> Set.of("DEX");
            default -> Set.of();
        };
    }

    public static boolean hasEffect(BombState b, String kind) {
        return b.getEffects().stream().anyMatch(e -> kind.equals(e.getKind()));
    }

    /** Sangue Turbinado em curso: Respirar +2 SP. */
    public static boolean turboBreath(BombState b) {
        return b.getCycles().stream().anyMatch(c -> "SANGUE_TURBINADO".equals(c.getKey()) && !c.isAdulterated());
    }

    /** Abstinência: Dependência, Pressão acima de 0 e nenhum Ciclo em curso. */
    public static boolean withdrawal(BombState b) {
        return b.isDependence() && b.getPressure() > 0 && b.getCycles().isEmpty();
    }

    public static boolean trainingBlocked(BombState b, String target) {
        return b.getEffects().stream().anyMatch(e -> "DISTENSAO".equals(e.getKind()) && target.equals(e.getTarget()));
    }

    /** Redução real do Coração Forçado: o SP máximo não cai abaixo de 1. */
    public static int forcedHeart(int spMax) {
        return Math.max(0, Math.min(10, spMax - 1));
    }
}
