package com.tatakai.manager.combat.dto.response;

import com.tatakai.manager.catalog.entity.MartialType;
import com.tatakai.manager.combat.entity.CombatClassification;
import com.tatakai.manager.combat.entity.ConditionExpiry;
import com.tatakai.manager.combat.entity.EncounterStatus;
import com.tatakai.manager.combat.entity.Floor;
import com.tatakai.manager.combat.entity.Foot;
import com.tatakai.manager.combat.entity.Guard;
import com.tatakai.manager.combat.entity.Hysteria;
import com.tatakai.manager.sheet.dto.response.InventoryItemResponse;

import java.util.List;
import java.util.UUID;

public record EncounterResponse(UUID id, UUID campaignId, String name, EncounterStatus status, int round,
                                int turnCounter, UUID currentParticipantId, List<ParticipantResponse> participants,
                                CombatClassification defaultClassification, java.time.Instant endedAt,
                                com.tatakai.manager.combat.entity.Floor floor) {

    public record ParticipantResponse(UUID id, UUID sheetId, String name, boolean npc, Integer initiative,
                                      int orderIndex, int paCurrent, int paBonusNext, int paLossNext,
                                      int movesThisTurn, UUID ownerUserId, Resources resources,
                                      List<ConditionResponse> conditions, CombatClassification classification,
                                      int team, int adrenaline, String adrenalineTier, Hysteria hysteria,
                                      int roundsAtApex, int openWounds, int deathSuccesses, int deathFailures,
                                      boolean exhausted, UUID mainArtId, String mainArtName,
                                      MartialType martialType, Guard guard, Foot leadFoot, UUID activeBaseId,
                                      String activeBaseName, List<CounterResponse> counters, List<ArtRef> arts,
                                      List<ArtRef> bases, List<TechRef> preparations,
                                      /** Itens ligados ao catálogo (armas, proteções, consumíveis, §42–§44): todos para
                                       *  Mestre e dono; para os outros, só o que está em mãos ou vestido. */
                                      List<InventoryItemResponse> gear,
                                      /** Traços (só Mestre e dono). */
                                      List<com.tatakai.manager.trait.dto.TraitView> traits,
                                      int tempHp) {
    }

    /** Técnica de núcleo Preparação disponível (dono/Mestre), para a Ação Preparada (§38). */
    public record TechRef(UUID techniqueId, String variation, String name, int spCost) {}

    public record ArtRef(UUID id, String name) {
    }

    public record CounterResponse(UUID id, String key, String name, int value, int min, int max,
                                  UUID targetParticipantId) {
    }

    public record Resources(int currentHp, int hpMax, int currentSp, int spMax, int currentKp, int kpMax,
                        int physicalFatigue, int mentalFatigue, int pressure) {
    }

    public record ConditionResponse(UUID id, String key, String name, ConditionExpiry expiresAt,
                                    Integer turnsRemaining, Integer intensity, UUID sourceParticipantId,
                                    String note) {
    }
}
