package com.tatakai.manager.trait;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tatakai.manager.catalog.dto.request.TraitPayload;
import com.tatakai.manager.catalog.entity.TraitCategory;
import com.tatakai.manager.catalog.entity.TraitDefinition;
import com.tatakai.manager.catalog.entity.TraitDefinitionBackup;
import com.tatakai.manager.catalog.entity.TraitRarity;
import com.tatakai.manager.catalog.repository.TraitDefinitionBackupRepository;
import com.tatakai.manager.catalog.repository.TraitDefinitionRepository;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.sheet.repository.CharacterTraitRepository;
import com.tatakai.manager.trait.service.TraitCatalogSync;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TraitCatalogSyncTest {

    @Mock private TraitDefinitionRepository traits;
    @Mock private TraitDefinitionBackupRepository backups;
    @Mock private CharacterTraitRepository characterTraits;
    private TraitCatalogSync sync;

    @BeforeEach
    void setUp() {
        sync = new TraitCatalogSync(traits, backups, characterTraits, new ObjectMapper().findAndRegisterModules(),
                new com.tatakai.manager.trait.service.TraitRegistry(List.of()));
    }

    private static TraitPayload entry(String name, String description, String key) {
        return new TraitPayload(name, TraitRarity.RARE, TraitCategory.PHYSICAL, 1, description, List.of(), null,
                false, false, null, null, null, List.of(), key);
    }

    private static TraitDefinition doc(String name, String description) {
        return TraitDefinition.builder().id(UUID.randomUUID()).name(name).rarity(TraitRarity.RARE)
                .category(TraitCategory.PHYSICAL).rollNumber(1).description(description)
                .effects(new ArrayList<>()).version(3).build();
    }

    private void existing(TraitDefinition... docs) {
        when(traits.findByCampaignIdIsNull()).thenReturn(List.of(docs));
    }

    private TraitDefinition saved() {
        ArgumentCaptor<TraitDefinition> c = ArgumentCaptor.forClass(TraitDefinition.class);
        verify(traits).save(c.capture());
        return c.getValue();
    }

    @Test
    void casaPorNomeMantendoId() {
        TraitDefinition d = doc("Ossagem", "velha");
        existing(d);
        sync.sync(List.of(entry("Ossagem", "nova", "OSSAGEM")), List.of());
        assertThat(saved().getId()).isEqualTo(d.getId());
        assertThat(d.getKey()).isEqualTo("OSSAGEM");
        assertThat(d.getDescription()).isEqualTo("nova");
    }

    @Test
    void naoTocaSeSeedHashIgual() {
        TraitPayload p = entry("Ossagem", "do arquivo", "OSSAGEM");
        TraitDefinition d = doc("Ossagem", "editada na tela");
        d.setKey("OSSAGEM");
        d.setSeedHash(sync.seedHash(p));
        existing(d);
        sync.sync(List.of(p), List.of());
        verify(traits, never()).save(any());
        verify(backups, never()).save(any());
    }

    @Test
    void backupAntesDeSobrescrever() {
        TraitDefinition d = doc("Ossagem", "editada na tela");
        d.setKey("OSSAGEM");
        d.setSeedHash("hash-antigo");
        existing(d);
        List<String> backedUp = new ArrayList<>();
        when(backups.save(any())).thenAnswer(i -> {
            TraitDefinitionBackup b = i.getArgument(0);
            backedUp.add(b.getDocument().getDescription());
            return b;
        });
        TraitPayload p = entry("Ossagem", "do arquivo", "OSSAGEM");
        sync.sync(List.of(p), List.of());
        InOrder order = inOrder(backups, traits);
        order.verify(backups).save(any());
        order.verify(traits).save(d);
        assertThat(backedUp).containsExactly("editada na tela");
        assertThat(d.getVersion()).isEqualTo(4);
        assertThat(d.getSeedHash()).isEqualTo(sync.seedHash(p));
    }

    @Test
    void semMudancaSoGravaHash() {
        TraitDefinition d = doc("Ossagem", "igual");
        existing(d);
        sync.sync(List.of(entry("Ossagem", "igual", "OSSAGEM")), List.of());
        assertThat(saved().getVersion()).isEqualTo(3);
        assertThat(d.getKey()).isEqualTo("OSSAGEM");
        assertThat(d.getSeedHash()).isNotBlank();
        verify(backups, never()).save(any());
    }

    @Test
    void novoInsereVersao1() {
        existing();
        sync.sync(List.of(entry("Ossagem", "d", "OSSAGEM")), List.of());
        assertThat(saved().getVersion()).isEqualTo(1);
    }

    @Test
    void retiradoViraRetiredSemNumero() {
        TraitDefinition d = doc("Kasoku", "d");
        existing(d);
        sync.sync(List.of(), List.of(Map.of("name", "Kasoku", "rarity", "RARE")));
        assertThat(saved().isRetired()).isTrue();
        assertThat(d.getRollNumber()).isNull();
        verify(backups).save(any());
        verify(traits, never()).delete(any());
        verify(traits, never()).deleteById(any());
    }

    @Test
    void retiradoComChaveTambemSai() {
        TraitDefinition d = doc("Filho do Sol", "d");
        d.setKey("FILHO_DO_SOL");
        existing(d);
        sync.sync(List.of(), List.of(Map.of("name", "Filho do Sol", "rarity", d.getRarity().name())));
        assertThat(saved().isRetired()).isTrue();
    }

    @Test
    void naoApagaGlobalDesconhecido() {
        existing(doc("Criado na tela", "d"));
        sync.sync(List.of(), List.of(Map.of("name", "Kasoku", "rarity", "RARE")));
        verify(traits, never()).save(any());
        verify(traits, never()).delete(any());
        verify(traits, never()).deleteById(any());
    }

    private CharacterTrait owned(UUID traitId, String name) {
        CharacterTrait t = CharacterTrait.builder().traitId(traitId).name(name).rarity(TraitRarity.RARE).build();
        when(characterTraits.findByTraitKeyIsNull()).thenReturn(List.of(t));
        return t;
    }

    @Test
    void backfillPorTraitId() {
        TraitDefinition d = doc("Ossagem", "d");
        d.setKey("OSSAGEM");
        CharacterTrait t = owned(d.getId(), "Nome antigo");
        when(traits.findById(d.getId())).thenReturn(Optional.of(d));
        sync.backfill(Set.of("OSSAGEM"));
        assertThat(t.getTraitKey()).isEqualTo("OSSAGEM");
        verify(characterTraits).save(t);
    }

    @Test
    void backfillPorNomeSemTraitId() {
        TraitDefinition d = doc("Ossagem", "d");
        d.setKey("OSSAGEM");
        existing(d);
        CharacterTrait t = owned(null, "ossagem");
        sync.backfill(Set.of("OSSAGEM"));
        assertThat(t.getTraitKey()).isEqualTo("OSSAGEM");
    }

    @Test
    void backfillIgnoraHomonimoDeCampanha() {
        TraitDefinition local = doc("Ossagem", "d");
        local.setCampaignId(UUID.randomUUID());
        CharacterTrait t = owned(local.getId(), "Ossagem");
        when(traits.findById(local.getId())).thenReturn(Optional.of(local));
        sync.backfill(Set.of("OSSAGEM"));
        assertThat(t.getTraitKey()).isNull();
        verify(characterTraits, never()).save(any());
    }
}
