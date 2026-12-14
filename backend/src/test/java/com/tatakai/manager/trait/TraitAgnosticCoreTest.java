package com.tatakai.manager.trait;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** O núcleo não cita traço nenhum, nem importa plugin. */
class TraitAgnosticCoreTest {

    @Test
    void nucleoNaoCitaTracoNemImportaPlugin() throws IOException {
        List<String> literals = new ArrayList<>();
        new ObjectMapper().readTree(Path.of("src/main/resources/catalog/traits.json").toFile()).forEach(t -> {
            literals.add("\"" + t.get("key").asText() + "\"");
            literals.add("\"" + t.get("name").asText() + "\"");
        });
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !p.toString().replace('\\', '/').contains("/trait/plugins/")).toList()) {
                String src = Files.readString(f);
                literals.stream().filter(src::contains).forEach(l -> offenders.add(f.getFileName() + " cita " + l));
                if (src.contains("import com.tatakai.manager.trait.plugins")) {
                    offenders.add(f.getFileName() + " importa plugin");
                }
            }
        }
        assertThat(offenders).isEmpty();
    }
}
