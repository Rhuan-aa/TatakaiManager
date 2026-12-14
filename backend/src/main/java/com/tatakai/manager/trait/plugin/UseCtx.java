package com.tatakai.manager.trait.plugin;

public record UseCtx(Actor self, Actor target, String option, int quantity, TraitState combat, TraitState sheet,
                     TraitPort port) {}
