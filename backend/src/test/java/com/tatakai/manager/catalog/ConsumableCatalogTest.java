package com.tatakai.manager.catalog;

import com.tatakai.manager.catalog.service.ConsumableCatalog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConsumableCatalogTest {

    private final ConsumableCatalog catalog = new ConsumableCatalog();

    @Test
    @DisplayName("§55: as 9 Bombas do capítulo têm Dado de Risco; Pré-Treino existe e é Dose")
    void bombsMatchChapter() {
        java.util.Map.of("CICLO_LEVE", "d4", "CICLO_PESADO", "d8", "HORMONIO", "d10", "SANGUE_TURBINADO", "d6",
                        "QUEIMADOR", "d6", "BOMBA_VETERINARIO", "d10", "ANFETAMINA", "d4", "ESTIMULANTE", "d6",
                        "ADRENALINA_SINTETICA", "d8")
                .forEach((k, die) -> assertThat(catalog.find(k)).as(k).get()
                        .extracting(ConsumableCatalog.Def::risk).isEqualTo(die));
        assertThat(catalog.find("PRE_TREINO")).get().extracting(ConsumableCatalog.Def::dose).isEqualTo(true);
    }
}
