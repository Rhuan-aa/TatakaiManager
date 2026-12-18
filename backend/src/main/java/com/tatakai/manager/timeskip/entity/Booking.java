package com.tatakai.manager.timeskip.entity;

import com.tatakai.manager.auth.entity.User;
import com.tatakai.manager.martial.entity.CharacterArt;
import com.tatakai.manager.martial.entity.CharacterTechnique;
import com.tatakai.manager.progression.entity.RestQuality;
import com.tatakai.manager.timeskip.service.BookingService;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Reserva de slots em um dia de TimeSkip — com um NPC, ou solo (treino, estudo ou
 * ação geral sem NPC). O {@code slotNumber} é o slot inicial: uma ação de custo N
 * ocupa N slots consecutivos a partir dele (custo 2 no slot 2 ocupa 2 e 3); ações
 * de custo zero vão no slot extra do dia ({@link TimeSkipDay#EXTRA_SLOT_NUMBER}).
 * A constraint única (time_skip_day, npc, slot_number) segue protegendo o slot
 * inicial de NPCs em concorrência; a sobreposição de faixas e o limite de um slot
 * extra por jogador por dia são checados na aplicação (ver BookingService).
 */
@Entity
@Table(name = "bookings",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_booking_slot",
                columnNames = {"time_skip_day_id", "npc_id", "slot_number"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Booking {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "time_skip_day_id", nullable = false)
    private TimeSkipDay timeSkipDay;

    /** Id do NPC (ficha vive no Mongo). Nulo em atividades solo (sem NPC). */
    @Column(name = "npc_id")
    private UUID npcId;

    /** Nome do NPC — snapshot no momento do agendamento (evita ida ao Mongo para listar). Nulo em atividades solo. */
    @Column(name = "npc_name", length = 100)
    private String npcName;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "slot_number", nullable = false)
    private short slotNumber;

    /** Nome da interação escolhida (snapshot do NPC no momento do agendamento). Nulo em atividades solo. */
    @Column(name = "interaction_name", length = 100)
    private String interactionName;

    /** Custo em pontos de ócio no momento do agendamento (registrado no log): o da interação do
     * NPC, 1 ponto fixo para Treino/Estudo/Ação geral, ou o do catálogo da atividade customizada. */
    @Column(name = "idle_point_cost", nullable = false)
    private short idlePointCost;

    /** Tipo da atividade solo fixa (treino/estudo/ação geral). Nulo quando o agendamento é com
     * NPC ou com uma atividade solo customizada do TimeSkip ({@link #timeSkipActivityId}). */
    @Enumerated(EnumType.STRING)
    @Column(name = "solo_activity_type", length = 20)
    private SoloActivityType soloActivityType;

    /** Id da atividade solo customizada do TimeSkip (ver {@link TimeSkipActivity}). Nulo nos
     * agendamentos com NPC ou com um dos tipos solo fixos. */
    @Column(name = "time_skip_activity_id")
    private UUID timeSkipActivityId;

    /** Nome da atividade customizada — snapshot no momento do agendamento (sobrevive à edição
     * ou remoção posterior da atividade no catálogo do TimeSkip). Nulo fora do caminho custom. */
    @Column(name = "activity_name", length = 100)
    private String activityName;

    /** Descrição da atividade solo: texto livre digitado pelo jogador (tipos fixos) ou snapshot
     * da descrição cadastrada pelo Mestre (atividade customizada). Nulo quando é com NPC. */
    @Column(name = "description", columnDefinition = "text")
    private String description;

    /** TREINO: alvo (STR..MEN, HP, SP, KP ou TECHNIQUE). */
    @Column(name = "training_target", length = 20)
    private String trainingTarget;

    /** TREINO de técnica: CharacterTechnique da ficha do jogador. */
    @Column(name = "technique_id")
    private UUID techniqueId;

    /** REPOUSO: qualidade. */
    @Enumerated(EnumType.STRING)
    @Column(name = "rest_quality", length = 20)
    private RestQuality restQuality;

    /** TREINO de graduação: id da arte na ficha (CharacterArt). */
    @Column(name = "character_art_id")
    private UUID characterArtId;

    /** TREINO de traço: id do traço da ficha (CharacterTrait). Sem ele, `description` nomeia a Spec/aquisição. */
    @Column(name = "character_trait_id")
    private UUID characterTraitId;

    /** TREINO de conhecimento: chave do conhecimento estudado (catálogo ou livre). */
    @Column(name = "knowledge_key", length = 60)
    private String knowledgeKey;

    /** Estudo: nível (1..4) do material usado como fonte, somado ao professor (um de cada tipo). */
    @Column(name = "material_level")
    private Short materialLevel;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
