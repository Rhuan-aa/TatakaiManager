package com.tatakai.manager.trait.plugin;

import java.util.List;
import java.util.function.Supplier;

public record UseCtx(Actor self, Actor target, String option, int quantity, TraitState combat, TraitState sheet,
                     TraitPort port, Supplier<List<CatalogTrait>> campaignTraits) {
    public UseCtx(Actor self, Actor target, String option, int quantity, TraitState combat, TraitState sheet,
                  TraitPort port) {
        this(self, target, option, quantity, combat, sheet, port, List::of);
    }
}
