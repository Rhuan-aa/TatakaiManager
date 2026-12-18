package com.tatakai.manager.catalog.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Item criado pelo Mestre numa campanha (arma, equipamento ou consumível). `def` tem o formato do Def do catálogo do tipo. */
@Document(collection = "customCatalogItems")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CustomCatalogItem {

    @Id
    private UUID id;

    private UUID campaignId;

    private CatalogItemKind kind;

    /** Chave usada pelo inventário (`c-<uuid>`); nunca colide com as do livro. */
    private String key;

    private Map<String, Object> def;

    private Instant createdAt;
}
