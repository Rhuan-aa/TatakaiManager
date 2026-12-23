package com.tatakai.manager.trait.plugin;

import java.util.List;
import java.util.function.Supplier;

public record ActionCtx(Actor self, TraitState combat, TraitState sheet, boolean inCombat, boolean master,
                        int round, int mutationsBonus, Supplier<List<CatalogTrait>> campaignTraits) {
    public static ActionCtx of(Actor self, boolean inCombat, boolean master, int round) {
        return new ActionCtx(self, TraitState.detached(), TraitState.detached(), inCombat, master, round, 0);
    }

    public ActionCtx(Actor self, TraitState combat, TraitState sheet, boolean inCombat, boolean master, int round) {
        this(self, combat, sheet, inCombat, master, round, 0);
    }

    public ActionCtx(Actor self, TraitState combat, TraitState sheet, boolean inCombat, boolean master, int round,
                     int mutationsBonus) {
        this(self, combat, sheet, inCombat, master, round, mutationsBonus, List::of);
    }
}
