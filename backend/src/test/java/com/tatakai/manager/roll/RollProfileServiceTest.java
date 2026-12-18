package com.tatakai.manager.roll;

import com.tatakai.manager.catalog.repository.MartialArtRepository;
import com.tatakai.manager.combat.entity.BasicAttack;
import com.tatakai.manager.martial.repository.CharacterTechniqueRepository;
import com.tatakai.manager.roll.service.RollProfileService;
import com.tatakai.manager.roll.service.RollProfileService.Calc;
import com.tatakai.manager.roll.service.RollProfileService.Opts;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.InventoryItem;
import com.tatakai.manager.sheet.entity.ItemLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class RollProfileServiceTest {

    @Mock CharacterTechniqueRepository techniqueRepository;
    @Mock MartialArtRepository martialArtRepository;

    private CharacterSheet sheet() {
        return CharacterSheet.builder().id(UUID.randomUUID()).str(30).dex(30).inventory(new ArrayList<>()).build();
    }

    @Test
    @DisplayName("Ataques básicos desarmados (inclusive Empurrão/Agarrão) custam 1 SP no perfil")
    void basicosDesarmadosCustamUmSp() {
        var service = new RollProfileService(techniqueRepository, martialArtRepository, new com.tatakai.manager.trait.service.TraitRegistry(java.util.List.of()));
        CharacterSheet sheet = sheet();
        for (BasicAttack b : BasicAttack.values()) {
            if (!b.unarmed()) continue;
            Calc c = service.basic(sheet, b, Opts.NONE);
            assertThat(c.spCost()).as(b.name()).isEqualTo(1);
            assertThat(RollProfileService.toResponse(c).spCost()).as(b.name()).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("1.5: técnica de Reação na ficha vira teste de reação (DES + Reforço + Acerto), sem dano; Preparação fica de fora")
    void tecnicaDeReacaoNaFicha() {
        var service = new RollProfileService(techniqueRepository, martialArtRepository, new com.tatakai.manager.trait.service.TraitRegistry(java.util.List.of()));
        CharacterSheet sheet = sheet();
        var reforco = new com.tatakai.manager.catalog.entity.AssemblyItem();
        reforco.setModule("Reforço");
        reforco.setLabel("Reforço +2 em Esquiva");
        reforco.setKind(com.tatakai.manager.catalog.entity.AssemblyItemKind.MODULE);
        reforco.setQty(1);
        var variation = new com.tatakai.manager.catalog.entity.AssemblyVariation();
        variation.setName("Aú");
        variation.setCore(com.tatakai.manager.catalog.entity.TechniqueCore.REACTION);
        variation.setItems(List.of(reforco));
        var cat = new com.tatakai.manager.catalog.entity.ArtTechnique();
        cat.setName("Aú");
        cat.setVariations(List.of(variation));
        var prep = new com.tatakai.manager.catalog.entity.AssemblyVariation();
        prep.setName("Guarda");
        prep.setCore(com.tatakai.manager.catalog.entity.TechniqueCore.PREPARATION);
        var catPrep = new com.tatakai.manager.catalog.entity.ArtTechnique();
        catPrep.setName("Guarda");
        catPrep.setVariations(List.of(prep));
        var au = com.tatakai.manager.martial.entity.CharacterTechnique.builder().id(UUID.randomUUID()).sheet(sheet)
                .kind(com.tatakai.manager.catalog.entity.MoveKind.TECHNIQUE)
                .state(com.tatakai.manager.martial.entity.TechniqueState.ACTIVE).name("Aú").techniqueAssembly(cat)
                .bonuses(List.of(com.tatakai.manager.martial.entity.MasteryBonus.HIT)).build();
        var guarda = com.tatakai.manager.martial.entity.CharacterTechnique.builder().id(UUID.randomUUID()).sheet(sheet)
                .kind(com.tatakai.manager.catalog.entity.MoveKind.TECHNIQUE)
                .state(com.tatakai.manager.martial.entity.TechniqueState.ACTIVE).name("Guarda").techniqueAssembly(catPrep).build();
        org.mockito.Mockito.when(techniqueRepository.findBySheetIdOrderByCreatedAt(sheet.getId())).thenReturn(List.of(au, guarda));

        List<Calc> all = service.list(sheet);
        Calc c = all.stream().filter(x -> "Aú".equals(x.name())).findFirst().orElseThrow();
        assertThat(all).noneMatch(x -> "Guarda".equals(x.name()));
        assertThat(c.dice()).isNull();
        assertThat(c.hit()).extracting(p -> p.source()).contains("DES", "Reforço (Aú)", "Bonificação HIT (Aú)");
        assertThat(c.hit()).filteredOn(p -> p.source().equals("Reforço (Aú)")).singleElement()
                .satisfies(p -> assertThat(p.value()).isEqualTo(2));
    }

    @Test
    @DisplayName("Variáveis da equação: mods de atributo, Peso, Fama (com ajuste) e Calor resolvidos no servidor")
    void variaveisDaEquacao() {
        var service = new RollProfileService(techniqueRepository, martialArtRepository, new com.tatakai.manager.trait.service.TraitRegistry(java.util.List.of()));
        CharacterSheet sheet = sheet();
        sheet.setFame(com.tatakai.manager.sheet.entity.FameLevel.values()[1]);
        sheet.setFameAdjustment(1);
        sheet.setHeat(4);
        sheet.setHeatAdjustment(1);

        var v = service.variables(sheet);

        assertThat(v.get(com.tatakai.manager.roll.entity.RollVariable.STR))
                .isEqualTo(com.tatakai.manager.roll.service.rules.RollRules.modOrZero(sheet.getAttribute(com.tatakai.manager.sheet.entity.Attribute.STR)));
        assertThat(v.get(com.tatakai.manager.roll.entity.RollVariable.FAME))
                .isEqualTo(sheet.getFame().modifier() + 1);
        assertThat(v.get(com.tatakai.manager.roll.entity.RollVariable.HEAT)).isEqualTo(3); // Visado +2 e ajuste +1
        assertThat(v).containsKeys(com.tatakai.manager.roll.entity.RollVariable.WEIGHT,
                com.tatakai.manager.roll.entity.RollVariable.FATIGUE_PHYSICAL);
    }

    @Test
    @DisplayName("Ataque com arma custa 1 SP")
    void armaCustaUmSp() {
        var service = new RollProfileService(techniqueRepository, martialArtRepository, new com.tatakai.manager.trait.service.TraitRegistry(java.util.List.of()));
        CharacterSheet sheet = sheet();
        InventoryItem garrafa = InventoryItem.builder().id(UUID.randomUUID()).sheet(sheet).name("Garrafa")
                .quantity(1).weaponKey("GARRAFA").location(ItemLocation.HAND).build();
        sheet.setInventory(List.of(garrafa));
        assertThat(service.weaponOf(sheet, garrafa.getId(), null, Opts.NONE).spCost()).isEqualTo(1);
    }
}
