package com.tatakai.manager.trait;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tatakai.manager.trait.plugin.TraitPlugin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/** Todo traço base precisa de plugin ou estar declarado como só texto. */
class TraitCoverageTest {

    /** Ao criar o plugin de um traço, tire a chave daqui. */
    private static final Set<String> TEXT_ONLY = Set.of(
            "ACROBATA", "ALTURA_SUPERIOR",
            "ANIMAL_PRE_HISTORICO", "ANOMALIA", "AUDICAO_MELHORADA", "CONHECIMENTOS_GERAIS", "COPIA_BASICA",
            "CONVERGENCIA_MARCIAL", "CORPO_EQUILIBRADO",
            "EMPATIA_NATA",
            "FORCA_ELEVADA", "GENE_ANCESTRAL",
            "INTELIGENCIA_ELEVADA", "MEMORIA_FOTOGRAFICA", "MUSCULOS_MOLA",
            "OLFATO_MELHORADO", "OLHAR_FRIO",
            "PERNAS_LONGAS", "PESCOCO_GROSSO",
            "SEDUTOR", 
            "TALENTOSO", "VISAO_MELHORADA",
            "ARRASTA_CONTINENTES", "FILHO_DO_SOL", "FLUXO_DE_FORCA_REVERSA", "MESTRE_DA_GUERRA");

    private static List<JsonNode> traits() throws Exception {
        try (InputStream in = TraitCoverageTest.class.getResourceAsStream("/catalog/traits.json")) {
            List<JsonNode> out = new ArrayList<>();
            new ObjectMapper().readTree(in).forEach(out::add);
            return out;
        }
    }

    static List<TraitPlugin> plugins() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(TraitPlugin.class));
        List<TraitPlugin> out = new ArrayList<>();
        for (var bean : scanner.findCandidateComponents("com.tatakai.manager.trait.plugins")) {
            out.add((TraitPlugin) BeanUtils.instantiateClass(Class.forName(bean.getBeanClassName())));
        }
        return out;
    }

    private static Set<String> keys() throws Exception {
        Set<String> out = new TreeSet<>();
        traits().forEach(t -> out.add(t.get("key").asText()));
        return out;
    }

    @Test
    void cemComChavesUnicas() throws Exception {
        assertThat(traits()).hasSize(100);
        assertThat(keys()).hasSize(100);
    }

    @Test
    void unicoDivinoEFisicoPerfeito() throws Exception {
        assertThat(traits()).filteredOn(t -> t.get("rarity").asText().equals("DIVINE"))
                .extracting(t -> t.get("key").asText()).containsExactly("FISICO_PERFEITO");
    }

    @Test
    void todaChaveTemPluginOuEhSoTexto() throws Exception {
        Set<String> covered = new TreeSet<>(TEXT_ONLY);
        plugins().forEach(p -> covered.add(p.key()));
        assertThat(covered).containsAll(keys());
    }

    @Test
    void nenhumaChaveNosDois() throws Exception {
        assertThat(plugins()).extracting(TraitPlugin::key).doesNotContainAnyElementsOf(TEXT_ONLY);
    }

    @Test
    void nenhumPluginOrfaoEGrantsExistem() throws Exception {
        Set<String> keys = keys();
        assertThat(keys).containsAll(TEXT_ONLY);
        for (TraitPlugin p : plugins()) {
            assertThat(keys).contains(p.key());
            assertThat(keys).containsAll(p.grants());
        }
    }
}
