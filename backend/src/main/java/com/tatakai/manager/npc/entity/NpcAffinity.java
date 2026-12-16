package com.tatakai.manager.npc.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/** Afinidade (0–10) de um jogador com um NPC numa campanha; só o Mestre altera, sem efeito de regra. */
@Entity
@Table(name = "npc_affinities", uniqueConstraints = @UniqueConstraint(columnNames = {"campaign_id", "user_id", "npc_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NpcAffinity {

    public static final int MAX = 10;

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "npc_id", nullable = false)
    private UUID npcId;

    @Column(nullable = false)
    private int level;
}
