package com.tatakai.manager.sheet.dto.response;

import java.util.UUID;

/** `cost` = pontos para o próximo nível (nulo no Especialista); `bonus` = bônus nos testes da área. */
public record CharacterKnowledgeResponse(UUID id, String key, String name, String area, boolean restricted,
                                         int level, int bonus, int points, Integer cost) { }
