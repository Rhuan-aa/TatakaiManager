package com.tatakai.manager.catalog;

import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.catalog.entity.CatalogItemKind;
import com.tatakai.manager.catalog.entity.CustomCatalogItem;
import com.tatakai.manager.catalog.exception.InvalidCatalogItemException;
import com.tatakai.manager.catalog.repository.CustomCatalogItemRepository;
import com.tatakai.manager.catalog.service.ConsumableCatalog;
import com.tatakai.manager.catalog.service.CustomItemService;
import com.tatakai.manager.catalog.service.EquipmentCatalog;
import com.tatakai.manager.catalog.service.WeaponCatalog;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Itens do catálogo criados pelo Mestre")
class CustomItemServiceTest {

    private final CustomCatalogItemRepository repo = mock(CustomCatalogItemRepository.class);
    private final CampaignMemberRepository members = mock(CampaignMemberRepository.class);
    private final CustomItemService service = new CustomItemService(repo, members);
    private final UUID cid = UUID.randomUUID();
    private final UUID uid = UUID.randomUUID();

    private void master() {
        when(members.existsByCampaignIdAndUserIdAndRole(cid, uid, Role.MASTER)).thenReturn(true);
    }

    @Test
    @DisplayName("Arma com tipo de dano, dado e propriedades vira Def e é achada pela chave c-…")
    void weaponRoundTrip() {
        master();
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        var saved = service.create(cid, uid, CatalogItemKind.WEAPON, Map.of("name", "Katana Rubra", "group", "MELEE",
                "weaponClass", "Espadas", "dice", "2d6", "damageType", "SLASH", "reach", "MEDIO", "light", true, "notes", "Brilha"));
        assertThat(saved.getKey()).startsWith("c-");
        when(repo.findByKey(saved.getKey())).thenReturn(Optional.of(saved));

        var w = service.find(CatalogItemKind.WEAPON, saved.getKey(), WeaponCatalog.Def.class).orElseThrow();
        assertThat(w.name()).isEqualTo("Katana Rubra");
        assertThat(w.dice()).isEqualTo("2d6");
        assertThat(w.damageType()).isEqualTo("SLASH");
        assertThat(w.light()).isTrue();
        assertThat(w.martialType()).isEqualTo("Lâmina");
        assertThat(service.find(CatalogItemKind.EQUIPMENT, saved.getKey(), EquipmentCatalog.Def.class)).isEmpty();
    }

    @Test
    @DisplayName("Equipamento guarda redução por tipo; consumível exige o uso")
    void equipmentAndConsumable() {
        master();
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        var e = service.create(cid, uid, CatalogItemKind.EQUIPMENT, Map.of("name", "Colete", "kind", "PROTECTION",
                "protection", Map.of("BLUNT", 2, "SLASH", 1), "cover", List.of("TRONCO"), "category", "LIGHT"));
        assertThat(e.getDef().get("protection")).isEqualTo(Map.of("BLUNT", 2, "SLASH", 1));
        assertThatThrownBy(() -> service.create(cid, uid, CatalogItemKind.CONSUMABLE, Map.of("name", "Poção")))
                .isInstanceOf(InvalidCatalogItemException.class);
        assertThat(service.create(cid, uid, CatalogItemKind.CONSUMABLE, Map.of("name", "Poção", "use", "SELF")).getDef().get("use")).isEqualTo("SELF");
    }

    @Test
    @DisplayName("Valida dado, tipo de dano, nome e HTML")
    void validation() {
        master();
        var base = Map.<String, Object>of("name", "X", "group", "MELEE", "reach", "CURTO", "dice", "1d6");
        assertThatThrownBy(() -> service.create(cid, uid, CatalogItemKind.WEAPON, merge(base, "dice", "forte")))
                .isInstanceOf(InvalidCatalogItemException.class);
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        service.create(cid, uid, CatalogItemKind.WEAPON, merge(base, "dice", "2d6 + 1d4 + 3 + FOR - 1"));
        assertThatThrownBy(() -> service.create(cid, uid, CatalogItemKind.WEAPON, merge(base, "dice", "3+FOR")))
                .isInstanceOf(InvalidCatalogItemException.class);
        assertThatThrownBy(() -> service.create(cid, uid, CatalogItemKind.WEAPON, merge(base, "dice", "1d8-1d4")))
                .isInstanceOf(InvalidCatalogItemException.class);
        assertThatThrownBy(() -> service.create(cid, uid, CatalogItemKind.WEAPON, merge(base, "damageType", "ACID")))
                .isInstanceOf(InvalidCatalogItemException.class);
        assertThatThrownBy(() -> service.create(cid, uid, CatalogItemKind.WEAPON, merge(base, "name", "<b>x</b>")))
                .isInstanceOf(InvalidCatalogItemException.class);
        assertThatThrownBy(() -> service.create(cid, uid, CatalogItemKind.WEAPON, merge(base, "name", " ")))
                .isInstanceOf(InvalidCatalogItemException.class);
    }

    @Test
    @DisplayName("Só o Mestre cria; membro lista; de fora não vê")
    void permissions() {
        assertThatThrownBy(() -> service.create(cid, uid, CatalogItemKind.WEAPON, Map.of("name", "x")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.listRaw(cid, uid)).isInstanceOf(AccessDeniedException.class);
        when(members.existsByCampaignIdAndUserId(cid, uid)).thenReturn(true);
        when(repo.findByCampaignIdAndKind(any(), any())).thenReturn(List.of(CustomCatalogItem.builder().build()));
        assertThat(service.listRaw(cid, uid)).hasSize(CatalogItemKind.values().length);
    }

    @Test
    @DisplayName("Os catálogos do livro enxergam o item custom pelo find")
    void catalogsFallBack() {
        master();
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        var saved = service.create(cid, uid, CatalogItemKind.WEAPON, Map.of("name", "Lança", "group", "MELEE", "reach", "LONGO", "dice", "1d8"));
        when(repo.findByKey(saved.getKey())).thenReturn(Optional.of(saved));
        var weapons = new WeaponCatalog();
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(weapons, "setCustom", service);
        assertThat(weapons.find(saved.getKey())).isPresent();
        // Ficha, rolagens e combate criam o catálogo com `new`: também precisam enxergar o item do Mestre
        assertThat(new WeaponCatalog().find(saved.getKey())).isPresent();
        assertThat(weapons.find("c-nao-existe")).isEmpty();
        assertThat(new ConsumableCatalog().find(saved.getKey())).isEmpty();
    }

    private static Map<String, Object> merge(Map<String, Object> base, String k, Object v) {
        var m = new java.util.HashMap<>(base);
        m.put(k, v);
        return m;
    }

    @Test
    @DisplayName("Spec do Mestre: raridade, descrição e efeito em texto; o SpecCatalog acha pela chave")
    void customSpec() {
        master();
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        var saved = service.create(cid, uid, CatalogItemKind.SPEC, Map.of("name", "Punho de Ferro", "rarity", "RARE",
                "description", "Treino em poste.", "effect", "+1 no soco."));
        when(repo.findByKey(saved.getKey())).thenReturn(Optional.of(saved));

        var d = service.find(CatalogItemKind.SPEC, saved.getKey(), com.tatakai.manager.catalog.service.SpecCatalog.Def.class).orElseThrow();
        assertThat(d.rarity()).isEqualTo("RARE");
        assertThat(d.description()).isEqualTo("Treino em poste.");
        assertThat(d.effects()).containsExactly(Map.of("name", "", "text", "+1 no soco."));
        for (var bad : List.of(Map.<String, Object>of("name", "X", "rarity", "ULTRA", "effect", "a"),
                Map.<String, Object>of("name", "X", "rarity", "RARE"),
                Map.<String, Object>of("name", "Calos de Operário", "rarity", "RARE", "effect", "a"))) {
            assertThatThrownBy(() -> service.create(cid, uid, CatalogItemKind.SPEC, bad)).isInstanceOf(InvalidCatalogItemException.class);
        }
    }
}
