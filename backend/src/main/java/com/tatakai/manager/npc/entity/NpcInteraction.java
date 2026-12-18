package com.tatakai.manager.npc.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Interação oferecida por um NPC. Cada NPC define a própria lista, podendo haver
 * várias do mesmo tipo (ex.: dois "Treino" com títulos diferentes). O custo em
 * pontos de ócio é debitado do jogador que agenda e fica registrado no log.
 * Embutido no documento Mongo do NPC.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class NpcInteraction {

    /** Tipo/categoria da interação (ex.: Treino, Trabalho, Descanso, Outro). */
    private String type;

    /** Título da interação. */
    private String name;

    private String description;

    /** Custo em pontos de ócio (>= 0). */
    private short idlePointCost;

    /**
     * Alvo de treino ligado à interação (atributo, recurso, TECHNIQUE ou GRADUATION). Nulo: vale o do tipo
     * ("Aula" = técnica, "Sensei" = graduação) ou nenhum. Com alvo, o jogador ganha o bônus de didática do NPC.
     */
    private String trainingTarget;

    /**
     * Arte do catálogo (UUID) a que a interação se limita. Com `TECHNIQUE`, o jogador escolhe qualquer técnica ou base
     * dessa arte e o bônus de didática vale para o treino dela em qualquer estado (aprender ou maestria). Nulo: sem limite.
     */
    private String artId;

    /**
     * Referência fixa do alvo: com `TRAIT`, o nome do traço ou Spec que o NPC treina; com `KNOWLEDGE`, a chave do
     * conhecimento que ele ensina. Nulo: o aluno escolhe.
     */
    private String refName;

    public NpcInteraction(String type, String name, String description, short idlePointCost) {
        this(type, name, description, idlePointCost, null, null, null);
    }

    public NpcInteraction(String type, String name, String description, short idlePointCost, String trainingTarget) {
        this(type, name, description, idlePointCost, trainingTarget, null, null);
    }

    public NpcInteraction(String type, String name, String description, short idlePointCost, String trainingTarget,
                          String artId) {
        this(type, name, description, idlePointCost, trainingTarget, artId, null);
    }

    /** Alvo de treino efetivo: o ligado à interação ou o implícito pelo tipo. */
    public String target() {
        if (trainingTarget != null && !trainingTarget.isBlank()) return trainingTarget;
        if ("Aula".equalsIgnoreCase(type)) return "TECHNIQUE";
        if ("Sensei".equalsIgnoreCase(type)) return "GRADUATION";
        return null;
    }
}
