package com.tatakai.manager.sheet.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/** Conhecimento da ficha: nível 0 (estudando, ainda sem Básico) a 4, com os pontos de estudo do próximo nível. */
@Entity
@Table(name = "character_knowledge")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CharacterKnowledge {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sheet_id", nullable = false)
    private CharacterSheet sheet;

    @Column(name = "knowledge_key", length = 60, nullable = false)
    private String knowledgeKey;

    @Column(length = 100, nullable = false)
    private String name;

    @Column(nullable = false)
    private boolean restricted;

    @Column(nullable = false)
    private int level;

    @Column(nullable = false)
    private int points;
}
