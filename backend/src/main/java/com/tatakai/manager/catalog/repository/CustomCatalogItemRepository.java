package com.tatakai.manager.catalog.repository;

import com.tatakai.manager.catalog.entity.CatalogItemKind;
import com.tatakai.manager.catalog.entity.CustomCatalogItem;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomCatalogItemRepository extends MongoRepository<CustomCatalogItem, UUID> {
    List<CustomCatalogItem> findByCampaignIdAndKind(UUID campaignId, CatalogItemKind kind);

    Optional<CustomCatalogItem> findByKey(String key);
}
