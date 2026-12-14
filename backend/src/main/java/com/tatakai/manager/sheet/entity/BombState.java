package com.tatakai.manager.sheet.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Bombas da ficha (§55), em jsonb: Pressão, Ciclos, Bombas de Luta, efeitos com prazo e escolhas do narrador. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BombState {

    private int pressure;
    /** Limitador já ganho com o Hormônio de Crescimento (máx. 9 na vida). */
    private int growthLimiter;
    /** Relógio da queda semanal: dias sem bomba e, entre eles, os de Repouso Tratado. */
    private int cleanDays;
    private int treatedDays;
    private int withdrawalDays;
    private boolean dependence;
    @Builder.Default
    private List<Cycle> cycles = new ArrayList<>();
    @Builder.Default
    private List<FightBomb> fight = new ArrayList<>();
    @Builder.Default
    private List<Effect> effects = new ArrayList<>();
    @Builder.Default
    private List<Pending> pending = new ArrayList<>();

    /** Bomba de Ciclo em uso; choice: alvo do Oral Leve/Hormônio. */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Cycle {
        private UUID id;
        private String key;
        private String choice;
        private int daysLeft;
        private boolean trained;
        private boolean adulterated;
        private boolean stacked;
        private boolean strained;
        @Builder.Default
        private List<String> extraUsed = new ArrayList<>();
    }

    /** Bomba de Luta à espera do fim do combate; encounterId nulo = tomada antes da luta. */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FightBomb {
        private String key;
        private UUID encounterId;
        private boolean strained;
        /** Colateral da dose: 1, ou 2 se repetida no dia. */
        private int factor;
        private boolean paid;
    }

    /** daysLeft nulo = dura até a Pressão zerar. ok: o Fígado só sai se todas as semanas de queda foram tratadas. */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Effect {
        private UUID id;
        private String kind;
        private String target;
        private Integer daysLeft;
        private int amount;
        private boolean ok;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Pending {
        private UUID id;
        private String kind;
    }
}
