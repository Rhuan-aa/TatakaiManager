package com.tatakai.manager.catalog.repository;

import com.tatakai.manager.catalog.entity.TraitDefinitionBackup;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.UUID;

public interface TraitDefinitionBackupRepository extends MongoRepository<TraitDefinitionBackup, UUID> {
}
