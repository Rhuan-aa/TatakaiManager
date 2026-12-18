package com.tatakai.manager.trait.plugin;

import java.util.HashSet;
import java.util.Set;

/** Números fixos que os traços somam à ficha. Campo novo só quando um traço precisar. */
public record TraitMods(double carryFactor,
        double moveMeters,
        int weightModBonus,
        int physicalBandShift,
        int mentalBandShift,
        int paPerTurn,
        int techniqueSpDiscount,
        int breatheBonusSp,
        int restDieSteps,
        int restQualitySteps,
        boolean restTreated,
        boolean restFullHp,
        int extraFatigueRecovery,
        boolean ignoresHeavy,
        boolean noAdrenaline,
        boolean ambidextrous,
        Set<String> noLimiter,
        int techniqueSlotsBonus,
        int notebookSlotsBonus,
        int forgeSlots,
        double forgeCostFactor,
        int spFloor,
        boolean noNonBombCollateral,
        boolean fullRepeatDose,
        int mutationsBonus,
        boolean pressureAdvantage,
        boolean doubleMedicalHeal,
        boolean perfectBody) {

    public static final TraitMods NONE = new Builder().build();

    public static final class Builder {
        private double carryFactor = 1;
        private double moveMeters = 0;
        private int weightModBonus = 0;
        private int physicalBandShift = 0;
        private int mentalBandShift = 0;
        private int paPerTurn = 0;
        private int techniqueSpDiscount = 0;
        private int breatheBonusSp = 0;
        private int restDieSteps = 0;
        private int restQualitySteps = 0;
        private boolean restTreated = false;
        private boolean restFullHp = false;
        private int extraFatigueRecovery = 0;
        private boolean ignoresHeavy = false;
        private boolean noAdrenaline = false;
        private boolean ambidextrous = false;
        private Set<String> noLimiter = new HashSet<>();
        private int techniqueSlotsBonus = 0;
        private int notebookSlotsBonus = 0;
        private int forgeSlots = 1;
        private double forgeCostFactor = 3;
        private int spFloor = 0;
        private boolean noNonBombCollateral = false;
        private boolean fullRepeatDose = false;
        private int mutationsBonus = 0;
        private boolean pressureAdvantage = false;
        private boolean doubleMedicalHeal = false;
        private boolean perfectBody = false;
        public Builder perfectBody(boolean v) { perfectBody |= v; return this; }
        public Builder pressureAdvantage(boolean v) { pressureAdvantage |= v; return this; }
        public Builder doubleMedicalHeal(boolean v) { doubleMedicalHeal |= v; return this; }
        public Builder carryFactor(double v) { carryFactor *= v; return this; }
        public Builder moveMeters(double v) { moveMeters += v; return this; }
        public Builder weightModBonus(int v) { weightModBonus += v; return this; }
        public Builder physicalBandShift(int v) { physicalBandShift += v; return this; }
        public Builder mentalBandShift(int v) { mentalBandShift += v; return this; }
        public Builder paPerTurn(int v) { paPerTurn += v; return this; }
        public Builder techniqueSpDiscount(int v) { techniqueSpDiscount += v; return this; }
        public Builder breatheBonusSp(int v) { breatheBonusSp += v; return this; }
        public Builder restDieSteps(int v) { restDieSteps += v; return this; }
        public Builder restQualitySteps(int v) { restQualitySteps += v; return this; }
        public Builder restTreated(boolean v) { restTreated |= v; return this; }
        public Builder restFullHp(boolean v) { restFullHp |= v; return this; }
        public Builder extraFatigueRecovery(int v) { extraFatigueRecovery += v; return this; }
        public Builder ignoresHeavy(boolean v) { ignoresHeavy |= v; return this; }
        public Builder noAdrenaline(boolean v) { noAdrenaline |= v; return this; }
        public Builder ambidextrous(boolean v) { ambidextrous |= v; return this; }
        public Builder noLimiter(String v) { noLimiter.add(v); return this; }
        public Builder techniqueSlotsBonus(int v) { techniqueSlotsBonus = Math.max(techniqueSlotsBonus, v); return this; }
        public Builder notebookSlotsBonus(int v) { notebookSlotsBonus += v; return this; }
        public Builder forgeSlots(int v) { forgeSlots = Math.max(forgeSlots, v); return this; }
        public Builder forgeCostFactor(double v) { forgeCostFactor = v; return this; }
        public Builder spFloor(int v) { spFloor += v; return this; }
        public Builder noNonBombCollateral(boolean v) { noNonBombCollateral |= v; return this; }
        public Builder fullRepeatDose(boolean v) { fullRepeatDose |= v; return this; }
        public Builder mutationsBonus(int v) { mutationsBonus += v; return this; }
        public TraitMods build() {
            return new TraitMods(carryFactor, moveMeters, weightModBonus, physicalBandShift, mentalBandShift, paPerTurn, techniqueSpDiscount, breatheBonusSp, restDieSteps, restQualitySteps, restTreated, restFullHp, extraFatigueRecovery, ignoresHeavy, noAdrenaline, ambidextrous, Set.copyOf(noLimiter), techniqueSlotsBonus, notebookSlotsBonus, forgeSlots, forgeCostFactor, spFloor, noNonBombCollateral, fullRepeatDose, mutationsBonus, pressureAdvantage, doubleMedicalHeal, perfectBody);
        }
    }
}
