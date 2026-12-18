package com.tatakai.manager.progression;

import com.tatakai.manager.catalog.entity.TraitCategory;
import com.tatakai.manager.catalog.entity.TraitRarity;
import com.tatakai.manager.progression.entity.TraitTraining;
import com.tatakai.manager.progression.repository.TraitTrainingRepository;
import com.tatakai.manager.progression.service.TraitTrainingService;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.timeskip.entity.Booking;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TraitTrainingServiceTest {
    private final TraitTrainingRepository repo = mock(TraitTrainingRepository.class);
    private final List<TraitTraining> saved = new ArrayList<>();
    private TraitTrainingService service;
    private CharacterSheet sheet;
    private CharacterTrait trait;

    @BeforeEach
    void setUp() {
        service = new TraitTrainingService(repo, mock(com.tatakai.manager.sheet.service.SheetActivityLogService.class));
        trait = CharacterTrait.builder().id(UUID.randomUUID()).name("Mãos Rápidas").rarity(TraitRarity.COMMON)
                .category(TraitCategory.PHYSICAL).build();
        sheet = CharacterSheet.builder().id(UUID.randomUUID()).traits(new ArrayList<>(List.of(trait))).build();
        when(repo.save(any())).thenAnswer(i -> { TraitTraining t = i.getArgument(0); if (!saved.contains(t)) saved.add(t); return t; });
        when(repo.findBySheetIdAndCharacterTraitId(any(), any())).thenAnswer(i -> saved.stream()
                .filter(t -> i.getArgument(1).equals(t.getCharacterTraitId())).findFirst());
        when(repo.findBySheetIdAndNameIgnoreCase(any(), any())).thenAnswer(i -> saved.stream()
                .filter(t -> t.getCharacterTraitId() == null && t.getName().equalsIgnoreCase(i.getArgument(1))).findFirst());
    }

    private Booking booking(UUID traitId, String name) {
        return Booking.builder().characterTraitId(traitId).description(name).build();
    }

    @Test
    void custoPorRaridade() {
        assertThat(TraitTrainingService.cost(null)).isEqualTo(5);
        assertThat(TraitTrainingService.cost(TraitRarity.COMMON)).isEqualTo(6);
        assertThat(TraitTrainingService.cost(TraitRarity.RARE)).isEqualTo(8);
        assertThat(TraitTrainingService.cost(TraitRarity.EPIC)).isEqualTo(10);
        assertThat(TraitTrainingService.cost(TraitRarity.LEGENDARY)).isNull();
    }

    @Test
    void acumulaPontosEAvisaQuandoPronto() {
        var r1 = service.apply(sheet, booking(trait.getId(), null), 4);
        assertThat(r1.note()).contains("4/6");
        assertThat(r1.mental()).isFalse();
        var r2 = service.apply(sheet, booking(trait.getId(), null), 3);
        assertThat(r2.note()).contains("pronto");
        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).getPoints()).isEqualTo(7);
    }

    @Test
    void specNovaPorNomeComecaDaAquisicao() {
        var r = service.apply(sheet, booking(null, "Pegada de Aço"), 2);
        assertThat(r.note()).contains("2/5");
        assertThat(saved.get(0).getFromRarity()).isNull();
        assertThat(saved.get(0).getName()).isEqualTo("Pegada de Aço");
    }

    @Test
    void traoIndisponivelNaoGeraPontos() {
        assertThat(service.apply(sheet, booking(UUID.randomUUID(), null), 2)).isNull();
        assertThat(service.apply(sheet, booking(null, " "), 2)).isNull();
        assertThat(saved).isEmpty();
    }

    @Test
    void evoluirExigePontosESobeARaridade() {
        service.apply(sheet, booking(trait.getId(), null), 6);
        TraitTraining t = saved.get(0);
        t.setSheet(sheet);
        service.evolve(t);
        assertThat(trait.getRarity()).isEqualTo(TraitRarity.RARE);
        assertThat(t.getFromRarity()).isEqualTo(TraitRarity.RARE);
        assertThat(t.getPoints()).isZero();
    }
}
