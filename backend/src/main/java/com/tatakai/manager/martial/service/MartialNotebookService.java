package com.tatakai.manager.martial.service;

import com.tatakai.manager.trait.plugin.TraitEvent;
import java.util.List;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.trait.service.TraitRegistry;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.catalog.dto.request.ReviewArtRequest;
import com.tatakai.manager.catalog.dto.response.AssemblyCheck;
import com.tatakai.manager.catalog.entity.ArtCategory;
import com.tatakai.manager.catalog.entity.Graduation;
import com.tatakai.manager.catalog.entity.MoveKind;
import com.tatakai.manager.catalog.service.rules.AssemblyRules;
import com.tatakai.manager.martial.dto.request.ForgeStartRequest;
import com.tatakai.manager.martial.dto.request.NotebookDraftRequest;
import com.tatakai.manager.martial.dto.response.NotebookResponse;
import com.tatakai.manager.martial.entity.CharacterArt;
import com.tatakai.manager.martial.entity.CharacterArtStatus;
import com.tatakai.manager.martial.entity.CharacterTechnique;
import com.tatakai.manager.martial.entity.Forge;
import com.tatakai.manager.martial.entity.Mastery;
import com.tatakai.manager.martial.entity.NotebookDraft;
import com.tatakai.manager.martial.entity.NotebookStatus;
import com.tatakai.manager.martial.entity.TechniqueState;
import com.tatakai.manager.martial.repository.CharacterArtRepository;
import com.tatakai.manager.martial.repository.CharacterTechniqueRepository;
import com.tatakai.manager.martial.repository.ForgeRepository;
import com.tatakai.manager.martial.repository.NotebookDraftRepository;
import com.tatakai.manager.martial.service.rules.MasteryRules;
import com.tatakai.manager.progression.entity.KeikenRank;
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

import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;

/** Caderno Marcial e Forja (F4c, PLANO §19): rascunho aprovado pelo Mestre vira técnica/base avulsa em Esboço. */
@Service
public class MartialNotebookService {

    public static final int MAX_DRAFTS = 3;
    /** Rascunhos do Caderno usam os tetos de Arte Criada. */
    private static final ArtCategory DRAFT_CATEGORY = ArtCategory.CREATED;

    private final TraitRegistry traits;
    private final CharacterSheetRepository sheetRepository;
    private final CampaignMemberRepository memberRepository;
    private final CharacterArtRepository characterArtRepository;
    private final CharacterTechniqueRepository techniqueRepository;
    private final NotebookDraftRepository draftRepository;
    private final ForgeRepository forgeRepository;
    private final SheetActivityLogService activityLog;
    private final ApplicationEventPublisher events;

    private record Ctx(CharacterSheet sheet, UUID actorId, String actorName, boolean master, boolean owner) {
        ActorRole role() {
            return master ? ActorRole.MASTER : ActorRole.PLAYER;
        }
    }

    public MartialNotebookService(CharacterSheetRepository sheetRepository, CampaignMemberRepository memberRepository,
                                  CharacterArtRepository characterArtRepository,
                                  CharacterTechniqueRepository techniqueRepository,
                                  NotebookDraftRepository draftRepository, ForgeRepository forgeRepository,
                                  SheetActivityLogService activityLog, ApplicationEventPublisher events, TraitRegistry traits) {
        this.traits = traits;
        this.sheetRepository = sheetRepository;
        this.memberRepository = memberRepository;
        this.characterArtRepository = characterArtRepository;
        this.techniqueRepository = techniqueRepository;
        this.draftRepository = draftRepository;
        this.forgeRepository = forgeRepository;
        this.activityLog = activityLog;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public NotebookResponse get(UUID sheetId, UUID requesterId) {
        return response(load(sheetId, requesterId).sheet());
    }

    // ---------------------------------------------------------------- Caderno

    @Transactional
    public NotebookResponse create(UUID sheetId, NotebookDraftRequest req, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        int maxDrafts = MAX_DRAFTS + traits.mods(c.sheet()).notebookSlotsBonus();
        if (draftRepository.findBySheetIdOrderByCreatedAt(sheetId).size() >= maxDrafts) {
            throw new InvalidCharacterSheetException("O Caderno comporta no máximo " + maxDrafts + " rascunhos");
        }
        NotebookDraft d = NotebookDraft.builder().sheet(c.sheet()).status(NotebookStatus.DRAFT).build();
        fill(d, req);
        draftRepository.save(d);
        return finish(c, "NOTEBOOK_CREATE", null, d.getName());
    }

    @Transactional
    public NotebookResponse update(UUID sheetId, UUID draftId, NotebookDraftRequest req, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        NotebookDraft d = draft(c, draftId);
        if (d.getStatus() != NotebookStatus.DRAFT) throw new InvalidCharacterSheetException("Só rascunhos em edição mudam");
        fill(d, req);
        return finish(c, "NOTEBOOK_UPDATE", null, d.getName());
    }

    @Transactional
    public NotebookResponse delete(UUID sheetId, UUID draftId, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        NotebookDraft d = draft(c, draftId);
        if (openForges(sheetId).stream().anyMatch(f -> f.getDraftId().equals(d.getId()))) {
            throw new InvalidCharacterSheetException("O rascunho está na Forja; abandone a Forja antes");
        }
        draftRepository.delete(d);
        return finish(c, "NOTEBOOK_DELETE", d.getName(), null);
    }

    @Transactional
    public NotebookResponse submit(UUID sheetId, UUID draftId, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        NotebookDraft d = draft(c, draftId);
        if (d.getStatus() != NotebookStatus.DRAFT) throw new InvalidCharacterSheetException("O rascunho já foi enviado");
        AssemblyCheck check = check(d);
        if (!check.blockingIssues().isEmpty()) {
            throw new InvalidCharacterSheetException("Corrija a montagem: " + String.join("; ", check.blockingIssues()));
        }
        d.setStatus(NotebookStatus.PENDING_APPROVAL);
        return finish(c, "NOTEBOOK_SUBMIT", NotebookStatus.DRAFT, NotebookStatus.PENDING_APPROVAL);
    }

    @Transactional
    public NotebookResponse review(UUID sheetId, UUID draftId, ReviewArtRequest req, UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        NotebookDraft d = draft(c, draftId);
        if (d.getStatus() != NotebookStatus.PENDING_APPROVAL) {
            throw new InvalidCharacterSheetException("O rascunho não está aguardando aprovação");
        }
        d.setStatus(Boolean.TRUE.equals(req.approved()) ? NotebookStatus.APPROVED : NotebookStatus.DRAFT);
        d.setReviewNote(req.reason());
        return finish(c, Boolean.TRUE.equals(req.approved()) ? "NOTEBOOK_APPROVE" : "NOTEBOOK_REJECT",
                NotebookStatus.PENDING_APPROVAL, d.getStatus());
    }

    // ---------------------------------------------------------------- Forja

    @Transactional
    public NotebookResponse startForge(UUID sheetId, ForgeStartRequest req, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        CharacterSheet s = c.sheet();
                NotebookDraft d = draft(c, req.draftId());
        TraitMods mods = traits.mods(c.sheet());
        List<Forge> open = openForges(sheetId);
        if (open.size() >= mods.forgeSlots() || open.stream().anyMatch(f -> f.getDraftId().equals(d.getId()))) {
            throw new InvalidCharacterSheetException("Já há uma Forja em andamento");
        }
        if (d.getStatus() != NotebookStatus.APPROVED) {
            throw new InvalidCharacterSheetException("Só rascunho aprovado pelo Mestre vai à Forja");
        }
        Graduation g = d.getGraduation();
        Graduation highest = characterArtRepository.findBySheetIdOrderByCreatedAt(sheetId).stream()
                .filter(a -> a.getStatus() == CharacterArtStatus.ACTIVE).map(CharacterArt::getGraduation)
                .max(Enum::compareTo).orElse(Graduation.GENERIC);
        if (g.compareTo(highest) > 0) {
            throw new InvalidCharacterSheetException("Graduação do rascunho acima da maior graduação do lutador");
        }
        KeikenRank need = ProgressionRules.forgeKeiken(g);
        if (ProgressionRules.keiken(s.getFightExperience()).compareTo(need) < 0) {
            throw new InvalidCharacterSheetException("Keiken insuficiente para forjar nesta graduação (" + need + ")");
        }
        int required = (int) Math.ceil(mods.forgeCostFactor() * check(d).finalComplexity());
        forgeRepository.save(Forge.builder().sheet(s).draftId(d.getId()).name(d.getName())
                .requiredPoints(required).accumulatedPoints(0).build());
        return finish(c, "FORGE_START", null, d.getName() + " (0/" + required + ")");
    }

    @Transactional
    public NotebookResponse abandonForge(UUID sheetId, UUID requesterId) {
        Ctx c = master(sheetId, requesterId);
        // ponytail: com duas Forjas, abandona a mais antiga (a que recebe as sessões); escolher exigiria id na rota
        Forge f = openForges(sheetId).stream().findFirst().orElseThrow(SheetEntryNotFoundException::new);
        forgeRepository.delete(f);
        return finish(c, "FORGE_ABANDON", f.getName(), null);
    }

    /**
     * Sessão de Forja vinda do TimeSkip, sem checagem de acesso: soma 1 + floor(modQ(TAL)/2); ao completar cria a
     * técnica/base avulsa em Esboço e consome o rascunho. Devolve o texto do resultado, ou null sem Forja em andamento.
     */
    public String applySession(CharacterSheet s) {
        // sessões vão para a Forja mais antiga
        Forge f = openForges(s.getId()).stream().findFirst().orElse(null);
        if (f == null) return null;
        f.setAccumulatedPoints(Math.min(f.getRequiredPoints(),
                f.getAccumulatedPoints() + MasteryRules.trainingGain(s.getTal())));
        if (f.getAccumulatedPoints() < f.getRequiredPoints()) {
            return "Forja " + f.getName() + " " + f.getAccumulatedPoints() + "/" + f.getRequiredPoints();
        }
        f.setCompletedAt(Instant.now());
        NotebookDraft d = draftRepository.findById(f.getDraftId()).orElse(null);
        if (d != null) {
            AssemblyCheck check = check(d);
            techniqueRepository.save(CharacterTechnique.builder().sheet(s).kind(d.getKind()).name(d.getName())
                    .graduation(d.getGraduation()).complexity(check.finalComplexity())
                    .trainingPoints(check.trainingPoints()).trainingProgress(check.trainingPoints())
                    .state(TechniqueState.ACTIVE)
                    .mastery(traits.sheetEvent(TraitEvent.TRAINING_GAIN, s, 0, "FORGE_DONE", 0) > 0
                            ? Mastery.STANDARD : Mastery.SKETCH)
                    .masteryPoints(0)
                    .techniqueAssembly(d.getTechnique()).baseAssembly(d.getBase()) // a forjada guarda a montagem
                    .bonuses(new ArrayList<>()).build());
            draftRepository.delete(d);
        }
        return "Forja concluída: " + f.getName();
    }

    // ---------------------------------------------------------------- apoio

    private static void fill(NotebookDraft d, NotebookDraftRequest req) {
        String name = req.kind() == MoveKind.BASE ? (req.base() == null ? null : req.base().getName())
                : (req.technique() == null ? null : req.technique().getName());
        if (name == null || name.isBlank() || name.length() > 100 || name.matches(".*[<>].*")) {
            throw new InvalidCharacterSheetException("Informe um nome válido (até 100 caracteres, sem < e >)");
        }
        d.setKind(req.kind());
        d.setTechnique(req.kind() == MoveKind.TECHNIQUE ? req.technique() : null);
        d.setBase(req.kind() == MoveKind.BASE ? req.base() : null);
    }

    private static AssemblyCheck check(NotebookDraft d) {
        return d.getKind() == MoveKind.BASE ? AssemblyRules.checkBase(DRAFT_CATEGORY, d.getBase())
                : AssemblyRules.checkTechnique(DRAFT_CATEGORY, d.getTechnique());
    }

    private NotebookDraft draft(Ctx c, UUID id) {
        return draftRepository.findById(id).filter(d -> d.getSheet().getId().equals(c.sheet().getId()))
                .orElseThrow(SheetEntryNotFoundException::new);
    }

    /** Dono e Mestre; ficha de NPC: só o dono do NPC (age como Mestre), outros 404. */
    private Ctx load(UUID sheetId, UUID requesterId) {
        CharacterSheet sheet = sheetRepository.findById(sheetId).orElseThrow(CharacterSheetNotFoundException::new);
        if (sheet.isNpcSheet()) {
            if (!requesterId.equals(sheet.getNpcOwnerId())) throw new CharacterSheetNotFoundException();
            return new Ctx(sheet, requesterId, null, true, true);
        }
        CampaignMember m = memberRepository.findByCampaignIdAndUserId(
                        sheet.getCampaignMember().getCampaign().getId(), requesterId)
                .orElseThrow(() -> new AccessDeniedException("Você não pertence a esta campanha"));
        boolean master = m.getRole() == Role.MASTER;
        boolean owner = sheet.getCampaignMember().getUser().getId().equals(requesterId);
        if (!master && !owner) throw new AccessDeniedException("Apenas o dono da ficha e o Mestre acessam o Caderno");
        return new Ctx(sheet, requesterId, m.getUser().getName(), master, owner);
    }

    private Ctx master(UUID sheetId, UUID requesterId) {
        Ctx c = load(sheetId, requesterId);
        if (!c.master()) throw new AccessDeniedException("Apenas o Mestre pode realizar esta ação");
        return c;
    }

    private NotebookResponse finish(Ctx c, String action, Object before, Object after) {
        CharacterSheet s = c.sheet();
        activityLog.record(s, c.actorId(), c.role(), ActivityCategory.PROGRESSION, action, "notebook", before, after,
                null, null);
        if (!s.isNpcSheet()) {
            events.publishEvent(new SheetUpdateMessage(SheetUpdateMessage.SheetEvent.SHEET_UPDATED,
                    s.getCampaignMember().getCampaign().getId(), s.getId(), ActivityCategory.PROGRESSION, action,
                    c.actorName()));
        }
        return response(s);
    }

    private List<Forge> openForges(UUID sheetId) {
        return forgeRepository.findBySheetIdAndCompletedAtIsNullOrderByStartedAt(sheetId);
    }

    private NotebookResponse response(CharacterSheet s) {
        var drafts = draftRepository.findBySheetIdOrderByCreatedAt(s.getId()).stream()
                .map(d -> new NotebookResponse.Draft(d.getId(), d.getKind(), d.getName(), d.getGraduation(),
                        d.getTechnique(), d.getBase(), d.getStatus(), d.getReviewNote(), check(d), d.getCreatedAt()))
                .toList();
        var forges = openForges(s.getId()).stream()
                .map(f -> new NotebookResponse.ForgeView(f.getId(), f.getDraftId(), f.getName(), f.getRequiredPoints(),
                        f.getAccumulatedPoints(), f.getStartedAt())).toList();
        return new NotebookResponse(drafts, forges.isEmpty() ? null : forges.get(0), forges);
    }
}
