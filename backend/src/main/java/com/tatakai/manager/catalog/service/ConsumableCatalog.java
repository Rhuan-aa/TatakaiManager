package com.tatakai.manager.catalog.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/** Catálogo estático de consumíveis (capítulo Consumíveis, plano §44). */
@Component
public class ConsumableCatalog {

    /**
     * use: SELF (Ação Menor em si), ALLY (Ação Maior em aliado), OFFENSIVE (Ação Menor ofensiva num alvo), AMMO (munição, §50.2), NONE (fora de
     * combate), MAJOR (Ação Maior em si ou aliado). effect: ver CombatService.useItem; null = o Mestre aplica.
     * risk: Dado de Risco das Bombas (§55).
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Def(String key, String name, String group, String use, String effect, String text, boolean dose,
                      String price, String access, String risk) {}

    private List<Def> defs;
    /** Estático: ficha, rolagens e combate usam `new` e também precisam ver os itens do Mestre. */
    private static CustomItemService custom;

    /** Itens criados pelo Mestre (chave `c-…`); opcional para os testes que usam o catálogo puro. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setCustom(CustomItemService custom) {
        ConsumableCatalog.custom = custom;
    }

    /** Lista do livro mais os itens do Mestre na campanha. */
    public List<Def> allFor(java.util.UUID campaignId, java.util.UUID userId) {
        if (campaignId == null || custom == null) return all();
        var out = new java.util.ArrayList<>(all());
        out.addAll(custom.list(campaignId, com.tatakai.manager.catalog.entity.CatalogItemKind.CONSUMABLE, Def.class, userId));
        return out;
    }

    public synchronized List<Def> all() {
        if (defs == null) {
            try (var in = new ClassPathResource("catalog/consumables.json").getInputStream()) {
                defs = List.copyOf(new ObjectMapper().readValue(in, new TypeReference<List<Def>>() { }));
            } catch (IOException e) {
                throw new IllegalStateException("catalog/consumables.json ilegível", e);
            }
        }
        return defs;
    }

    public Optional<Def> find(String key) {
        if (key == null) return Optional.empty();
        var base = all().stream().filter(d -> d.key().equals(key)).findFirst();
        return base.isPresent() || custom == null ? base
                : custom.find(com.tatakai.manager.catalog.entity.CatalogItemKind.CONSUMABLE, key, Def.class);
    }
}
