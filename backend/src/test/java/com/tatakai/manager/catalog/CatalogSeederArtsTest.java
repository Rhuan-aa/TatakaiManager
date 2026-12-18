package com.tatakai.manager.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tatakai.manager.catalog.entity.MartialArt;
import com.tatakai.manager.catalog.repository.ClanRepository;
import com.tatakai.manager.catalog.repository.FightMilestoneRepository;
import com.tatakai.manager.catalog.repository.InstinctRepository;
import com.tatakai.manager.catalog.repository.MartialArtRepository;
import com.tatakai.manager.catalog.repository.TraitDefinitionRepository;
import com.tatakai.manager.catalog.service.CatalogSeeder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("Seed de artes: acrescenta as que faltam em bancos existentes")
class CatalogSeederArtsTest {

    private final MartialArtRepository arts = mock(MartialArtRepository.class);
    private final CatalogSeeder seeder = new CatalogSeeder(mock(TraitDefinitionRepository.class), mock(ClanRepository.class),
            new ObjectMapper(), arts, mock(InstinctRepository.class), mock(FightMilestoneRepository.class));

    @Test
    @DisplayName("banco só com Boxe recebe as demais, sem duplicar nem sobrescrever o Boxe")
    void addsOnlyMissing() {
        when(arts.findByCampaignIdIsNull()).thenReturn(List.of(MartialArt.builder().name("Boxe").build()));

        seeder.seedArts();

        var cap = ArgumentCaptor.forClass(MartialArt.class);
        verify(arts, atLeastOnce()).save(cap.capture());
        assertThat(cap.getAllValues()).extracting(MartialArt::getName)
                .contains("Morte Branca", "Arte da Espada de Lâmina Cega").doesNotContain("Boxe");
    }

    @Test
    @DisplayName("com todas presentes, não salva nada")
    void noopWhenComplete() throws Exception {
        var all = new ObjectMapper().readTree(new org.springframework.core.io.ClassPathResource("catalog/arts.json").getInputStream());
        var have = new java.util.ArrayList<MartialArt>();
        all.forEach(n -> have.add(MartialArt.builder().name(n.get("name").asText()).build()));
        when(arts.findByCampaignIdIsNull()).thenReturn(have);

        seeder.seedArts();

        verify(arts, never()).save(any());
    }
}
