package com.tatakai.manager.catalog;

import com.tatakai.manager.catalog.service.KnowledgeCatalog;
import com.tatakai.manager.catalog.service.SpecCatalog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;

class SpecKnowledgeCatalogTest {

    private final SpecCatalog specs = new SpecCatalog();
    private final KnowledgeCatalog knowledge = new KnowledgeCatalog();

    @Test
    @DisplayName("Specs: 110 do livro, chaves únicas, todas com nome, raridade e efeito")
    void specsConsistentes() {
        var all = specs.all();
        assertThat(all).hasSize(110);
        assertThat(new HashSet<>(all.stream().map(SpecCatalog.Def::key).toList())).hasSize(110);
        assertThat(all).allSatisfy(s -> {
            assertThat(s.name()).isNotBlank();
            assertThat(s.rarity()).isNotBlank();
            assertThat(s.effects()).isNotEmpty();
        });
        assertThat(specs.find("PRECISAO")).get().extracting(SpecCatalog.Def::rarity).isEqualTo("GENERIC");
    }

    @Test
    @DisplayName("Conhecimentos: 24 páginas, 4 níveis cada; Restritos são os 4 do capítulo")
    void conhecimentosConsistentes() {
        var all = knowledge.all();
        assertThat(all).hasSize(24);
        assertThat(all).allSatisfy(k -> assertThat(k.levels()).containsKeys("BASIC", "INTERMEDIATE", "ADVANCED", "EXPERT"));
        assertThat(all.stream().filter(KnowledgeCatalog.Def::restricted).map(KnowledgeCatalog.Def::key))
                .containsExactlyInAnyOrder("ARTE_DA_GUERRA", "SUBMUNDO_DO_CRIME", "CONSPIRACOES_VERDADEIRAS", "MUNDO_PERDIDO");
    }
}
