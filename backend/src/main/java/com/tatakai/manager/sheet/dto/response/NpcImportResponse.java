package com.tatakai.manager.sheet.dto.response;

import java.util.List;
import java.util.UUID;

public record NpcImportResponse(UUID npcId, UUID sheetId, List<String> warnings) {}
