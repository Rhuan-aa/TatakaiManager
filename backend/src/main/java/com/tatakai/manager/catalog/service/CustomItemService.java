package com.tatakai.manager.catalog.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.catalog.entity.CatalogItemKind;
import com.tatakai.manager.catalog.entity.CustomCatalogItem;
import com.tatakai.manager.catalog.exception.CatalogItemNotFoundException;
import com.tatakai.manager.catalog.exception.InvalidCatalogItemException;
import com.tatakai.manager.catalog.repository.CustomCatalogItemRepository;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Itens que o Mestre cria no catálogo da campanha. Cada tipo tem os campos do próprio Def (arma: dano, tipo de dano,
 * alcance, propriedades; equipamento: redução por tipo e partes cobertas; consumível: uso e efeito). Os catálogos do
 * livro consultam {@link #find} quando a chave é `c-…`, então combate, inventário e imagens tratam o item como qualquer outro.
 */
@Service
public class CustomItemService {

    public static final String PREFIX = "c-";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> WEAPON_GROUPS = Set.of("IMPROVISED", "ACADEMY", "MELEE", "AUGMENT", "THROWN", "RANGED", "FIREARM");
    private static final Set<String> DAMAGE = Set.of("BLUNT", "SLASH", "PIERCE", "FIRE");
    private static final Set<String> REACH = Set.of("CURTO", "MEDIO", "LONGO", "ARREMESSO", "DISPARO");
    private static final Set<String> EQUIP_KINDS = Set.of("PROTECTION", "COMPETITION", "ACADEMY", "TOOL", "CLOTHING");
    private static final Set<String> USES = Set.of("SELF", "ALLY", "OFFENSIVE", "AMMO", "NONE", "MAJOR");
    private static final Set<String> RARITIES = Set.of("GENERIC", "COMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE");
    private static final java.util.regex.Pattern DICE = java.util.regex.Pattern.compile(
            "^\\d{1,2}d\\d{1,3}(\\+\\d{1,2}d\\d{1,3}|[+-](\\d{1,3}|FOR|DES|CON|INT|CAR|MEN|TAL|PESO))*$",
            java.util.regex.Pattern.CASE_INSENSITIVE);

    private final CustomCatalogItemRepository repository;
    private final CampaignMemberRepository members;
    private final Map<String, Optional<CustomCatalogItem>> cache = new ConcurrentHashMap<>();

    public CustomItemService(CustomCatalogItemRepository repository, CampaignMemberRepository members) {
        this.repository = repository;
        this.members = members;
    }

    /** Definição do item custom como o Def do tipo (nulo se a chave não for custom ou não existir). */
    public <T> Optional<T> find(CatalogItemKind kind, String key, Class<T> type) {
        if (key == null || !key.startsWith(PREFIX)) return Optional.empty();
        return cache.computeIfAbsent(key, repository::findByKey)
                .filter(i -> i.getKind() == kind)
                .map(i -> MAPPER.convertValue(i.getDef(), type));
    }

    /** Itens do tipo na campanha, já no formato do Def (para juntar à lista do livro). */
    public <T> List<T> list(UUID campaignId, CatalogItemKind kind, Class<T> type, UUID userId) {
        requireMember(campaignId, userId);
        return repository.findByCampaignIdAndKind(campaignId, kind).stream()
                .map(i -> MAPPER.convertValue(i.getDef(), type)).toList();
    }

    public List<CustomCatalogItem> listRaw(UUID campaignId, UUID userId) {
        requireMember(campaignId, userId);
        return java.util.Arrays.stream(CatalogItemKind.values())
                .flatMap(k -> repository.findByCampaignIdAndKind(campaignId, k).stream()).toList();
    }

    public CustomCatalogItem create(UUID campaignId, UUID userId, CatalogItemKind kind, Map<String, Object> def) {
        requireMaster(campaignId, userId);
        String key = PREFIX + UUID.randomUUID();
        var item = CustomCatalogItem.builder().id(UUID.randomUUID()).campaignId(campaignId).kind(kind).key(key)
                .def(clean(kind, def, key)).createdAt(Instant.now()).build();
        return repository.save(item);
    }

    public CustomCatalogItem update(UUID campaignId, UUID userId, UUID id, Map<String, Object> def) {
        requireMaster(campaignId, userId);
        var item = load(campaignId, id);
        item.setDef(clean(item.getKind(), def, item.getKey()));
        cache.remove(item.getKey());
        return repository.save(item);
    }

    public void delete(UUID campaignId, UUID userId, UUID id) {
        requireMaster(campaignId, userId);
        var item = load(campaignId, id);
        cache.remove(item.getKey());
        repository.delete(item);
    }

    private CustomCatalogItem load(UUID campaignId, UUID id) {
        return repository.findById(id).filter(i -> campaignId.equals(i.getCampaignId()))
                .orElseThrow(() -> new CatalogItemNotFoundException("Item não encontrado"));
    }

    private void requireMember(UUID campaignId, UUID userId) {
        if (!members.existsByCampaignIdAndUserId(campaignId, userId)) throw new AccessDeniedException("Você não é membro desta campanha");
    }

    private void requireMaster(UUID campaignId, UUID userId) {
        if (!members.existsByCampaignIdAndUserIdAndRole(campaignId, userId, Role.MASTER)) {
            throw new AccessDeniedException("Só o Mestre cria itens do catálogo");
        }
    }

    /** Valida os campos do tipo e devolve o Def com a chave forçada. Campos desconhecidos são descartados. */
    Map<String, Object> clean(CatalogItemKind kind, Map<String, Object> raw, String key) {
        if (raw == null) throw new InvalidCatalogItemException("Item vazio");
        Map<String, Object> def = new LinkedHashMap<>();
        raw.forEach((k, v) -> { if (v != null && !(v instanceof String s && s.isBlank())) def.put(k, v); });
        def.put("key", key);
        String name = str(def, "name");
        if (name == null || name.length() > 100) throw new InvalidCatalogItemException("Informe o nome do item (até 100 caracteres)");
        for (var e : def.entrySet()) {
            if (e.getValue() instanceof String s && (s.contains("<") || s.contains(">")) || (e.getValue() instanceof String s2 && s2.length() > 2000)) {
                throw new InvalidCatalogItemException("Campo '" + e.getKey() + "' inválido");
            }
        }
        def.putIfAbsent("price", "—");
        def.putIfAbsent("access", "Definido pelo Mestre");
        switch (kind) {
            case WEAPON -> {
                oneOf(def, "group", WEAPON_GROUPS, true);
                oneOf(def, "damageType", DAMAGE, false);
                oneOf(def, "reach", REACH, true);
                dice(def, "dice");
                dice(def, "diceTwoHands");
                if (def.get("dice") == null && !"AUGMENT".equals(def.get("group"))) throw new InvalidCatalogItemException("Informe o dano (ex.: 1d8)");
                if ("FIREARM".equals(def.get("group"))) def.putIfAbsent("damageType", "PIERCE");
            }
            case EQUIPMENT -> {
                oneOf(def, "kind", EQUIP_KINDS, true);
                if (def.get("protection") instanceof Map<?, ?> p) {
                    p.forEach((t, v) -> {
                        if (!(v instanceof Number n) || n.intValue() < 0 || n.intValue() > 99) throw new InvalidCatalogItemException("Redução inválida em " + t);
                    });
                }
            }
            case CONSUMABLE -> {
                oneOf(def, "use", USES, true);
                def.putIfAbsent("group", "TACTICAL");
            }
            case SPEC -> {
                oneOf(def, "rarity", RARITIES, true);
                String effect = str(def, "effect");
                if (effect == null) throw new InvalidCatalogItemException("Informe o efeito da Spec");
                if (new SpecCatalog().all().stream().anyMatch(s -> s.name().equalsIgnoreCase(name))) {
                    throw new InvalidCatalogItemException("Já existe uma Spec do livro com esse nome");
                }
                def.put("effects", List.of(Map.of("name", "", "text", effect)));
            }
        }
        try { // precisa caber no Def do tipo
            switch (kind) {
                case WEAPON -> MAPPER.convertValue(def, WeaponCatalog.Def.class);
                case EQUIPMENT -> MAPPER.convertValue(def, EquipmentCatalog.Def.class);
                case CONSUMABLE -> MAPPER.convertValue(def, ConsumableCatalog.Def.class);
                case SPEC -> MAPPER.convertValue(def, SpecCatalog.Def.class);
            }
        } catch (IllegalArgumentException e) {
            throw new InvalidCatalogItemException("Campos do item incompatíveis com o tipo");
        }
        return def;
    }

    private static String str(Map<String, Object> d, String k) {
        return d.get(k) instanceof String s && !s.isBlank() ? s.strip() : null;
    }

    private static void oneOf(Map<String, Object> d, String k, Set<String> allowed, boolean required) {
        String v = str(d, k);
        if (v == null ? required : !allowed.contains(v)) throw new InvalidCatalogItemException("Valor inválido em '" + k + "'");
    }

    private static void dice(Map<String, Object> d, String k) {
        String v = str(d, k);
        if (v != null && !DICE.matcher(v.replace(" ", "")).matches()) throw new InvalidCatalogItemException("Dano inválido em '" + k + "' (comece por um dado: 1d8, 2d6+3+FOR, 1d10+1d4+PESO)");
    }
}
