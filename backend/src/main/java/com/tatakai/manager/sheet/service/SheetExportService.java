package com.tatakai.manager.sheet.service;

import com.tatakai.manager.sheet.dto.response.SheetExportFile.*;

import com.tatakai.manager.auth.entity.User;
import com.tatakai.manager.auth.repository.UserRepository;
import com.tatakai.manager.build.entity.BuildStatus;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.catalog.entity.Clan;
import com.tatakai.manager.catalog.entity.Instinct;
import com.tatakai.manager.catalog.entity.MartialArt;
import com.tatakai.manager.catalog.entity.MoveKind;
import com.tatakai.manager.catalog.entity.TraitDefinition;
import com.tatakai.manager.catalog.repository.ClanRepository;
import com.tatakai.manager.catalog.repository.InstinctRepository;
import com.tatakai.manager.catalog.repository.MartialArtRepository;
import com.tatakai.manager.catalog.repository.TraitDefinitionRepository;
import com.tatakai.manager.martial.entity.CharacterArt;
import com.tatakai.manager.martial.entity.CharacterTechnique;
import com.tatakai.manager.martial.entity.Mastery;
import com.tatakai.manager.martial.entity.TechniqueState;
import com.tatakai.manager.martial.repository.CharacterArtRepository;
import com.tatakai.manager.martial.repository.CharacterTechniqueRepository;
import com.tatakai.manager.progression.entity.CharacterInstinct;
import com.tatakai.manager.progression.entity.Rival;
import com.tatakai.manager.progression.repository.CharacterInstinctRepository;
import com.tatakai.manager.progression.repository.RivalRepository;
import com.tatakai.manager.npc.dto.request.CreateNpcRequest;
import com.tatakai.manager.npc.dto.request.NpcDetailDto;
import com.tatakai.manager.npc.dto.request.NpcInteractionDto;
import com.tatakai.manager.npc.entity.NpcDetail;
import com.tatakai.manager.npc.repository.NpcRepository;
import com.tatakai.manager.npc.service.NpcService;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import com.tatakai.manager.sheet.dto.response.NpcImportResponse;
import com.tatakai.manager.sheet.entity.CharacterKnowledge;
import com.tatakai.manager.sheet.dto.response.SheetExportFile;
import com.tatakai.manager.sheet.dto.response.SheetImportResponse;
import com.tatakai.manager.sheet.entity.ActivityCategory;
import com.tatakai.manager.sheet.entity.ActorRole;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.BodyType;
import com.tatakai.manager.sheet.entity.CharacterClan;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.CharacterSheetVisibility;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.sheet.entity.Dominance;
import com.tatakai.manager.sheet.entity.InventoryItem;
import com.tatakai.manager.sheet.entity.PermanentInjury;
import com.tatakai.manager.sheet.entity.SheetSection;
import com.tatakai.manager.sheet.exception.CharacterSheetNotFoundException;
import com.tatakai.manager.sheet.exception.InvalidCharacterSheetException;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.sheet.repository.CharacterSheetVisibilityRepository;
import com.tatakai.manager.sheet.service.rules.SheetRules;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Exportar/importar ficha em JSON (F7, PLANO §21). O PDF é impressão do navegador, fora do backend. */
@Service
public class SheetExportService {

    static final int MAX_BYTES = 1024 * 1024;

    private final CharacterSheetRepository sheetRepository;
    private final CampaignMemberRepository memberRepository;
    private final CharacterSheetVisibilityRepository visibilityRepository;
    private final CharacterArtRepository artRepository;
    private final CharacterTechniqueRepository techniqueRepository;
    private final CharacterInstinctRepository instinctRepository;
    private final RivalRepository rivalRepository;
    private final UserRepository userRepository;
    private final TraitDefinitionRepository traitCatalog;
    private final ClanRepository clanCatalog;
    private final MartialArtRepository artCatalog;
    private final InstinctRepository instinctCatalog;
    private final SheetActivityLogService activityLog;
    private final CharacterSheetService sheetService;
    private final ObjectMapper mapper;
    private final NpcRepository npcRepository;
    private final NpcService npcService;
    private final Validator validator;

    public SheetExportService(CharacterSheetRepository sheetRepository,
                              CampaignMemberRepository memberRepository,
                              CharacterSheetVisibilityRepository visibilityRepository,
                              CharacterArtRepository artRepository,
                              CharacterTechniqueRepository techniqueRepository,
                              CharacterInstinctRepository instinctRepository,
                              RivalRepository rivalRepository,
                              UserRepository userRepository,
                              TraitDefinitionRepository traitCatalog,
                              ClanRepository clanCatalog,
                              MartialArtRepository artCatalog,
                              InstinctRepository instinctCatalog,
                              SheetActivityLogService activityLog,
                              CharacterSheetService sheetService,
                              ObjectMapper mapper,
                              NpcRepository npcRepository,
                              NpcService npcService,
                              Validator validator) {
        this.sheetRepository = sheetRepository;
        this.memberRepository = memberRepository;
        this.visibilityRepository = visibilityRepository;
        this.artRepository = artRepository;
        this.techniqueRepository = techniqueRepository;
        this.instinctRepository = instinctRepository;
        this.rivalRepository = rivalRepository;
        this.userRepository = userRepository;
        this.traitCatalog = traitCatalog;
        this.clanCatalog = clanCatalog;
        this.artCatalog = artCatalog;
        this.instinctCatalog = instinctCatalog;
        this.activityLog = activityLog;
        this.sheetService = sheetService;
        this.mapper = mapper;
        this.npcRepository = npcRepository;
        this.npcService = npcService;
        this.validator = validator;
    }

    // ------------------------------------------------------------------ exportar

    @Transactional
    public SheetExportFile export(UUID sheetId, UUID requesterId) {
        CharacterSheet s = sheetRepository.findById(sheetId).orElseThrow(CharacterSheetNotFoundException::new);
        Set<SheetSection> hidden = EnumSet.noneOf(SheetSection.class);
        ActorRole role = ActorRole.MASTER;
        String requesterName;
        if (s.isNpcSheet()) {
            if (!requesterId.equals(s.getNpcOwnerId())) throw new CharacterSheetNotFoundException();
            requesterName = userRepository.findById(requesterId).map(User::getName).orElse(null);
        } else {
            CampaignMember m = memberRepository
                    .findByCampaignIdAndUserId(s.getCampaignMember().getCampaign().getId(), requesterId)
                    .orElseThrow(CharacterSheetNotFoundException::new);
            boolean master = m.getRole() == Role.MASTER;
            if (!master && !s.getCampaignMember().getUser().getId().equals(requesterId)) {
                throw new CharacterSheetNotFoundException();
            }
            requesterName = m.getUser().getName();
            if (!master) {
                role = ActorRole.PLAYER;
                // RN-EXP-01: o jogador não leva o que o Mestre ocultou (nem o que ele mesmo ocultou: ignorado de propósito)
                for (CharacterSheetVisibility v : visibilityRepository.findByCampaignMemberId(s.getCampaignMember().getId())) {
                    if (v.isHiddenByMaster()) hidden.add(v.getSection());
                }
            }
        }
        SheetExportFile file = build(s, requesterId, requesterName, hidden);
        activityLog.record(s, requesterId, role, ActivityCategory.BUILD, "EXPORT", null, null, s.getName(), null, null);
        return file;
    }

    private SheetExportFile build(CharacterSheet s, UUID requesterId, String requesterName, Set<SheetSection> hidden) {
        boolean attr = !hidden.contains(SheetSection.ATTRIBUTES);
        boolean res = !hidden.contains(SheetSection.RESOURCES);
        boolean inj = !hidden.contains(SheetSection.INJURIES);
        boolean inv = !hidden.contains(SheetSection.INVENTORY);
        boolean traits = !hidden.contains(SheetSection.TRAITS);

        Map<Attribute, Integer> attributes = null;
        if (attr) {
            attributes = new EnumMap<>(Attribute.class);
            for (Attribute a : Attribute.values()) attributes.put(a, s.getAttribute(a));
        }
        SheetData data = new SheetData(s.getName(), s.getBodyType(), s.getDominance(), s.getHeightM(), s.getWeightKg(),
                attributes,
                res ? s.getHpMax() : null, res ? s.getSpMax() : null, res ? s.getKpMax() : null,
                res ? s.getCurrentHp() : null, res ? s.getCurrentSp() : null, res ? s.getCurrentKp() : null,
                res ? s.getOpenWounds() : null, res ? s.getPhysicalFatigue() : null, res ? s.getMentalFatigue() : null,
                res ? s.getFightExperience() : null, res ? s.getSparringExperience() : null,
                res ? s.getPendingOvercomePoints() : null, res ? s.getBarrierOvercomePoints() : null,
                res ? s.getLimiterAdjustments() : null, res ? s.getLimiterCarry() : null,
                inv ? s.getMoney() : null,
                inv ? s.getInventory().stream()
                        .map(i -> new ItemData(i.getName(), i.getQuantity(), i.getDescription(), i.getWeightKg(),
                                i.getWeaponKey(), i.getEquipmentKey(), i.getConsumableKey())).toList() : null,
                inj ? s.getInjuries().stream()
                        .map(i -> new InjuryData(i.getType(), i.getRegion(), i.getSeverity(), i.getHpMaxReduction(),
                                i.getLimiterReduction(), i.getAffectedAttribute(), i.isTreated(), i.getBodyPart())).toList() : null,
                inj && s.getMissingParts() != null ? List.copyOf(s.getMissingParts()) : null,
                inj ? s.getWounds().stream()
                        .map(w -> new SheetExportFile.WoundData(w.getPart(), w.getType(), w.getGeometry(), w.getSeverity()))
                        .toList() : null,
                new SheetExportFile.SocialData(s.getFame(), s.getFameAdjustment(), s.getUnderworldFame(),
                        s.getUnderworldFameAdjustment(), s.getHeat(), s.getHeatAdjustment()));

        List<CharacterTechnique> techs = techniqueRepository.findBySheetIdOrderByCreatedAt(s.getId());
        List<ArtData> arts = artRepository.findBySheetIdOrderByCreatedAt(s.getId()).stream()
                .map(a -> new ArtData(a.getArtId(), a.getArtName(), a.getCategory(), a.getGraduation(), a.getStatus(),
                        a.getGraduationPoints(),
                        techs.stream().filter(t -> a.getId().equals(t.artIdOrNull())).map(this::techData).toList()))
                .toList();
        List<TechniqueData> loose = techs.stream().filter(t -> t.artIdOrNull() == null).map(this::techData).toList();

        return new SheetExportFile(SheetExportFile.SCHEMA_VERSION, Instant.now(),
                new ExportedBy(requesterId, requesterName),
                new Source(s.isNpcSheet() ? null : s.getCampaignMember().getCampaign().getId(), s.getId(), s.getNpcId()),
                data,
                traits ? s.getTraits().stream().map(t -> new TraitData(t.getTraitId(), t.getTraitVersion(), t.getName(),
                        t.getRarity(), t.getCategory(), t.getDescription(), t.getBuildGains(), t.getAcquiredIn(),
                        t.isGainsApplied(), t.getTraitKey(), t.getKind())).toList() : null,
                traits ? s.getClans().stream().map(c -> new ClanData(c.getClanId(), c.getClanVersion(), c.getName(),
                        c.getBuildGains())).toList() : null,
                arts, loose,
                instinctRepository.findBySheetIdOrderByCreatedAt(s.getId()).stream()
                        .map(i -> new InstinctData(i.getInstinctId(), i.getName(), i.getRank(), i.getDescription())).toList(),
                rivalRepository.findBySheetIdOrderByName(s.getId()).stream()
                        .map(r -> new RivalData(r.getName(), r.getArt(), r.getFights(), r.getReadBonus(),
                                r.getKnownTechniques())).toList(),
                hidden.contains(SheetSection.KNOWLEDGE) ? null : s.getKnowledge().stream()
                        .map(k -> new KnowledgeData(k.getKnowledgeKey(), k.getName(), k.isRestricted(), k.getLevel(),
                                k.getPoints())).toList(),
                s.isNpcSheet() ? npcData(s) : null);
    }

    private NpcData npcData(CharacterSheet s) {
        return npcRepository.findById(s.getNpcId()).map(n -> new NpcData(n.getDescription(),
                details(n.getKnowledge()), details(n.getSpecs()),
                n.getInteractions().stream().map(i -> new NpcInteractionDto(i.getType(), i.getName(),
                        i.getDescription(), i.getIdlePointCost(), i.getTrainingTarget(), i.getArtId(),
                        i.getRefName())).toList(),
                n.getDidactics(), n.getTemperament(), s.isCombatReady())).orElse(null);
    }

    private static List<NpcDetailDto> details(List<NpcDetail> list) {
        return list.stream().map(d -> new NpcDetailDto(d.getName(), d.getDescription())).toList();
    }

    private TechniqueData techData(CharacterTechnique t) {
        return new TechniqueData(t.getKind(), t.getName(), t.getGraduation(), t.getComplexity(), t.getTrainingPoints(),
                t.getTrainingProgress(), t.getState(), t.getMastery(), t.getMasteryPoints(), t.getBonuses(),
                t.getBorrowedFrom());
    }

    // ------------------------------------------------------------------ importar

    @Transactional
    public SheetImportResponse importSheet(UUID campaignId, byte[] bytes, String filename, UUID requesterId) {
        CampaignMember member = memberRepository.findByCampaignIdAndUserId(campaignId, requesterId)
                .orElseThrow(() -> new AccessDeniedException("Você não pertence a esta campanha"));
        if (member.getRole() != Role.PLAYER) {
            throw new AccessDeniedException("Apenas jogadores têm ficha de personagem");
        }
        SheetExportFile f = parse(bytes, filename);
        if (f.npc() != null) {
            throw new InvalidCharacterSheetException("Este arquivo é de um NPC: use Importar NPC na aba NPCs");
        }
        List<String> warnings = new ArrayList<>();

        CharacterSheet s = CharacterSheet.builder().campaignMember(member)
                .buildStatus(BuildStatus.PENDING_APPROVAL).build();
        fill(s, f, warnings);
        CharacterSheet saved = sheetRepository.save(s);
        saveChildren(saved, f, warnings);
        activityLog.record(saved, requesterId, ActorRole.PLAYER, ActivityCategory.BUILD, "IMPORT",
                null, null, filename, null, null);
        return new SheetImportResponse(sheetService.toResponseFor(saved, requesterId), warnings);
    }

    /** NPC novo no acervo do Mestre, associado à campanha e oculto. */
    @Transactional
    public NpcImportResponse importNpc(UUID campaignId, byte[] bytes, String filename, UUID requesterId) {
        if (memberRepository.findByCampaignIdAndUserId(campaignId, requesterId)
                .filter(m -> m.getRole() == Role.MASTER).isEmpty()) {
            throw new AccessDeniedException("Apenas o Mestre importa NPCs");
        }
        SheetExportFile f = parse(bytes, filename);
        NpcData npc = f.npc();
        if (npc == null) {
            throw new InvalidCharacterSheetException("Este arquivo é de ficha de jogador: use Importar ficha");
        }
        // o arquivo não é confiável: mesmas regras do cadastro, antes de gravar qualquer coisa
        for (List<?> list : java.util.Arrays.asList(npc.knowledge(), npc.specs(), npc.interactions())) {
            if (list != null && list.stream().anyMatch(java.util.Objects::isNull)) {
                throw new InvalidCharacterSheetException("NPC inválido no arquivo: item vazio na lista");
            }
        }
        CreateNpcRequest req = new CreateNpcRequest(f.sheet().name(), npc.description(), npc.knowledge(), npc.specs(),
                npc.interactions(), npc.didactics(), npc.temperament());
        var violations = validator.validate(req);
        if (!violations.isEmpty()) {
            var v = violations.iterator().next();
            throw new InvalidCharacterSheetException("NPC inválido no arquivo: " + v.getPropertyPath() + " " + v.getMessage());
        }

        List<String> warnings = new ArrayList<>();
        UUID npcId = npcService.create(requesterId, req).id();
        CharacterSheet s = sheetRepository.findByNpcId(npcId).orElseThrow(CharacterSheetNotFoundException::new);
        fill(s, f, warnings);
        s.setCombatReady(npc.combatReady() == null || npc.combatReady());
        CharacterSheet saved = sheetRepository.save(s);
        saveChildren(saved, f, warnings);
        npcService.associate(npcId, campaignId, requesterId);
        npcService.setVisibility(campaignId, npcId, requesterId, false);
        activityLog.record(saved, requesterId, ActorRole.MASTER, ActivityCategory.BUILD, "IMPORT",
                null, null, filename, null, null);
        return new NpcImportResponse(npcId, saved.getId(), warnings);
    }

    /** Importa o arquivo para a ficha leve de um NPC já criado: troca o conteúdo da ficha, mantém nome e agenda do NPC. */
    @Transactional
    public NpcImportResponse importIntoNpc(UUID npcId, byte[] bytes, String filename, UUID requesterId) {
        CharacterSheet s = sheetRepository.findByNpcId(npcId).orElseThrow(CharacterSheetNotFoundException::new);
        if (!requesterId.equals(s.getNpcOwnerId())) throw new CharacterSheetNotFoundException();
        if (s.isCombatReady()) throw new InvalidCharacterSheetException("A ficha deste NPC já está completa");
        SheetExportFile f = parse(bytes, filename);
        List<String> warnings = new ArrayList<>();
        String name = s.getName();
        s.getTraits().clear(); s.getClans().clear(); s.getKnowledge().clear();
        s.getInventory().clear(); s.getInjuries().clear(); s.getWounds().clear();
        techniqueRepository.deleteAll(techniqueRepository.findBySheetIdOrderByCreatedAt(s.getId()));
        artRepository.deleteAll(artRepository.findBySheetIdOrderByCreatedAt(s.getId()));
        instinctRepository.deleteAll(instinctRepository.findBySheetIdOrderByCreatedAt(s.getId()));
        rivalRepository.deleteAll(rivalRepository.findBySheetIdOrderByName(s.getId()));
        sheetRepository.flush();
        fill(s, f, warnings);
        s.setName(name);
        s.setCombatReady(f.npc() == null || f.npc().combatReady() == null || f.npc().combatReady());
        CharacterSheet saved = sheetRepository.save(s);
        saveChildren(saved, f, warnings);
        activityLog.record(saved, requesterId, ActorRole.MASTER, ActivityCategory.BUILD, "IMPORT",
                null, null, filename, null, null);
        return new NpcImportResponse(npcId, saved.getId(), warnings);
    }

    private void fill(CharacterSheet s, SheetExportFile f, List<String> warnings) {
        SheetData d = f.sheet();
        s.setName(d.name());
        s.setBodyType(d.bodyType() != null ? d.bodyType() : BodyType.MESOMORPH);
        s.setDominance(d.dominance() != null ? d.dominance() : Dominance.RIGHT);
        s.setHeightM(d.heightM() != null ? d.heightM() : 1.7);
        for (Attribute a : Attribute.values()) {
            Integer v = d.attributes() == null ? null : d.attributes().get(a);
            int clamped = v == null ? 0 : Math.max(0, Math.min(999, v));
            if (v != null && v != clamped) warnings.add("Atributo " + a + " fora de 0..999 (" + v + "): ajustado para " + clamped);
            s.setAttribute(a, clamped);
        }
        s.setWeightKg(d.weightKg() != null ? d.weightKg()
                : Math.round(SheetRules.initialWeight(s.getHeightM(), s.getBodyType(), s.getCon()) * 10) / 10.0);
        s.setHpMax(orDefault(d.hpMax(), SheetRules.initialHpMax(s.getCon())));
        s.setSpMax(orDefault(d.spMax(), SheetRules.initialSpMax(s.getCon())));
        s.setKpMax(orDefault(d.kpMax(), SheetRules.initialKpMax(s.getCon())));
        s.setOpenWounds(nonNeg(d.openWounds()));
        s.setPhysicalFatigue(nonNeg(d.physicalFatigue()));
        s.setMentalFatigue(nonNeg(d.mentalFatigue()));
        s.setFightExperience(nonNeg(d.fightExperience()));
        s.setSparringExperience(nonNeg(d.sparringExperience()));
        s.setPendingOvercomePoints(nonNeg(d.pendingOvercomePoints()));
        s.setBarrierOvercomePoints(nonNeg(d.barrierOvercomePoints()));
        if (d.limiterAdjustments() != null) s.setLimiterAdjustments(new HashMap<>(d.limiterAdjustments()));
        if (d.limiterCarry() != null) s.setLimiterCarry(new HashMap<>(d.limiterCarry()));
        s.setMoney(nonNeg(d.money()));
        if (d.inventory() != null) {
            for (ItemData i : d.inventory()) {
                s.getInventory().add(InventoryItem.builder().sheet(s).name(i.name())
                        .quantity(Math.max(i.quantity(), 0)).description(i.description())
                        .weightKg(i.weightKg() == null ? 0 : Math.max(0, i.weightKg())).weaponKey(i.weaponKey())
                        .equipmentKey(i.equipmentKey()).consumableKey(i.consumableKey()).build());
            }
        }
        if (d.injuries() != null) {
            for (InjuryData i : d.injuries()) {
                s.getInjuries().add(PermanentInjury.builder().sheet(s).type(i.type()).region(i.region())
                        .severity(i.severity()).hpMaxReduction(i.hpMaxReduction())
                        .limiterReduction(i.limiterReduction()).affectedAttribute(i.affectedAttribute())
                        .treated(i.treated()).bodyPart(i.bodyPart()).build());
            }
        }
        if (d.missingParts() != null) s.setMissingParts(new java.util.ArrayList<>(new java.util.LinkedHashSet<>(d.missingParts())));
        if (d.wounds() != null) {
            for (SheetExportFile.WoundData w : d.wounds()) {
                try {
                    if (w.part() == null || w.type() == null) throw new InvalidCharacterSheetException("sem parte ou tipo");
                    com.tatakai.manager.sheet.service.rules.WoundRules.validate(w.type(), w.geometry());
                    s.getWounds().add(com.tatakai.manager.sheet.entity.WoundMark.builder().sheet(s).part(w.part())
                            .type(w.type()).geometry(w.geometry()).severity(w.severity()).build());
                } catch (InvalidCharacterSheetException e) {
                    warnings.add("Marca no boneco ignorada (" + e.getMessage() + ")");
                }
            }
        }
        if (d.social() != null) {
            var so = d.social();
            if (so.fame() != null) s.setFame(so.fame());
            if (so.underworldFame() != null) s.setUnderworldFame(so.underworldFame());
            s.setFameAdjustment(so.fameAdjustment());
            s.setUnderworldFameAdjustment(so.underworldFameAdjustment());
            s.setHeat(nonNeg(so.heat()));
            s.setHeatAdjustment(so.heatAdjustment());
        }
        // recursos atuais: ausentes = cheios; acima do máximo = cortados (aviso)
        s.setCurrentHp(clampCurrent("HP", d.currentHp(), SheetRules.effectiveHpMax(s.getHpMax(), s.getInjuries()), warnings));
        s.setCurrentSp(clampCurrent("SP", d.currentSp(), s.getSpMax(), warnings));
        s.setCurrentKp(clampCurrent("KP", d.currentKp(), s.getKpMax(), warnings));

        if (f.traits() != null) {
            for (TraitData t : f.traits()) {
                if ("SPEC".equals(t.kind())) { // Spec não é do catálogo de traços
                    s.getTraits().add(CharacterTrait.builder().sheet(s).kind("SPEC").traitVersion(t.traitVersion())
                            .name(t.name()).rarity(t.rarity()).category(t.category()).description(t.description())
                            .buildGains(t.buildGains()).acquiredIn(t.acquiredIn()).gainsApplied(t.gainsApplied()).build());
                    continue;
                }
                var found = byIdOrName(traitCatalog::findById, traitCatalog::findFirstByName, t.traitId(), t.name());
                if (found.isEmpty()) {
                    warnings.add("Traço \"" + t.name() + "\" não existe no catálogo");
                } else if (found.get().getVersion() != t.traitVersion()) {
                    warnings.add("Traço \"" + t.name() + "\" tem versão diferente no catálogo (mantido o snapshot do arquivo)");
                }
                s.getTraits().add(CharacterTrait.builder().sheet(s)
                        .traitId(found.map(TraitDefinition::getId).orElse(t.traitId())).traitVersion(t.traitVersion())
                        .name(t.name()).traitKey(trustedKey(found, t)).rarity(t.rarity()).category(t.category()).description(t.description())
                        .buildGains(t.buildGains()).acquiredIn(t.acquiredIn()).gainsApplied(t.gainsApplied()).build());
            }
        }
        if (f.clans() != null) {
            for (ClanData c : f.clans()) {
                var found = byIdOrName(clanCatalog::findById, clanCatalog::findFirstByName, c.clanId(), c.name());
                if (found.isEmpty()) warnings.add("Clã \"" + c.name() + "\" não existe no catálogo");
                else if (found.get().getVersion() != c.clanVersion()) {
                    warnings.add("Clã \"" + c.name() + "\" tem versão diferente no catálogo (mantido o snapshot do arquivo)");
                }
                s.getClans().add(CharacterClan.builder().sheet(s).clanId(found.map(Clan::getId).orElse(c.clanId())).clanVersion(c.clanVersion())
                        .name(c.name()).buildGains(c.buildGains()).build());
            }
        }
        if (f.knowledge() != null) {
            Set<String> keys = new java.util.HashSet<>();
            for (KnowledgeData k : f.knowledge()) {
                if (k == null || !validText(k.key(), 60) || !validText(k.name(), 100)) {
                    warnings.add("Conhecimento \"" + (k == null ? "" : k.name()) + "\" ignorado (inválido)");
                } else if (keys.add(k.key())) {
                    s.getKnowledge().add(CharacterKnowledge.builder().sheet(s).knowledgeKey(k.key()).name(k.name())
                            .restricted(k.restricted()).level(Math.max(0, Math.min(4, k.level())))
                            .points(Math.max(k.points(), 0)).build());
                }
            }
        }
    }

    private static boolean validText(String v, int max) {
        return v != null && !v.isBlank() && v.length() <= max && !v.contains("<") && !v.contains(">");
    }

    private void saveChildren(CharacterSheet saved, SheetExportFile f, List<String> warnings) {
        if (f.arts() != null) {
            for (ArtData a : f.arts()) {
                var found = byIdOrName(artCatalog::findById, artCatalog::findFirstByName, a.artId(), a.artName());
                if (found.isEmpty()) warnings.add("Arte \"" + a.artName() + "\" não existe no catálogo");
                if (found.isEmpty() && a.artId() == null) { // a ficha exige a arte do catálogo: as técnicas viram avulsas
                    warnings.add("Técnicas da arte \"" + a.artName() + "\" importadas como avulsas");
                    if (a.techniques() != null) for (TechniqueData t : a.techniques()) saveTechnique(saved, null, t);
                    continue;
                }
                CharacterArt art = artRepository.save(CharacterArt.builder().sheet(saved)
                        .artId(found.map(MartialArt::getId).orElse(a.artId()))
                        .artName(a.artName()).category(a.category()).graduation(a.graduation()).status(a.status())
                        .graduationPoints(Math.max(a.graduationPoints(), 0)).build());
                if (a.techniques() != null) for (TechniqueData t : a.techniques()) saveTechnique(saved, art, t);
            }
        }
        if (f.looseTechniques() != null) for (TechniqueData t : f.looseTechniques()) saveTechnique(saved, null, t);
        if (f.instincts() != null) {
            for (InstinctData i : f.instincts()) {
                var found = byIdOrName(instinctCatalog::findById, instinctCatalog::findFirstByName, i.instinctId(), i.name());
                if (found.isEmpty()) warnings.add("Instinto \"" + i.name() + "\" não existe no catálogo");
                instinctRepository.save(CharacterInstinct.builder().sheet(saved)
                        .instinctId(found.map(Instinct::getId).orElse(i.instinctId()))
                        .name(i.name()).rank(i.rank()).description(i.description()).build());
            }
        }
        if (f.rivals() != null) {
            for (RivalData r : f.rivals()) {
                rivalRepository.save(Rival.builder().sheet(saved).name(r.name()).art(r.art()).fights(r.fights())
                        .readBonus(Math.min(Math.max(r.readBonus(), 0), Rival.MAX_READ))
                        .knownTechniques(r.knownTechniques() == null ? new ArrayList<>() : new ArrayList<>(r.knownTechniques()))
                        .build());
            }
        }
    }

    private void saveTechnique(CharacterSheet sheet, CharacterArt art, TechniqueData t) {
        techniqueRepository.save(CharacterTechnique.builder().sheet(sheet).characterArt(art)
                .kind(t.kind() != null ? t.kind() : MoveKind.TECHNIQUE).name(t.name()).graduation(t.graduation())
                .complexity(t.complexity()).trainingPoints(t.trainingPoints()).trainingProgress(t.trainingProgress())
                .state(t.state() != null ? t.state() : TechniqueState.REQUESTED)
                .mastery(t.mastery() != null ? t.mastery() : Mastery.SKETCH).masteryPoints(t.masteryPoints())
                .bonuses(t.bonuses() == null ? new ArrayList<>() : new ArrayList<>(t.bonuses()))
                .borrowedFrom(t.borrowedFrom()).build());
    }

    private SheetExportFile parse(byte[] bytes, String filename) {
        if (bytes == null || bytes.length == 0) throw new InvalidCharacterSheetException("Arquivo vazio");
        if (bytes.length > MAX_BYTES) throw new InvalidCharacterSheetException("O arquivo excede 1 MB");
        if (filename == null || !filename.toLowerCase().endsWith(".json")) {
            throw new InvalidCharacterSheetException("Envie um arquivo .json");
        }
        SheetExportFile f;
        try {
            f = mapper.readValue(bytes, SheetExportFile.class);
        } catch (Exception e) {
            throw new InvalidCharacterSheetException("Arquivo de ficha inválido");
        }
        if (f.schemaVersion() != SheetExportFile.SCHEMA_VERSION) {
            throw new InvalidCharacterSheetException("Versão de arquivo não suportada: " + f.schemaVersion());
        }
        if (f.sheet() == null || f.sheet().name() == null || f.sheet().name().isBlank()) {
            throw new InvalidCharacterSheetException("Arquivo sem dados da ficha");
        }
        return f;
    }

    private static int orDefault(Integer v, int def) {
        return v == null ? def : Math.max(v, 0);
    }

    private static int nonNeg(Integer v) {
        return v == null ? 0 : Math.max(v, 0);
    }

    private static int clampCurrent(String label, Integer v, int max, List<String> warnings) {
        if (v == null) return max;
        if (v > max) {
            warnings.add(label + " atual (" + v + ") acima do máximo (" + max + "): ajustado");
            return max;
        }
        return Math.max(v, 0);
    }

    /** Procura no catálogo pelo id do arquivo e, se não achar, pelo nome. */
    /** A chave do arquivo não vale: só a do traço global, ativo e de mesmo nome dá mecânica. */
    private static String trustedKey(java.util.Optional<TraitDefinition> found, TraitData t) {
        return found.filter(d -> d.getCampaignId() == null && !d.isRetired() && d.getName().equalsIgnoreCase(t.name()))
                .map(TraitDefinition::getKey).orElse(null);
    }

    private static <T> java.util.Optional<T> byIdOrName(java.util.function.Function<UUID, java.util.Optional<T>> byId,
                                                         java.util.function.Function<String, java.util.Optional<T>> byName,
                                                         UUID id, String name) {
        java.util.Optional<T> found = id == null ? java.util.Optional.empty() : byId.apply(id);
        return found.isPresent() || name == null ? found : byName.apply(name);
    }
}
