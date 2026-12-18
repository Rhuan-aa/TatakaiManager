package com.tatakai.manager.catalog.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Catálogo estático de Specs, lido de catalog/specs.json (gerado por scripts/notion_seed.py). */
@Component
public class SpecCatalog {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Def(String key, String name, String rarity, String category, String activation, String type,
                      String description, List<Map<String, String>> effects, List<String> evolvesTo,
                      List<String> requirementOf, String requirements) { }

    private List<Def> defs;

    public synchronized List<Def> all() {
        if (defs == null) {
            try (var in = new ClassPathResource("catalog/specs.json").getInputStream()) {
                defs = List.copyOf(new ObjectMapper().readValue(in, new TypeReference<List<Def>>() { }));
            } catch (IOException e) {
                throw new IllegalStateException("catalog/specs.json ilegível", e);
            }
        }
        return defs;
    }

    public Optional<Def> find(String key) {
        return all().stream().filter(d -> d.key().equals(key)).findFirst();
    }
}
