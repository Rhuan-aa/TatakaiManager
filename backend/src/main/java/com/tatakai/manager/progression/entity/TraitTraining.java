package com.tatakai.manager.progression.entity;

import com.tatakai.manager.catalog.entity.TraitCategory;
import com.tatakai.manager.catalog.entity.TraitRarity;
import com.tatakai.manager.sheet.entity.CharacterSheet;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Pontos de treino acumulados num Traço ou Spec (livro, "Traços e Specs"). `fromRarity` nulo = Aquisição; com traço da
 * ficha (`characterTraitId`) é uma evolução de raridade. A evolução só acontece quando o Mestre confirma o Requisito.
 */
@Entity
@Table(name = "trait_trainings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TraitTraining {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sheet_id", nullable = false)
    private CharacterSheet sheet;

    @Column(name = "character_trait_id")
    private UUID characterTraitId;

    @Column(length = 100, nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 20)
    private TraitCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_rarity", length = 20)
    private TraitRarity fromRarity;

    @Column(nullable = false)
    private int points;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
