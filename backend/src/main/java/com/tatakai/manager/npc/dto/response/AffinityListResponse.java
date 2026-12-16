package com.tatakai.manager.npc.dto.response;

import java.util.List;
import java.util.UUID;

/** Linhas de afinidade e os NPCs cuja barra está liberada aos jogadores. */
public record AffinityListResponse(List<Row> rows, List<UUID> visibleNpcIds) {
    public record Row(UUID npcId, UUID userId, String userName, int level) {}
}
