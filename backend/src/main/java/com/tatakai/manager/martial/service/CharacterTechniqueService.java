package com.tatakai.manager.martial.service;

import com.tatakai.manager.trait.service.TraitRegistry;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.catalog.dto.request.ReviewArtRequest;
import com.tatakai.manager.catalog.entity.ArtBase;
import com.tatakai.manager.catalog.entity.ArtCategory;
import com.tatakai.manager.catalog.entity.ArtStatus;
import com.tatakai.manager.catalog.entity.ArtTechnique;
import com.tatakai.manager.catalog.entity.BorrowedTechnique;
import com.tatakai.manager.catalog.entity.Graduation;
import com.tatakai.manager.catalog.entity.MartialArt;
import com.tatakai.manager.catalog.entity.MoveKind;
import com.tatakai.manager.catalog.repository.MartialArtRepository;
import com.tatakai.manager.catalog.service.rules.AssemblyRules;
import com.tatakai.manager.martial.dto.request.CharacterArtRequest;
import com.tatakai.manager.martial.dto.request.GraduateRequest;
import com.tatakai.manager.martial.dto.request.GraduationRequest;
import com.tatakai.manager.martial.dto.request.LearnLooseRequest;
import com.tatakai.manager.martial.dto.request.LearnMoveRequest;
import com.tatakai.manager.martial.dto.request.LevelUpRequest;
import com.tatakai.manager.martial.dto.request.MasteryRequest;
import com.tatakai.manager.martial.dto.request.PointsRequest;
import com.tatakai.manager.martial.dto.request.TechniqueStateRequest;
import com.tatakai.manager.martial.dto.response.CharacterArtResponse;
import com.tatakai.manager.martial.dto.response.CharacterTechniqueResponse;
import com.tatakai.manager.martial.dto.response.SheetMartialResponse;
import com.tatakai.manager.martial.entity.CharacterArt;
import com.tatakai.manager.martial.entity.CharacterArtStatus;
import com.tatakai.manager.martial.entity.CharacterTechnique;
import com.tatakai.manager.martial.entity.Mastery;
import com.tatakai.manager.martial.entity.MasteryBonus;
import com.tatakai.manager.martial.entity.TechniqueState;
import com.tatakai.manager.martial.repository.CharacterArtRepository;
import com.tatakai.manager.martial.repository.CharacterTechniqueRepository;
import com.tatakai.manager.martial.service.rules.MasteryRules;
import com.tatakai.manager.npc.entity.CampaignNpc;
import com.tatakai.manager.npc.repository.CampaignNpcRepository;
import com.tatakai.manager.progression.service.rules.ProgressionRules;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import com.tatakai.manager.sheet.dto.response.SheetUpdateMessage;
import com.tatakai.manager.sheet.entity.ActivityCategory;
import com.tatakai.manager.sheet.entity.ActorRole;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.exception.CharacterSheetNotFoundException;
import com.tatakai.manager.sheet.exception.InvalidCharacterSheetException;
import com.tatakai.manager.sheet.exception.SheetEntryNotFoundException;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.sheet.service.SheetActivityLogService;
import com.tatakai.manager.timeskip.entity.TimeSkip;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Artes e técnicas na ficha + maestria (F3b, PLANO §16). Jogador pede; Mestre aprova e lança pontos. */
@Service
public class CharacterTechniqueService {

    private final TraitRegistry traits;
    private final CharacterSheetRepository sheetRepository;
    private final CampaignMemberRepository memberRepository;
    private final CampaignNpcRepository campaignNpcRepository;
    private final CharacterArtRepository characterArtRepository;
    private final CharacterTechniqueRepository techniqueRepository;
    private final MartialArtRepository martialArtRepository;
    private final SheetActivityLogService activityLog;
    private final ApplicationEventPublisher events;
    private final com.tatakai.manager.sheet.repository.NpcSheetVisibilityRepository npcVisibilityRepository;
    private final com.tatakai.manager.progression.repository.TrainingEntryRepository trainingEntryRepository;

    private record Ctx(CharacterSheet sheet, UUID actorId, String actorName, boolean master) {
        ActorRole role() {
            return master ? ActorRole.MASTER : ActorRole.PLAYER;
        }
    }

    public CharacterTechniqueService(CharacterSheetRepository sheetRepository,
                                     CampaignMemberRepository memberRepository,
                                     CampaignNpcRepository campaignNpcRepository,
                                     CharacterArtRepository characterArtRepository,
                                     CharacterTechniqueRepository techniqueRepository,
                                     MartialArtRepository martialArtRepository,
                                     SheetActivityLogService activityLog,
                                     ApplicationEventPublisher events,
                                     com.tatakai.manager.sheet.repository.NpcSheetVisibilityRepository npcVisibilityRepository, TraitRegistry traits,
                                     com.tatakai.manager.progression.repository.TrainingEntryRepository trainingEntryRepository) {
        this.trainingEntryRepository = trainingEntryRepository;
        this.traits = traits;
        this.npcVisibilityRepository = npcVisibilityRepository;
        this.sheetRepository = sheetRepository;
        this.memberRepository = memberRepository;
        this.campaignNpcRepository = campaignNpcRepository;
        this.characterArtRepository = characterArtRepository;
        this.techniqueRepository = techniqueRepository;
        this.martialArtRepository = martialArtRepository;
        this.activityLog = activityLog;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public SheetMartialResponse get(UUID sheetId, UUID requesterId) {
        return response(load(sheetId, requesterId).sheet());
    }

    /**
     * Leitura marcial da ficha de NPC por quem está na campanha. Mestre vê tudo; jogador só o que o Mestre liberou
     * (ARTS/BASES/TECHNIQUES). Sem ARTS, as técnicas/bases liberadas saem sem a arte (characterArtId e borrowedFrom nulos).
     * Ficha leve (combatReady=false) devolve vazio.
     */
    @Transactional(readOnly = true)
    public SheetMartialResponse getNpcMartialInCampaign(UUID campaignId, UUID npcId, UUID requesterId) {
        CampaignMember member = memberRepository.findByCampaignIdAndUserId(campaignId, requesterId)
                .orElseThrow(() -> new AccessDeniedException("Você não pertence a esta campanha"));
        CampaignNpc cn = campaignNpcRepository.findByCampaignIdAndNpcId(campaignId, npcId)
                .orElseThrow(com.tatakai.manager.npc.exception.NpcNotFoundException::new);
        boolean master = member.getRole() == Role.MASTER;
        if (!master && !cn.isVisible()) throw new com.tatakai.manager.npc.exception.NpcNotFoundException();
        CharacterSheet sheet = sheetRepository.findByNpcId(npcId).orElseThrow(CharacterSheetNotFoundException::new);
        if (!sheet.isCombatReady()) return new SheetMartialResponse(List.of(), List.of());
        SheetMartialResponse full = response(sheet);
        if (master) return full;
        var visible = com.tatakai.manager.sheet.service.rules.NpcVisibilityRules.visible(
                npcVisibilityRepository.findByCampaignNpcId(cn.getId()));
        boolean arts = visible.contains(com.tatakai.manager.sheet.entity.SheetSection.ARTS);
        boolean bases = visible.contains(com.tatakai.manager.sheet.entity.SheetSection.BASES);
        boolean techs = visible.contains(com.tatakai.manager.sheet.entity.SheetSection.TECHNIQUES);
        List<CharacterTechniqueResponse> moves = full.techniques().stream()
                .filter(t -> t.kind() == MoveKind.BASE ? bases : techs)
                .map(t -> arts ? t : new CharacterTechniqueResponse(t.id(), null, t.kind(), t.name(), t.graduation(),
                        t.complexity(), t.trainingPoints(), t.trainingProgress(), t.state(), t.mastery(),
                        t.masteryPoints(), t.nextLevelCost(), t.bonuses(), null, t.assembled(), t.taughtBy(), t.detail()))
                .toList();
        return new SheetMartialResponse(arts ? full.arts() : List.of(), moves);
    }

    // ---------------------------------------------------------------- artes

    @Transactional
    public SheetMartialResponse requestArt(UUID sheetId, CharacterArtRequest req, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        MartialArt art = martialArtRepository.findById(req.artId()).orElseThrow(SheetEntryNotFoundException::new);
        if (art.getStatus() != null && art.getStatus() != ArtStatus.APPROVED) {
            throw new InvalidCharacterSheetException("A arte ainda não foi aprovada no catálogo");
        }
        if (characterArtRepository.existsBySheetIdAndArtId(sheetId, art.getId())) {
            throw new InvalidCharacterSheetException("A ficha já possui esta arte");
        }
        CharacterArt ca = characterArtRepository.save(CharacterArt.builder().sheet(c.sheet()).artId(art.getId())
                .artName(art.getName()).category(art.getCategory()).graduation(Graduation.BEGINNER)
                .status(c.master() ? CharacterArtStatus.ACTIVE : CharacterArtStatus.REQUESTED)
                .learningPoints(!c.master() && Boolean.TRUE.equals(req.learning()) ? 0 : null).build());
        if (c.master()) grantBases(c.sheet(), ca, art, Graduation.GENERIC, Graduation.BEGINNER);
        return finish(c, c.master() ? "ADD_ART" : "REQUEST_ART", "art", null, art.getName());
    }

    @Transactional
    public SheetMartialResponse reviewArt(UUID sheetId, UUID characterArtId, ReviewArtRequest req, UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        CharacterArt ca = art(c, characterArtId);
        if (ca.getStatus() != CharacterArtStatus.REQUESTED) {
            throw new InvalidCharacterSheetException("A arte não está aguardando aprovação");
        }
        if (Boolean.TRUE.equals(req.approved())) {
            if (ca.getLearningPoints() != null) {
                // Aprendizagem (livro): a arte só fica ativa, com as bases, depois de 6 treinos no dojo
                ca.setStatus(CharacterArtStatus.LEARNING);
                for (var e : trainingEntryRepository.findBySheetIdAndCharacterArtIdAndStatus(sheetId, ca.getId(),
                        com.tatakai.manager.progression.entity.TrainingEntryStatus.AWAITING)) {
                    applyLearningTraining(ca);
                    e.setStatus(com.tatakai.manager.progression.entity.TrainingEntryStatus.APPLIED);
                }
                return finish(c, "APPROVE_ART", "art", null, ca.getArtName());
            }
            ca.setStatus(CharacterArtStatus.ACTIVE);
            martialArtRepository.findById(ca.getArtId())
                    .ifPresent(art -> grantBases(c.sheet(), ca, art, Graduation.GENERIC, ca.getGraduation()));
            return finish(c, "APPROVE_ART", "art", null, ca.getArtName());
        }
        for (var e : trainingEntryRepository.findBySheetIdAndCharacterArtIdAndStatus(sheetId, ca.getId(),
                com.tatakai.manager.progression.entity.TrainingEntryStatus.AWAITING)) {
            e.setStatus(com.tatakai.manager.progression.entity.TrainingEntryStatus.LOST);
        }
        characterArtRepository.delete(ca);
        return finish(c, "REJECT_ART", "art", ca.getArtName(), null);
    }

    @Transactional
    public SheetMartialResponse setGraduation(UUID sheetId, UUID characterArtId, GraduationRequest req, UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        CharacterArt ca = art(c, characterArtId);
        Graduation before = ca.getGraduation();
        ca.setGraduation(req.graduation());
        if (ca.getStatus() == CharacterArtStatus.ACTIVE && req.graduation().compareTo(before) > 0) {
            Graduation from = Graduation.values()[before.ordinal() + 1];
            martialArtRepository.findById(ca.getArtId())
                    .ifPresent(art -> grantBases(c.sheet(), ca, art, from, req.graduation()));
        }
        return finish(c, "SET_ART_GRADUATION", "art:" + ca.getArtName(), before, req.graduation());
    }

    /** RN-PROG-09: gradua se todos os requisitos fecham; zera os pontos e concede as bases da nova graduação. */
    @Transactional
    public SheetMartialResponse graduate(UUID sheetId, UUID characterArtId, GraduateRequest req, UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        CharacterArt ca = art(c, characterArtId);
        Graduation next = ca.getStatus() == CharacterArtStatus.ACTIVE
                ? ProgressionRules.nextGraduation(ca.getGraduation()) : null;
        if (next == null) throw new InvalidCharacterSheetException("Esta arte não tem próxima graduação");
        MartialArt art = martialArtRepository.findById(ca.getArtId()).orElseThrow(SheetEntryNotFoundException::new);
        List<CharacterTechnique> all = techniqueRepository.findBySheetIdOrderByCreatedAt(sheetId);
        List<String> missing = requirements(c.sheet(), ca, art, all, Boolean.TRUE.equals(req.duelWon())).stream()
                .filter(r -> !r.met()).map(r -> r.key() + " (" + r.detail() + ")").toList();
        if (!missing.isEmpty()) {
            throw new InvalidCharacterSheetException("Requisitos de graduação pendentes: " + String.join(", ", missing));
        }
        Graduation before = ca.getGraduation();
        ca.setGraduation(next);
        ca.setGraduationPoints(0);
        ca.setSenseiNpcIds(new java.util.ArrayList<>());
        grantBases(c.sheet(), ca, art, next, next);
        return finish(c, "GRADUATE", "art:" + ca.getArtName(), before, next);
    }

    /** Ajuste manual dos pontos de graduação (ex.: instrutor Educador +1 / Sábio +2). */
    @Transactional
    public SheetMartialResponse addGraduationPoints(UUID sheetId, UUID characterArtId, PointsRequest req,
                                                    UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        CharacterArt ca = art(c, characterArtId);
        int before = ca.getGraduationPoints();
        ca.setGraduationPoints(Math.max(0, before + req.points()));
        return finish(c, "ADJUST_GRADUATION_POINTS", "graduation:" + ca.getArtName(), before, ca.getGraduationPoints());
    }

    /** Aprendizagem: +1 treino no dojo; com 6 a arte fica ativa e recebe as bases. Devolve o texto, ou null se não rendeu. */
    public String applyLearningTraining(CharacterArt ca) {
        if (ca.getStatus() != CharacterArtStatus.LEARNING || ca.getLearningPoints() == null) return null;
        ca.setLearningPoints(Math.min(LEARNING_COST, ca.getLearningPoints() + 1));
        if (ca.getLearningPoints() >= LEARNING_COST) {
            ca.setStatus(CharacterArtStatus.ACTIVE);
            martialArtRepository.findById(ca.getArtId())
                    .ifPresent(art -> grantBases(ca.getSheet(), ca, art, Graduation.GENERIC, ca.getGraduation()));
            return "aprendizagem concluída: arte ativa";
        }
        return "aprendizagem " + ca.getLearningPoints() + "/" + LEARNING_COST;
    }

    private static final int LEARNING_COST = 6;

    /** Treino de graduação vindo do TimeSkip: 1 ponto, sem TAL (§7.7). Devolve o texto, ou null se não rendeu. */
    public String applyGraduationTraining(CharacterArt ca) {
        return applyGraduationTraining(ca, 1);
    }

    /** Treino de graduação com `points` pontos (Sensei: 2 ou 3). */
    public String applyGraduationTraining(CharacterArt ca, int points) {
        if (ca.getStatus() != CharacterArtStatus.ACTIVE || ProgressionRules.nextGraduation(ca.getGraduation()) == null) {
            return null;
        }
        MartialArt art = martialArtRepository.findById(ca.getArtId()).orElse(null);
        ca.setGraduationPoints(ProgressionRules.addGraduationPoints(ca.getGraduationPoints(), points,
                ca.getGraduation(), general(art)));
        return "graduação " + ca.getGraduationPoints();
    }

    @Transactional
    public SheetMartialResponse removeArt(UUID sheetId, UUID characterArtId, UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        CharacterArt ca = art(c, characterArtId);
        techniqueRepository.deleteAll(techniqueRepository.findByCharacterArtId(ca.getId()));
        characterArtRepository.delete(ca);
        return finish(c, "REMOVE_ART", "art", ca.getArtName(), null);
    }

    // ---------------------------------------------------------------- técnicas e bases

    @Transactional
    public SheetMartialResponse learn(UUID sheetId, LearnMoveRequest req, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        CharacterArt ca = art(c, req.characterArtId());
        if (ca.getStatus() != CharacterArtStatus.ACTIVE) {
            throw new InvalidCharacterSheetException("A arte ainda não foi aprovada pelo Mestre");
        }
        MartialArt art = martialArtRepository.findById(ca.getArtId()).orElseThrow(SheetEntryNotFoundException::new);
        BorrowedTechnique borrowed = req.kind() != MoveKind.TECHNIQUE || art.getBorrowed() == null ? null
                : art.getBorrowed().stream().filter(b -> b.getName().equals(req.name())).findFirst().orElse(null);
        Move move = borrowed == null ? findMove(art, req.kind(), req.name()) : borrowedMove(c.sheet(), borrowed);
        // O jogador já pode pedir a próxima graduação para treiná-la no mesmo TimeSkip; a aprovação espera graduar
        Graduation next = ProgressionRules.nextGraduation(ca.getGraduation());
        Graduation limit = c.master() || next == null ? ca.getGraduation() : next;
        if (!c.master() && move.graduation().ordinal() > limit.ordinal()) { // o Mestre concede qualquer técnica da arte
            throw new InvalidCharacterSheetException("Graduação da arte insuficiente para " + move.name());
        }
        boolean already = techniqueRepository.findBySheetIdOrderByCreatedAt(sheetId).stream()
                .anyMatch(t -> ca.getId().equals(t.artIdOrNull()) && t.getKind() == req.kind()
                        && t.getName().equals(move.name()));
        if (already) throw new InvalidCharacterSheetException("A ficha já possui " + move.name());

        techniqueRepository.save(CharacterTechnique.builder().sheet(c.sheet()).characterArt(ca).kind(req.kind())
                .name(move.name()).graduation(move.graduation()).complexity(move.complexity())
                .trainingPoints(move.trainingPoints()).trainingProgress(0)
                .state(c.master() ? TechniqueState.IN_TRAINING : TechniqueState.REQUESTED)
                .mastery(Mastery.STANDARD).masteryPoints(0).bonuses(new ArrayList<>())
                .borrowedFrom(borrowed == null ? null : borrowed.getArt()).build());
        return finish(c, c.master() ? "ADD_TECHNIQUE" : "REQUEST_TECHNIQUE", "technique", null, move.name());
    }

    /**
     * Técnica/base avulsa (sem arte na ficha): copiada ou adquirida por outro meio. Sem checagem de graduação;
     * jogador pede (REQUESTED) e o Mestre concede direto (IN_TRAINING). Duplicata avulsa de mesmo tipo/nome -> 400.
     */
    @Transactional
    public SheetMartialResponse learnLoose(UUID sheetId, LearnLooseRequest req, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        Move move;
        ArtTechnique techAsm = null;
        ArtBase baseAsm = null;
        if (req.artId() != null) {
            MartialArt art = martialArtRepository.findById(req.artId()).orElseThrow(SheetEntryNotFoundException::new);
            move = findMove(art, req.kind(), req.name());
        } else if (req.technique() != null || req.base() != null) {
            // montada na hora: conferida pelas regras da Criação Marcial (categoria Criada)
            boolean base = req.kind() == MoveKind.BASE;
            if (base ? req.base() == null : req.technique() == null) {
                throw new InvalidCharacterSheetException("Envie a montagem do tipo escolhido");
            }
            var check = base ? AssemblyRules.checkBase(ArtCategory.CREATED, req.base())
                    : AssemblyRules.checkTechnique(ArtCategory.CREATED, req.technique());
            var issues = check.issues().stream().filter(i -> !i.contains("acima do teto")).toList();
            if (!issues.isEmpty()) throw new InvalidCharacterSheetException(String.join("; ", issues));
            Graduation g = base ? req.base().getGraduation() : req.technique().getGraduation();
            move = new Move(req.name().trim(), g == null ? grad(null) : g, check.finalComplexity(), check.trainingPoints());
            if (base) baseAsm = req.base(); else techAsm = req.technique();
            if (base) baseAsm.setName(move.name()); else techAsm.setName(move.name());
        } else {
            int complexity = or(req.complexity(), 1);
            move = new Move(req.name().trim(), grad(req.graduation()), complexity, or(req.trainingPoints(), 3 * complexity));
        }
        boolean already = techniqueRepository.findBySheetIdOrderByCreatedAt(sheetId).stream()
                .anyMatch(t -> t.getCharacterArt() == null && t.getKind() == req.kind() && t.getName().equals(move.name()));
        if (already) throw new InvalidCharacterSheetException("A ficha já possui " + move.name() + " avulsa");

        techniqueRepository.save(CharacterTechnique.builder().sheet(c.sheet()).characterArt(null).kind(req.kind())
                .name(move.name()).graduation(move.graduation()).complexity(move.complexity())
                .trainingPoints(move.trainingPoints()).trainingProgress(0)
                .state(c.master() ? TechniqueState.IN_TRAINING : TechniqueState.REQUESTED)
                .techniqueAssembly(techAsm).baseAssembly(baseAsm)
                .mastery(Mastery.STANDARD).masteryPoints(0).bonuses(new ArrayList<>()).build());
        return finish(c, c.master() ? "ADD_LOOSE_TECHNIQUE" : "REQUEST_LOOSE_TECHNIQUE", "technique", null, move.name());
    }

    /**
     * Ensinar uma avulsa a outra ficha da campanha. Quem ensina é o dono da ficha de origem (ou o Mestre); a cópia
     * vai para a ficha de destino como pedido (REQUESTED), ou direto em treino se quem ensina é o Mestre.
     */
    @Transactional
    public SheetMartialResponse teach(UUID sheetId, UUID techniqueId, UUID targetSheetId, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        CharacterTechnique src = technique(c, techniqueId);
        if (src.getCharacterArt() != null) throw new InvalidCharacterSheetException("Só técnicas e bases avulsas podem ser ensinadas");
        if (src.getState() == TechniqueState.REQUESTED) throw new InvalidCharacterSheetException("A técnica ainda não foi aprovada");
        CharacterSheet target = sheetRepository.findById(targetSheetId).orElseThrow(CharacterSheetNotFoundException::new);
        if (target.isNpcSheet() || c.sheet().isNpcSheet()
                || !target.getCampaignMember().getCampaign().getId().equals(c.sheet().getCampaignMember().getCampaign().getId())) {
            throw new InvalidCharacterSheetException("A ficha de destino deve ser de um personagem da mesma campanha");
        }
        if (target.getId().equals(c.sheet().getId())) throw new InvalidCharacterSheetException("Escolha outra ficha");
        boolean dup = techniqueRepository.findBySheetIdOrderByCreatedAt(target.getId()).stream()
                .anyMatch(t -> t.getCharacterArt() == null && t.getKind() == src.getKind() && t.getName().equals(src.getName()));
        if (dup) throw new InvalidCharacterSheetException("A ficha de destino já possui " + src.getName() + " avulsa");
        String teacher = c.sheet().getName() != null ? c.sheet().getName() : c.actorName();
        techniqueRepository.save(CharacterTechnique.builder().sheet(target).characterArt(null).kind(src.getKind())
                .name(src.getName()).graduation(src.getGraduation()).complexity(src.getComplexity())
                .trainingPoints(src.getTrainingPoints()).trainingProgress(0)
                .state(c.master() ? TechniqueState.IN_TRAINING : TechniqueState.REQUESTED)
                .techniqueAssembly(src.getTechniqueAssembly()).baseAssembly(src.getBaseAssembly()).taughtBy(teacher)
                .mastery(Mastery.STANDARD).masteryPoints(0).bonuses(new ArrayList<>()).build());
        finish(new Ctx(target, c.actorId(), c.actorName(), c.master()), "TEACH_LOOSE_TECHNIQUE", "technique", teacher, src.getName());
        return response(c.sheet());
    }

    @Transactional
    public SheetMartialResponse reviewTechnique(UUID sheetId, UUID techniqueId, ReviewArtRequest req, UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        CharacterTechnique t = technique(c, techniqueId);
        if (t.getState() != TechniqueState.REQUESTED) {
            throw new InvalidCharacterSheetException("A técnica não está aguardando aprovação");
        }
        if (Boolean.TRUE.equals(req.approved())) {
            CharacterArt own = t.getCharacterArt();
            if (own != null && t.getGraduation().ordinal() > own.getGraduation().ordinal()) {
                throw new InvalidCharacterSheetException("Gradue a arte " + own.getArtName()
                        + " antes de aprovar " + t.getName() + " (os treinos feitos ficam guardados)");
            }
            t.setState(TechniqueState.IN_TRAINING);
            // treinos feitos enquanto o pedido esperava entram agora
            for (var e : trainingEntryRepository.findBySheetIdAndTechniqueIdAndStatus(sheetId, t.getId(),
                    com.tatakai.manager.progression.entity.TrainingEntryStatus.AWAITING)) {
                applyTraining(t, e.getGain());
                e.setStatus(com.tatakai.manager.progression.entity.TrainingEntryStatus.APPLIED);
            }
            return finish(c, "APPROVE_TECHNIQUE", "technique:" + t.getName(), TechniqueState.REQUESTED,
                    TechniqueState.IN_TRAINING);
        }
        for (var e : trainingEntryRepository.findBySheetIdAndTechniqueIdAndStatus(sheetId, t.getId(),
                com.tatakai.manager.progression.entity.TrainingEntryStatus.AWAITING)) {
            e.setStatus(com.tatakai.manager.progression.entity.TrainingEntryStatus.LOST);
        }
        techniqueRepository.delete(t);
        return finish(c, "REJECT_TECHNIQUE", "technique", t.getName(), null);
    }

    /** Pontos de treino; ao completar o PT entra ativa (ou guardada, sem espaço). F4 automatiza via TimeSkip. */
    @Transactional
    public SheetMartialResponse train(UUID sheetId, UUID techniqueId, PointsRequest req, UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        CharacterTechnique t = technique(c, techniqueId);
        if (t.getState() != TechniqueState.IN_TRAINING) {
            throw new InvalidCharacterSheetException("A técnica não está em treino");
        }
        if (req.points() <= 0) throw new InvalidCharacterSheetException("Informe pontos de treino positivos");
        int before = t.getTrainingProgress();
        t.setTrainingProgress(Math.min(t.getTrainingPoints(), before + req.points()));
        if (t.getTrainingProgress() >= t.getTrainingPoints()) {
            List<CharacterTechnique> all = techniqueRepository.findBySheetIdOrderByCreatedAt(sheetId);
            if (hasRoom(all, t, TechniqueState.ACTIVE)) t.setState(TechniqueState.ACTIVE);
            else if (hasRoom(all, t, TechniqueState.STORED)) t.setState(TechniqueState.STORED);
            else throw new InvalidCharacterSheetException("Sem espaço para ativar ou guardar " + t.getName());
        }
        return finish(c, "TRAIN_TECHNIQUE", "training:" + t.getName(), before, t.getTrainingProgress());
    }

    /**
     * Treino de técnica vindo do TimeSkip (F4a), sem checagem de acesso: progresso se em treino (ativa ao completar),
     * pontos de maestria se aprendida. Devolve o texto do que aconteceu, ou null se não rendeu.
     */
    public String applyTraining(CharacterTechnique t, int points) {
        if (t.getState() == TechniqueState.IN_TRAINING) {
            t.setTrainingProgress(Math.min(t.getTrainingPoints(), t.getTrainingProgress() + points));
            if (t.getTrainingProgress() >= t.getTrainingPoints()) {
                List<CharacterTechnique> all = techniqueRepository.findBySheetIdOrderByCreatedAt(t.getSheet().getId());
                if (hasRoom(all, t, TechniqueState.ACTIVE)) t.setState(TechniqueState.ACTIVE);
                else if (hasRoom(all, t, TechniqueState.STORED)) t.setState(TechniqueState.STORED);
            }
            return "treino " + t.getTrainingProgress() + "/" + t.getTrainingPoints();
        }
        Integer cap = MasteryRules.nextLevelCost(t.getTrainingPoints(), t.getMastery());
        if ((t.getState() == TechniqueState.ACTIVE || t.getState() == TechniqueState.STORED) && cap != null
                && t.getMasteryPoints() < cap) {
            t.setMasteryPoints(Math.min(cap, t.getMasteryPoints() + points));
            return "maestria " + t.getMasteryPoints() + "/" + cap;
        }
        return null;
    }

    @Transactional
    public SheetMartialResponse setState(UUID sheetId, UUID techniqueId, TechniqueStateRequest req, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        CharacterTechnique t = technique(c, techniqueId);
        TechniqueState target = req.state();
        if ((target != TechniqueState.ACTIVE && target != TechniqueState.STORED)
                || (t.getState() != TechniqueState.ACTIVE && t.getState() != TechniqueState.STORED)) {
            throw new InvalidCharacterSheetException("Só técnicas aprendidas alternam entre ativa e guardada");
        }
        if (t.getState() == target) return response(c.sheet());
        if (!hasRoom(techniqueRepository.findBySheetIdOrderByCreatedAt(sheetId), t, target)) {
            throw new InvalidCharacterSheetException(target == TechniqueState.ACTIVE
                    ? "Sem espaço ativo nesta graduação (máx. " + activeSlots(c.sheet()) + ")"
                    : "Sem espaço para guardar nesta graduação (máx. " + MasteryRules.MAX_STORED_PER_GRADUATION + ")");
        }
        TechniqueState before = t.getState();
        t.setState(target);
        return finish(c, "SET_TECHNIQUE_STATE", "technique:" + t.getName(), before, target);
    }

    @Transactional
    public SheetMartialResponse addMasteryPoints(UUID sheetId, UUID techniqueId, PointsRequest req, UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        CharacterTechnique t = learned(technique(c, techniqueId));
        if (req.points() <= 0) throw new InvalidCharacterSheetException("Informe pontos de maestria positivos");
        Integer cap = MasteryRules.nextLevelCost(t.getTrainingPoints(), t.getMastery());
        if (cap == null) throw new InvalidCharacterSheetException("Este nível de maestria não acumula pontos");
        int before = t.getMasteryPoints();
        t.setMasteryPoints(Math.min(cap, before + req.points()));
        return finish(c, "ADJUST_MASTERY_POINTS", "mastery:" + t.getName(), before, t.getMasteryPoints());
    }

    @Transactional
    public SheetMartialResponse levelUp(UUID sheetId, UUID techniqueId, LevelUpRequest req, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        CharacterTechnique t = learned(technique(c, techniqueId));
        Mastery next = MasteryRules.nextLevel(t.getMastery());
        if (next == null) throw new InvalidCharacterSheetException("Este nível de maestria não sobe por pontos");
        int cost = MasteryRules.levelCost(t.getTrainingPoints(), next);
        if (t.getMasteryPoints() < cost) {
            throw new InvalidCharacterSheetException("Pontos de maestria insuficientes (" + t.getMasteryPoints()
                    + " de " + cost + ")");
        }
        if (!MasteryRules.bonusAllowed(t.getKind(), req.bonus(), t.getBonuses())) {
            throw new InvalidCharacterSheetException("Bonificação inválida para este item");
        }
        Mastery before = t.getMastery();
        t.setMasteryPoints(t.getMasteryPoints() - cost);
        t.setMastery(next);
        List<MasteryBonus> bonuses = new ArrayList<>(t.getBonuses());
        bonuses.add(req.bonus());
        if (next == Mastery.MASTERED) bonuses.add(MasteryBonus.APEX);
        t.setBonuses(bonuses);
        return finish(c, "LEVEL_UP", "mastery:" + t.getName(), before, next);
    }

    @Transactional
    public SheetMartialResponse setMastery(UUID sheetId, UUID techniqueId, MasteryRequest req, UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        CharacterTechnique t = technique(c, techniqueId);
        Mastery before = t.getMastery();
        t.setMastery(req.mastery());
        t.setMasteryPoints(0);
        t.setBonuses(MasteryRules.bonusesFor(req.mastery(), t.getBonuses()));
        return finish(c, "SET_MASTERY", "mastery:" + t.getName(), before, req.mastery());
    }

    @Transactional
    public SheetMartialResponse removeTechnique(UUID sheetId, UUID techniqueId, UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        CharacterTechnique t = technique(c, techniqueId);
        techniqueRepository.delete(t);
        return finish(c, "REMOVE_TECHNIQUE", "technique", t.getName(), null);
    }

    // ---------------------------------------------------------------- apoio

    private record Move(String name, Graduation graduation, int complexity, int trainingPoints) {}

    /** Snapshot do movimento: números do livro; sem eles, os calculados pela montagem. */
    private static Move findMove(MartialArt art, MoveKind kind, String name) {
        if (kind == MoveKind.TECHNIQUE) {
            for (ArtTechnique t : art.getTechniques()) {
                if (t.getName().equals(name)) {
                    var check = AssemblyRules.checkTechnique(art.getCategory(), t);
                    return new Move(t.getName(), grad(t.getGraduation()), or(t.getComplexity(), check.finalComplexity()),
                            or(t.getTrainingPoints(), check.trainingPoints()));
                }
            }
        } else {
            for (ArtBase b : art.getBases()) {
                if (b.getName().equals(name)) {
                    var check = AssemblyRules.checkBase(art.getCategory(), b);
                    return new Move(b.getName(), grad(b.getGraduation()), or(b.getComplexity(), check.finalComplexity()),
                            or(b.getTrainingPoints(), check.trainingPoints()));
                }
            }
        }
        throw new SheetEntryNotFoundException();
    }

    private List<ProgressionRules.Requirement> requirements(CharacterSheet s, CharacterArt ca, MartialArt art,
                                                            List<CharacterTechnique> all, boolean duelWon) {
        Graduation next = ProgressionRules.nextGraduation(ca.getGraduation());
        List<Mastery> learned = all.stream().filter(t -> ca.getId().equals(t.artIdOrNull())
                        && t.getKind() == MoveKind.TECHNIQUE && t.getGraduation() == ca.getGraduation()
                        && (t.getState() == TechniqueState.ACTIVE || t.getState() == TechniqueState.STORED))
                .map(CharacterTechnique::getMastery).toList();
        int masters = (int) characterArtRepository.findBySheetIdOrderByCreatedAt(s.getId()).stream()
                .filter(a -> a.getGraduation() == Graduation.MASTER).count();
        return ProgressionRules.graduationRequirements(next, learned, s.getFightExperience(), masters,
                ca.getGraduationPoints(), general(art), duelWon);
    }

    /** Arte "Geral" (ex.: Combate Desarmado - Geral) tem custo de graduação maior. */
    public static boolean general(MartialArt art) {
        return art != null && art.getMartialType() != null && art.getMartialType().contains("Geral");
    }

    /** Bases da arte com graduação entre `from` e `to` (inclusive) que a ficha ainda não tem: ACTIVE, Padrão. */
    private void grantBases(CharacterSheet s, CharacterArt ca, MartialArt art, Graduation from, Graduation to) {
        List<CharacterTechnique> all = techniqueRepository.findBySheetIdOrderByCreatedAt(s.getId());
        for (ArtBase b : art.getBases()) {
            Graduation g = grad(b.getGraduation());
            boolean has = all.stream().anyMatch(t -> ca.getId().equals(t.artIdOrNull())
                    && t.getKind() == MoveKind.BASE && t.getName().equals(b.getName()));
            if (has || g.compareTo(from) < 0 || g.compareTo(to) > 0) continue;
            Move m = findMove(art, MoveKind.BASE, b.getName());
            techniqueRepository.save(CharacterTechnique.builder().sheet(s).characterArt(ca).kind(MoveKind.BASE)
                    .name(m.name()).graduation(g).complexity(m.complexity()).trainingPoints(m.trainingPoints())
                    .trainingProgress(m.trainingPoints()).state(TechniqueState.ACTIVE).mastery(Mastery.STANDARD)
                    .masteryPoints(0).bonuses(new ArrayList<>()).build());
        }
    }

    /** Técnica emprestada: números da arte de origem, graduação da tabela da arte que empresta. */
    private Move borrowedMove(CharacterSheet s, BorrowedTechnique b) {
        List<MartialArt> pool = new ArrayList<>(martialArtRepository.findByCampaignIdIsNull());
        if (!s.isNpcSheet()) pool.addAll(martialArtRepository.findByCampaignId(s.getCampaignMember().getCampaign().getId()));
        MartialArt source = pool.stream().filter(a -> a.getName().equals(b.getArt())).findFirst()
                .orElseThrow(SheetEntryNotFoundException::new);
        Move m = findMove(source, MoveKind.TECHNIQUE, b.getName());
        return new Move(m.name(), grad(b.getGraduation()), m.complexity(), m.trainingPoints());
    }

    private static Graduation grad(Graduation g) {
        return g == null ? Graduation.GENERIC : g;
    }

    private static int or(Integer v, int fallback) {
        return v == null ? fallback : v;
    }

    /** Espaço livre para `target` na mesma arte e graduação (bases e avulsas não têm limite). */
    private int activeSlots(CharacterSheet s) {
        return MasteryRules.MAX_ACTIVE_PER_GRADUATION + traits.mods(s).techniqueSlotsBonus();
    }

    private boolean hasRoom(List<CharacterTechnique> all, CharacterTechnique t, TechniqueState target) {
        if (t.getKind() == MoveKind.BASE || t.getCharacterArt() == null) return true;
        int max = target == TechniqueState.ACTIVE
                ? activeSlots(t.getSheet()) : MasteryRules.MAX_STORED_PER_GRADUATION;
        List<CharacterTechnique> same = all.stream().filter(o -> !o.getId().equals(t.getId())
                && o.getKind() == MoveKind.TECHNIQUE && o.getState() == target && o.getGraduation() == t.getGraduation()
                && t.artIdOrNull().equals(o.artIdOrNull())).toList();
        // RN: só 1 técnica emprestada ativa por graduação
        if (target == TechniqueState.ACTIVE && t.getBorrowedFrom() != null
                && same.stream().anyMatch(o -> o.getBorrowedFrom() != null)) return false;
        return same.size() < max;
    }

    private static CharacterTechnique learned(CharacterTechnique t) {
        if (t.getState() != TechniqueState.ACTIVE && t.getState() != TechniqueState.STORED) {
            throw new InvalidCharacterSheetException("A técnica ainda não foi aprendida");
        }
        return t;
    }

    private CharacterArt art(Ctx c, UUID id) {
        CharacterArt ca = characterArtRepository.findById(id).orElseThrow(SheetEntryNotFoundException::new);
        if (!ca.getSheet().getId().equals(c.sheet().getId())) throw new SheetEntryNotFoundException();
        return ca;
    }

    private CharacterTechnique technique(Ctx c, UUID id) {
        CharacterTechnique t = techniqueRepository.findById(id).orElseThrow(SheetEntryNotFoundException::new);
        if (!t.getSheet().getId().equals(c.sheet().getId())) throw new SheetEntryNotFoundException();
        return t;
    }

    /** Dono e Mestre; ficha de NPC: só o dono do NPC (age como Mestre), outros 404. */
    private Ctx load(UUID sheetId, UUID requesterId) {
        CharacterSheet sheet = sheetRepository.findById(sheetId).orElseThrow(CharacterSheetNotFoundException::new);
        if (sheet.isNpcSheet()) {
            if (!requesterId.equals(sheet.getNpcOwnerId())) throw new CharacterSheetNotFoundException();
            return new Ctx(sheet, requesterId, null, true);
        }
        UUID campaignId = sheet.getCampaignMember().getCampaign().getId();
        CampaignMember m = memberRepository.findByCampaignIdAndUserId(campaignId, requesterId)
                .orElseThrow(() -> new AccessDeniedException("Você não pertence a esta campanha"));
        boolean master = m.getRole() == Role.MASTER;
        boolean owner = sheet.getCampaignMember().getUser().getId().equals(requesterId);
        if (!master && !owner) throw new AccessDeniedException("Apenas o dono da ficha e o Mestre acessam as artes");
        return new Ctx(sheet, requesterId, m.getUser().getName(), master);
    }

    private Ctx master(UUID sheetId, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        if (!c.master()) throw new AccessDeniedException("Apenas o Mestre pode realizar esta ação");
        return c;
    }

    private SheetMartialResponse finish(Ctx c, String action, String field, Object before, Object after) {
        activityLog.record(c.sheet(), c.actorId(), c.role(), ActivityCategory.PROGRESSION, action, field,
                before, after, null, null);
        CharacterSheet s = c.sheet();
        if (s.isNpcSheet()) {
            for (CampaignNpc cn : campaignNpcRepository.findByNpcId(s.getNpcId())) {
                events.publishEvent(new SheetUpdateMessage(SheetUpdateMessage.SheetEvent.SHEET_UPDATED, cn.getCampaign().getId(),
                        s.getId(), ActivityCategory.PROGRESSION, action, c.actorName()));
            }
        } else {
            events.publishEvent(new SheetUpdateMessage(SheetUpdateMessage.SheetEvent.SHEET_UPDATED,
                    s.getCampaignMember().getCampaign().getId(), s.getId(), ActivityCategory.PROGRESSION, action,
                    c.actorName()));
        }
        return response(s);
    }

    private SheetMartialResponse response(CharacterSheet sheet) {
        List<CharacterTechnique> all = techniqueRepository.findBySheetIdOrderByCreatedAt(sheet.getId());
        List<CharacterArtResponse> arts = characterArtRepository.findBySheetIdOrderByCreatedAt(sheet.getId()).stream()
                .map(a -> {
                    Graduation next = ProgressionRules.nextGraduation(a.getGraduation());
                    if (next == null || a.getStatus() != CharacterArtStatus.ACTIVE) {
                        return new CharacterArtResponse(a.getId(), a.getArtId(), a.getArtName(), a.getCategory(),
                                a.getGraduation(), a.getStatus(), a.getGraduationPoints(), null, null);
                    }
                    MartialArt art = martialArtRepository.findById(a.getArtId()).orElse(null);
                    return new CharacterArtResponse(a.getId(), a.getArtId(), a.getArtName(), a.getCategory(),
                            a.getGraduation(), a.getStatus(), a.getGraduationPoints(),
                            ProgressionRules.graduationCost(next, general(art)),
                            requirements(sheet, a, art, all, false));
                }).toList();
        List<CharacterTechniqueResponse> techniques = all.stream().map(t -> new CharacterTechniqueResponse(t.getId(), t.artIdOrNull(), t.getKind(),
                        t.getName(), t.getGraduation(), t.getComplexity(), t.getTrainingPoints(),
                        t.getTrainingProgress(), t.getState(), t.getMastery(), t.getMasteryPoints(),
                        MasteryRules.nextLevelCost(t.getTrainingPoints(), t.getMastery()), t.getBonuses(), t.getBorrowedFrom(),
                        t.getTechniqueAssembly() != null || t.getBaseAssembly() != null, t.getTaughtBy(),
                        t.getKind() == MoveKind.BASE ? t.getBaseAssembly() : t.getTechniqueAssembly())).toList();
        return new SheetMartialResponse(arts, techniques);
    }
}
