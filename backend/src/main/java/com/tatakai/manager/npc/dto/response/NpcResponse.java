package com.tatakai.manager.npc.dto.response;

import com.tatakai.manager.npc.dto.request.NpcDetailDto;
import com.tatakai.manager.npc.dto.request.NpcInteractionDto;

import java.util.List;
import java.util.UUID;

public record NpcResponse(
        UUID id,
        String name,
        String description,
        List<NpcDetailDto> knowledge,
        List<NpcDetailDto> specs,
        List<NpcInteractionDto> interactions,
        UUID ownerId,
        /** Indica se o NPC tem imagem (retrato) cadastrada. */
        boolean hasImage,
        /** Visibilidade na campanha consultada (nulo fora de contexto de campanha). */
        Boolean visible,
        /** Id da ficha digital do NPC (null se o NPC não tem ficha). */
        UUID sheetId,
        /** false = ficha leve (sem atributos/recursos): ainda não serve para combate. */
        boolean combatReady,
        com.tatakai.manager.npc.entity.Didactics didactics,
        /** Só o dono/Mestre recebe; o jogador vê nulo. */
        String temperament
) {}
