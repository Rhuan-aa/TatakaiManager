package com.tatakai.manager.trait.plugin;

public record ActionCtx(Actor self, TraitState combat, TraitState sheet, boolean inCombat, boolean master,
                        int round, int mutationsBonus) {
    public static ActionCtx of(Actor self, boolean inCombat, boolean master, int round) {
        return new ActionCtx(self, TraitState.detached(), TraitState.detached(), inCombat, master, round, 0);
    }

    public ActionCtx(Actor self, TraitState combat, TraitState sheet, boolean inCombat, boolean master, int round) {
        this(self, combat, sheet, inCombat, master, round, 0);
    }
}
