package com.tatakai.manager.trait.service;

import com.tatakai.manager.catalog.dto.request.TraitPayload;
import com.tatakai.manager.catalog.entity.TraitDefinition;
import com.tatakai.manager.catalog.entity.TraitDefinitionBackup;
import com.tatakai.manager.catalog.entity.TraitRarity;
import com.tatakai.manager.catalog.repository.TraitDefinitionBackupRepository;
import com.tatakai.manager.catalog.repository.TraitDefinitionRepository;
import com.tatakai.manager.catalog.service.CatalogService;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.sheet.repository.CharacterTraitRepository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Traz o catálogo base (traits.json) para bancos já semeados. Nada é apagado: antes de sobrescrever um traço
 * global diferente, a versão atual vai para {@code traitDefinitionBackups}.
 */
@Component
@Order(2)
public class TraitCatalogSync implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TraitCatalogSync.class);

    private final TraitDefinitionRepository traits;
    private final TraitDefinitionBackupRepository backups;
    private final CharacterTraitRepository characterTraits;
    private final TraitRegistry registry;
    private final ObjectMapper mapper;
    private final ObjectMapper canonical;

    public TraitCatalogSync(TraitDefinitionRepository traits, TraitDefinitionBackupRepository backups,
                            CharacterTraitRepository characterTraits, ObjectMapper mapper,
                            TraitRegistry registry) {
        this.registry = registry;
        this.traits = traits;
        this.backups = backups;
        this.characterTraits = characterTraits;
        this.mapper = mapper;
        this.canonical = mapper.copy()
                .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
                .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
    }

    @Override
    public void run(ApplicationArguments args) {
        List<TraitPayload> file = read("catalog/traits.json", new TypeReference<>() {});
        sync(file, read("catalog/traits_retired.json", new TypeReference<>() {}));
        backfill(registry.keys());
    }

    public void sync(List<TraitPayload> file, List<Map<String, String>> retired) {
        List<TraitDefinition> existing = new ArrayList<>(traits.findByCampaignIdIsNull());
        List<TraitDefinition> matched = new ArrayList<>();
        for (TraitPayload p : file) {
            TraitDefinition t = existing.stream().filter(e -> p.key().equals(e.getKey())).findFirst()
                    .or(() -> existing.stream().filter(e -> e.getKey() == null && sameTrait(e, p.name(), p.rarity()))
                            .findFirst())
                    .orElse(null);
            String hash = seedHash(p);
            if (t == null) {
                t = new TraitDefinition();
                t.setId(UUID.randomUUID());
                CatalogService.apply(t, p);
                t.setSeedHash(hash);
                traits.save(t);
                continue;
            }
            matched.add(t);
            if (hash.equals(t.getSeedHash())) continue;
            if (hash.equals(seedHash(asPayload(t, p.key())))) {
                t.setKey(p.key());
            } else {
                backup(t, hash);
                CatalogService.apply(t, p);
            }
            t.setRetired(false);
            t.setSeedHash(hash);
            traits.save(t);
        }
        for (TraitDefinition t : existing) {
            if (t.getKey() != null || t.isRetired() || matched.contains(t)) continue;
            boolean gone = retired.stream().anyMatch(r ->
                    sameTrait(t, r.get("name"), TraitRarity.valueOf(r.get("rarity"))));
            if (!gone) {
                log.info("Traço global fora do traits.json mantido: {}", t.getName());
                continue;
            }
            backup(t, "retirado");
            t.setRetired(true);
            t.setRollNumber(null);
            traits.save(t);
        }
    }

    /** Preenche trait_key das fichas antigas. Traço de campanha homônimo nunca ganha chave. */
    public void backfill(Set<String> registeredKeys) {
        List<TraitDefinition> globals = traits.findByCampaignIdIsNull();
        for (CharacterTrait t : characterTraits.findByTraitKeyIsNull()) {
            TraitDefinition d = t.getTraitId() != null
                    ? traits.findById(t.getTraitId()).orElse(null)
                    : globals.stream().filter(g -> sameTrait(g, t.getName(), t.getRarity())).findFirst().orElse(null);
            if (d == null || d.getCampaignId() != null || d.getKey() == null || !registeredKeys.contains(d.getKey()))
                continue;
            t.setTraitKey(d.getKey());
            characterTraits.save(t);
        }
    }

    public String seedHash(TraitPayload p) {
        try {
            byte[] json = canonical.writeValueAsString(p).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** O documento atual no formato de uma entrada do arquivo, para comparar pelo mesmo hash. */
    private static TraitPayload asPayload(TraitDefinition t, String key) {
        return new TraitPayload(t.getName(), t.getRarity(), t.getCategory(), t.getRollNumber(), t.getDescription(),
                t.getEffects(), t.getBuildGains(), t.isDevelopable(), t.isUpgradable(), t.getActivation(),
                t.getRequirements(), t.getDevelopmentRequirements(), t.getVariations(), key);
    }

    private void backup(TraitDefinition t, String hash) {
        // cópia: o documento é alterado logo depois
        TraitDefinition copy = mapper.convertValue(t, TraitDefinition.class);
        backups.save(TraitDefinitionBackup.builder().id(UUID.randomUUID()).traitId(t.getId()).name(t.getName())
                .backedUpAt(Instant.now())
                .reason("traits.json " + hash.substring(0, Math.min(8, hash.length()))).document(copy).build());
    }

    private static boolean sameTrait(TraitDefinition t, String name, TraitRarity rarity) {
        return t.getRarity() == rarity && slug(t.getName()).equals(slug(name));
    }

    /** Mesma regra de scripts/notion_seed.py: sem acento, maiúsculas, não-alfanumérico vira "_". */
    static String slug(String name) {
        if (name == null) return "";
        return Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase()
                .replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
    }

    private <T> List<T> read(String path, TypeReference<List<T>> type) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return mapper.readValue(in, type);
        } catch (IOException e) {
            // sem o arquivo não há o que sincronizar; o app sobe mesmo assim
            log.warn("Catálogo: não foi possível ler {}: {}", path, e.getMessage());
            return List.of();
        }
    }
}
