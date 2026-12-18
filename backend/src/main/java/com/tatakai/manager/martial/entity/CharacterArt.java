package com.tatakai.manager.martial.entity;

import com.tatakai.manager.catalog.entity.ArtCategory;
import com.tatakai.manager.catalog.entity.Graduation;
import com.tatakai.manager.sheet.entity.CharacterSheet;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Arte marcial praticada por uma ficha (snapshot do nome e da categoria do catálogo). */
@Entity
@Table(name = "character_arts", uniqueConstraints = @UniqueConstraint(columnNames = {"sheet_id", "art_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CharacterArt {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sheet_id", nullable = false)
    private CharacterSheet sheet;

    @Column(name = "art_id", nullable = false)
    private UUID artId;

    @Column(name = "art_name", length = 100)
    private String artName;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ArtCategory category;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Graduation graduation;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CharacterArtStatus status;

    /** Pontos para a próxima graduação (RN-PROG-09): treino de graduação + EL de luta com a arte. */
    @Column(name = "graduation_points", nullable = false, columnDefinition = "integer not null default 0")
    private int graduationPoints;

    /** Aprendizagem pela Agenda: treinos no dojo acumulados (6 = arte ativa). Nulo = arte concedida sem esse caminho. */
    @Column(name = "learning_points")
    private Integer learningPoints;

    /** Instrutores já usados como Sensei nesta graduação (cada um vale uma vez; zera ao graduar). */
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "sensei_npc_ids", columnDefinition = "jsonb default '[]'")
    @Builder.Default
    private java.util.List<UUID> senseiNpcIds = new java.util.ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
