package com.tatakai.manager.progression.entity;

import com.tatakai.manager.sheet.entity.CharacterSheet;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** NPC conhecido pelo personagem, com anotação privada do jogador (visível só ao dono da ficha e ao Mestre). */
@Entity
@Table(name = "known_npcs", uniqueConstraints = @UniqueConstraint(columnNames = {"sheet_id", "npc_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class KnownNpc {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sheet_id", nullable = false)
    private CharacterSheet sheet;

    @Column(name = "npc_id", nullable = false)
    private UUID npcId;

    @Column(length = 2000)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
