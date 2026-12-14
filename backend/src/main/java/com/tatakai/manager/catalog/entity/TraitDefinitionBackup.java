package com.tatakai.manager.catalog.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.UUID;

/** Versão de um traço global salva antes de o traits.json sobrescrevê-la. */
@Document(collection = "traitDefinitionBackups")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TraitDefinitionBackup {
    @Id
    private UUID id;
    private UUID traitId;
    private String name;
    private Instant backedUpAt;
    private String reason;
    private TraitDefinition document;
}
