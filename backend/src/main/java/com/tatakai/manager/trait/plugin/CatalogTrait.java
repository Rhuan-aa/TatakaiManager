package com.tatakai.manager.trait.plugin;

/** Traço do catálogo da campanha, visto pelo plugin sem tocar no banco. */
public record CatalogTrait(String key, String name, String category, String rarity) {}
