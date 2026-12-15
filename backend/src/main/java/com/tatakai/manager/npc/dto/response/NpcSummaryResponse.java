package com.tatakai.manager.npc.dto.response;

import com.tatakai.manager.npc.dto.request.NpcInteractionDto;

import java.util.List;
import java.util.UUID;

/**
 * Resumo de NPC na listagem de uma campanha.
 * Para o Mestre, {@code visible} indica o estado da visibilidade;
 * para o jogador, apenas NPCs visíveis são listados.
 * {@code interactions} permite à grade de slots oferecer as interações válidas
 * (com nome e custo em pontos de ócio).
 */
public record NpcSummaryResponse(
        UUID id,
        String name,
        boolean visible,
        boolean hasImage,
        List<NpcInteractionDto> interactions,
        UUID sheetId, // null se o NPC não tem ficha
        boolean bookable, // false = fora da Agenda (só ficha/combate)
        boolean combatReady, // ficha com atributos/recursos preenchidos (§51.8)
        com.tatakai.manager.npc.entity.Didactics didactics // quem ensina melhor (escolha de professor)
) {}
