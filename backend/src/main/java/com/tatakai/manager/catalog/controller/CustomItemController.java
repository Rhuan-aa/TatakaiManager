package com.tatakai.manager.catalog.controller;

import com.tatakai.manager.catalog.entity.CatalogItemKind;
import com.tatakai.manager.catalog.entity.CustomCatalogItem;
import com.tatakai.manager.catalog.service.CustomItemService;
import com.tatakai.manager.shared.security.AuthenticatedUser;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Itens do catálogo criados pelo Mestre na campanha (armas, equipamentos e consumíveis). */
@RestController
@RequestMapping("/campaigns/{campaignId}/catalog/custom-items")
public class CustomItemController {

    public record ItemBody(CatalogItemKind kind, Map<String, Object> def) { }

    public record ItemResponse(UUID id, CatalogItemKind kind, String key, Map<String, Object> def) {
        static ItemResponse of(CustomCatalogItem i) {
            return new ItemResponse(i.getId(), i.getKind(), i.getKey(), i.getDef());
        }
    }

    private final CustomItemService service;

    public CustomItemController(CustomItemService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<ItemResponse>> list(@PathVariable UUID campaignId) {
        return ResponseEntity.ok(service.listRaw(campaignId, AuthenticatedUser.id()).stream().map(ItemResponse::of).toList());
    }

    @PostMapping
    public ResponseEntity<ItemResponse> create(@PathVariable UUID campaignId, @RequestBody ItemBody body) {
        if (body.kind() == null) throw new com.tatakai.manager.catalog.exception.InvalidCatalogItemException("Escolha o tipo do item");
        return ResponseEntity.status(201).body(ItemResponse.of(service.create(campaignId, AuthenticatedUser.id(), body.kind(), body.def())));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ItemResponse> update(@PathVariable UUID campaignId, @PathVariable UUID id, @RequestBody ItemBody body) {
        return ResponseEntity.ok(ItemResponse.of(service.update(campaignId, AuthenticatedUser.id(), id, body.def())));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID campaignId, @PathVariable UUID id) {
        service.delete(campaignId, AuthenticatedUser.id(), id);
        return ResponseEntity.noContent().build();
    }
}
