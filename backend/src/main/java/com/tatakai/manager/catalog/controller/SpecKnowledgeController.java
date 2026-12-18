package com.tatakai.manager.catalog.controller;

import com.tatakai.manager.catalog.service.KnowledgeCatalog;
import com.tatakai.manager.catalog.service.SpecCatalog;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Leitura dos catálogos estáticos de Specs e Conhecimentos (qualquer usuário autenticado). */
@RestController
public class SpecKnowledgeController {

    private final SpecCatalog specs;
    private final KnowledgeCatalog knowledge;

    public SpecKnowledgeController(SpecCatalog specs, KnowledgeCatalog knowledge) {
        this.specs = specs;
        this.knowledge = knowledge;
    }

    @GetMapping("/catalog/specs")
    public List<SpecCatalog.Def> specs() {
        return specs.all();
    }

    @GetMapping("/catalog/knowledge")
    public List<KnowledgeCatalog.Def> knowledge() {
        return knowledge.all();
    }
}
