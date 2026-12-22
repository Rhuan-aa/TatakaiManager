package com.tatakai.manager.sheet.dto.response;

import com.tatakai.manager.build.entity.BuildGains;
import com.tatakai.manager.catalog.entity.ArtCategory;
import com.tatakai.manager.catalog.entity.Graduation;
import com.tatakai.manager.catalog.entity.MoveKind;
import com.tatakai.manager.catalog.entity.TraitAcquisition;
import com.tatakai.manager.catalog.entity.TraitCategory;
import com.tatakai.manager.catalog.entity.TraitRarity;
import com.tatakai.manager.martial.entity.CharacterArtStatus;
import com.tatakai.manager.martial.entity.Mastery;
import com.tatakai.manager.martial.entity.MasteryBonus;
import com.tatakai.manager.martial.entity.TechniqueState;
import com.tatakai.manager.progression.entity.KeikenRank;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.BodyType;
import com.tatakai.manager.sheet.entity.Dominance;
import com.tatakai.manager.sheet.entity.InjurySeverity;
import com.tatakai.manager.sheet.entity.InjuryType;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Arquivo {@code .tatakai.json} (F7, PLANO §21.1). Campos de seção oculta ficam {@code null}.
 * Derivados (modificadores, faixas, limitadores) nunca entram: são recalculados.
 */
public record SheetExportFile(
        int schemaVersion,
        Instant exportedAt,
        ExportedBy exportedBy,
        Source source,
        SheetData sheet,
        List<TraitData> traits,
        List<ClanData> clans,
        List<ArtData> arts,
        List<TechniqueData> looseTechniques,
        List<InstinctData> instincts,
        List<RivalData> rivals,
        /** Ausente em arquivos antigos (null = nada). */
        List<KnowledgeData> knowledge,
        /** Só em ficha de NPC: o que vive no cadastro (Mongo). */
        NpcData npc
) {
    public static final int SCHEMA_VERSION = 1;

    public record ExportedBy(UUID userId, String name) {}

    public record Source(UUID campaignId, UUID sheetId, UUID npcId) {}

    public record SheetData(
            String name, BodyType bodyType, Dominance dominance, Double heightM, Double weightKg,
            Map<Attribute, Integer> attributes,
            Integer hpMax, Integer spMax, Integer kpMax, Integer currentHp, Integer currentSp, Integer currentKp,
            Integer openWounds, Integer physicalFatigue, Integer mentalFatigue,
            Integer fightExperience, Integer sparringExperience, Integer pendingOvercomePoints,
            Integer barrierOvercomePoints,
            Map<String, Integer> limiterAdjustments, Map<String, Integer> limiterCarry,
            Integer money, List<ItemData> inventory,
            List<InjuryData> injuries,
            /** §53.6: ausentes em arquivos antigos (null = nada). Só saem com Ferimentos visível. */
            List<com.tatakai.manager.sheet.entity.BodyPart> missingParts,
            List<WoundData> wounds,
            /** 1.3: ausente em arquivos antigos (null = nada). */
            SocialData social) {}

    /** Fama, Fama do submundo e Calor, cada um com o ajuste manual. */
    public record SocialData(com.tatakai.manager.sheet.entity.FameLevel fame, int fameAdjustment,
                             com.tatakai.manager.sheet.entity.FameLevel underworldFame, int underworldFameAdjustment,
                             int heat, int heatAdjustment) {}

    /** Marca desenhada no boneco (§53.3), validada de novo no import. */
    public record WoundData(com.tatakai.manager.sheet.entity.BodyPart part, com.tatakai.manager.sheet.entity.WoundType type,
                            com.tatakai.manager.sheet.dto.request.WoundGeometry geometry, InjurySeverity severity) {}

    /** weaponKey/equipmentKey/consumableKey: ligação ao catálogo (§42–§44); ausentes em arquivos antigos. */
    public record ItemData(String name, int quantity, String description, Double weightKg, String weaponKey,
                           String equipmentKey, String consumableKey) {
        public ItemData(String name, int quantity, String description, Double weightKg) {
            this(name, quantity, description, weightKg, null, null, null);
        }
    }

    public record InjuryData(InjuryType type, String region, InjurySeverity severity, int hpMaxReduction,
                             int limiterReduction, Attribute affectedAttribute, boolean treated,
                             com.tatakai.manager.sheet.entity.BodyPart bodyPart) {
        public InjuryData(InjuryType type, String region, InjurySeverity severity, int hpMaxReduction,
                          int limiterReduction, Attribute affectedAttribute, boolean treated) {
            this(type, region, severity, hpMaxReduction, limiterReduction, affectedAttribute, treated, null);
        }
    }

    public record TraitData(UUID traitId, int traitVersion, String name, TraitRarity rarity, TraitCategory category,
                            String description, BuildGains buildGains, TraitAcquisition acquiredIn,
                            boolean gainsApplied, String traitKey, String kind) {}

    public record KnowledgeData(String key, String name, boolean restricted, int level, int points) {}

    public record NpcData(String description,
                          List<com.tatakai.manager.npc.dto.request.NpcDetailDto> knowledge,
                          List<com.tatakai.manager.npc.dto.request.NpcDetailDto> specs,
                          List<com.tatakai.manager.npc.dto.request.NpcInteractionDto> interactions,
                          com.tatakai.manager.npc.entity.Didactics didactics, String temperament,
                          Boolean combatReady) {}

    public record ClanData(UUID clanId, int clanVersion, String name, BuildGains buildGains) {}

    public record ArtData(UUID artId, String artName, ArtCategory category, Graduation graduation,
                          CharacterArtStatus status, int graduationPoints, List<TechniqueData> techniques) {}

    public record TechniqueData(MoveKind kind, String name, Graduation graduation, int complexity,
                                int trainingPoints, int trainingProgress, TechniqueState state, Mastery mastery,
                                int masteryPoints, List<MasteryBonus> bonuses, String borrowedFrom) {}

    public record InstinctData(UUID instinctId, String name, KeikenRank rank, String description) {}

    public record RivalData(String name, String art, int fights, int readBonus, List<String> knownTechniques) {}
}
