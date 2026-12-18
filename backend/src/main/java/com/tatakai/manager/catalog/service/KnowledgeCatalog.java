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

/** Catálogo estático de Conhecimentos, lido de catalog/knowledge.json (gerado por scripts/notion_seed.py). */
@Component
public class KnowledgeCatalog {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Application(String name, String level, String scope, String text) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Def(String key, String name, String area, boolean restricted, String description,
                      Map<String, String> levels, List<Application> applications, String system,
                      String jobs, String sources) { }

    private List<Def> defs;

    public synchronized List<Def> all() {
        if (defs == null) {
            try (var in = new ClassPathResource("catalog/knowledge.json").getInputStream()) {
                defs = List.copyOf(new ObjectMapper().readValue(in, new TypeReference<List<Def>>() { }));
            } catch (IOException e) {
                throw new IllegalStateException("catalog/knowledge.json ilegível", e);
            }
        }
        return defs;
    }

    public Optional<Def> find(String key) {
        return all().stream().filter(d -> d.key().equals(key)).findFirst();
    }
}
