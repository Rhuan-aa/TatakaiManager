package com.tatakai.manager.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Seed das artes Criada e Perdida (arts.json)")
class ArtsSeedTest {

    private JsonNode art(String name) throws Exception {
        for (JsonNode a : new ObjectMapper().readTree(new ClassPathResource("catalog/arts.json").getInputStream()))
            if (name.equals(a.get("name").asText())) return a;
        throw new AssertionError("arte ausente: " + name);
    }

    @Test
    void morteBrancaEEspadaCegaTemCategoriaClasseDeArmaEMontagemCompleta() throws Exception {
        JsonNode mb = art("Morte Branca"), ec = art("Arte da Espada de Lâmina Cega");
        assertThat(mb.get("category").asText()).isEqualTo("CREATED");
        assertThat(ec.get("category").asText()).isEqualTo("LOST");
        for (JsonNode a : new JsonNode[]{mb, ec}) {
            for (JsonNode t : a.get("techniques")) {
                assertThat(t.get("weaponClass").asText()).isNotBlank();
                for (JsonNode v : t.get("variations"))
                    for (JsonNode i : v.get("items"))
                        if (!"UNIQUE".equals(i.get("kind").asText()) && !"LIMITATION".equals(i.get("kind").asText()))
                            assertThat(i.get("module").isNull()).as(t.get("name").asText() + " / " + i.get("label").asText()).isFalse();
            }
        }
    }

    @Test
    void ganchoDeEsfolaTemAsDuasVariacoesEAReacaoDeCorteEhReacao() throws Exception {
        for (JsonNode t : art("Morte Branca").get("techniques")) {
            if ("Gancho de Esfola".equals(t.get("name").asText())) assertThat(t.get("variations")).hasSize(2);
            if ("Corte de Passagem".equals(t.get("name").asText()))
                assertThat(t.get("variations").get(0).get("core").asText()).isEqualTo("REACTION");
        }
    }
}
