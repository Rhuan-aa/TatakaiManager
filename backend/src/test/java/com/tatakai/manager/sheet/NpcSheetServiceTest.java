package com.tatakai.manager.sheet;

import com.tatakai.manager.auth.entity.User;
import com.tatakai.manager.auth.repository.UserRepository;
import com.tatakai.manager.build.entity.BuildStatus;
import com.tatakai.manager.build.repository.CharacterBuildRepository;
import com.tatakai.manager.campaign.entity.Campaign;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.campaign.service.CampaignRuleService;
import com.tatakai.manager.catalog.entity.TraitCategory;
import com.tatakai.manager.catalog.entity.TraitDefinition;
import com.tatakai.manager.catalog.entity.TraitRarity;
import com.tatakai.manager.catalog.service.CatalogService;
import com.tatakai.manager.npc.entity.CampaignNpc;
import com.tatakai.manager.npc.entity.Npc;
import com.tatakai.manager.npc.exception.NpcNotFoundException;
import com.tatakai.manager.npc.repository.CampaignNpcRepository;
import com.tatakai.manager.npc.repository.NpcRepository;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import com.tatakai.manager.sheet.dto.request.ApproveCharacterSheetRequest;
import com.tatakai.manager.sheet.dto.request.AttributesPayload;
import com.tatakai.manager.sheet.dto.request.CreateCharacterSheetRequest;
import com.tatakai.manager.sheet.dto.request.CreateGmSheetRequest;
import com.tatakai.manager.sheet.dto.request.GmAdjustmentRequest;
import com.tatakai.manager.sheet.dto.request.SetNpcSectionVisibilityRequest;
import com.tatakai.manager.sheet.dto.request.UpdateCharacterSheetRequest;
import com.tatakai.manager.sheet.dto.response.CharacterSheetResponse;
import com.tatakai.manager.sheet.dto.response.NpcSectionVisibilityResponse;
import com.tatakai.manager.sheet.dto.response.SheetUpdateMessage;
import com.tatakai.manager.sheet.entity.ActivityCategory;
import com.tatakai.manager.sheet.entity.ActorRole;
import com.tatakai.manager.sheet.entity.BodyType;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.sheet.entity.Dominance;
import com.tatakai.manager.sheet.entity.GmAction;
import com.tatakai.manager.sheet.entity.NpcSheetVisibility;
import com.tatakai.manager.sheet.entity.SheetSection;
import com.tatakai.manager.sheet.exception.CharacterSheetNotFoundException;
import com.tatakai.manager.sheet.exception.InvalidCharacterSheetException;
import com.tatakai.manager.sheet.exception.NpcSheetAlreadyExistsException;
import com.tatakai.manager.sheet.exception.SheetEntryNotFoundException;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.sheet.repository.CharacterSheetVisibilityRepository;
import com.tatakai.manager.sheet.repository.NpcSheetVisibilityRepository;
import com.tatakai.manager.sheet.service.CharacterSheetService;
import com.tatakai.manager.sheet.service.SheetActivityLogService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("CharacterSheetService (NPC) — Sprint 9 — F1.1 Ficha de NPC")
class NpcSheetServiceTest {

    @Mock private CharacterSheetRepository sheetRepository;
    @Mock private com.tatakai.manager.roll.service.RollService rollService;
    @Mock private CampaignMemberRepository memberRepository;
    @Mock private CharacterSheetVisibilityRepository visibilityRepository;
    @Mock private SheetActivityLogService activityLog;
    @Mock private ApplicationEventPublisher events;
    @Mock private CampaignNpcRepository campaignNpcRepository;
    @Mock private NpcSheetVisibilityRepository npcVisibilityRepository;
    @Mock private NpcRepository npcRepository;
    @Mock private UserRepository userRepository;
    @Mock private com.tatakai.manager.campaign.service.CampaignRuleService ruleService;
    @Mock private com.tatakai.manager.catalog.service.CatalogService catalogService;
    @Mock private com.tatakai.manager.build.repository.CharacterBuildRepository buildRepository;
    @Mock private com.tatakai.manager.sheet.repository.SheetImageRepository imageRepository;

    private CharacterSheetService service;
    private User owner;
    private User stranger;
    private User playerUser;
    private Campaign campaign;
    private Npc npc;
    private CampaignNpc cn;
    private CharacterSheet sheet;

    @BeforeEach
    void setUp() {
        service = new CharacterSheetService(sheetRepository, memberRepository, visibilityRepository,
                activityLog, events, campaignNpcRepository, npcVisibilityRepository, npcRepository, userRepository,
                ruleService, catalogService, buildRepository, imageRepository, rollService,
                new com.tatakai.manager.sheet.service.BombService(rollService, activityLog, ruleService, com.tatakai.manager.trait.FakeTraits.registry()), new com.tatakai.manager.trait.service.TraitRegistry(java.util.List.of()));
        owner = User.builder().id(UUID.randomUUID()).name("Mestre").build();
        stranger = User.builder().id(UUID.randomUUID()).name("Intruso").build();
        playerUser = User.builder().id(UUID.randomUUID()).name("Ana").build();
        campaign = Campaign.builder().id(UUID.randomUUID()).name("Mesa").build();
        npc = Npc.builder().id(UUID.randomUUID()).name("Aldric").ownerId(owner.getId()).build();
        cn = CampaignNpc.builder().id(UUID.randomUUID()).campaign(campaign).npcId(npc.getId()).visible(true).build();
        sheet = CharacterSheet.builder().id(UUID.randomUUID()).npcId(npc.getId()).npcOwnerId(owner.getId())
                .name("Aldric").buildStatus(BuildStatus.COMPLETED).bodyType(BodyType.MESOMORPH)
                .dominance(Dominance.RIGHT).heightM(1.8).weightKg(75)
                .str(10).dex(10).con(12).intl(10).cha(10).men(10).tal(10)
                .hpMax(22).spMax(11).kpMax(4).currentHp(22).currentSp(11).currentKp(4)
                .injuries(new ArrayList<>()).inventory(new ArrayList<>()).build();
        lenient().when(sheetRepository.findById(sheet.getId())).thenReturn(Optional.of(sheet));
        lenient().when(sheetRepository.findByNpcId(npc.getId())).thenReturn(Optional.of(sheet));
        lenient().when(sheetRepository.save(any(CharacterSheet.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(userRepository.findById(owner.getId())).thenReturn(Optional.of(owner));
    }

    private CampaignMember member(User u, Role role) {
        CampaignMember m = CampaignMember.builder().id(UUID.randomUUID()).campaign(campaign).user(u).role(role).build();
        lenient().when(memberRepository.findByCampaignIdAndUserId(campaign.getId(), u.getId()))
                .thenReturn(Optional.of(m));
        return m;
    }

    private CreateCharacterSheetRequest createReq() {
        return new CreateCharacterSheetRequest("Aldric", BodyType.MESOMORPH, Dominance.RIGHT, 1.8, null,
                new AttributesPayload(10, 10, 12, 10, 10, 10, 10));
    }

    private UpdateCharacterSheetRequest updateReq() {
        return new UpdateCharacterSheetRequest("Aldric II", BodyType.MESOMORPH, Dominance.RIGHT, 1.8, null,
                new AttributesPayload(10, 10, 12, 10, 10, 10, 10));
    }

    private void linkCampaignNpc() {
        lenient().when(campaignNpcRepository.findByCampaignIdAndNpcId(campaign.getId(), npc.getId()))
                .thenReturn(Optional.of(cn));
    }

    // ------------------------------------------------------------------ createGmSheet (§26.11)

    @Test
    @DisplayName("§26.11: Mestre cria ficha instantânea visível -> NPC sem interações, fora da Agenda, seções liberadas")
    void createGmSheet_visible() {
        member(owner, Role.MASTER);
        when(npcRepository.save(any(Npc.class))).thenAnswer(i -> i.getArgument(0));
        when(campaignNpcRepository.save(any(CampaignNpc.class))).thenAnswer(i -> i.getArgument(0));
        when(npcRepository.findById(any())).thenAnswer(i -> Optional.of(Npc.builder().id(i.getArgument(0))
                .name("Capanga").ownerId(owner.getId()).build()));

        CharacterSheetResponse r = service.createGmSheet(campaign.getId(),
                new CreateGmSheetRequest(createReq(), true), owner.getId());

        assertThat(r.buildStatus()).isEqualTo(BuildStatus.COMPLETED);
        ArgumentCaptor<CampaignNpc> link = ArgumentCaptor.forClass(CampaignNpc.class);
        verify(campaignNpcRepository).save(link.capture());
        assertThat(link.getValue().isVisible()).isTrue();
        assertThat(link.getValue().isBookable()).isFalse();
        assertThat(link.getValue().getNpcId()).isEqualTo(r.npcId());
        verify(npcVisibilityRepository, times(SheetSection.NPC_SECTIONS.size())).save(any(NpcSheetVisibility.class));
    }

    @Test
    @DisplayName("§26.11: ficha instantânea oculta não libera seções; jogador não pode criar (403)")
    void createGmSheet_hiddenAndPlayer() {
        member(owner, Role.MASTER);
        member(playerUser, Role.PLAYER);
        when(npcRepository.save(any(Npc.class))).thenAnswer(i -> i.getArgument(0));
        when(campaignNpcRepository.save(any(CampaignNpc.class))).thenAnswer(i -> i.getArgument(0));
        when(npcRepository.findById(any())).thenAnswer(i -> Optional.of(Npc.builder().id(i.getArgument(0))
                .ownerId(owner.getId()).build()));

        service.createGmSheet(campaign.getId(), new CreateGmSheetRequest(createReq(), false), owner.getId());
        verify(npcVisibilityRepository, never()).save(any());

        assertThatThrownBy(() -> service.createGmSheet(campaign.getId(),
                new CreateGmSheetRequest(createReq(), true), playerUser.getId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    // ------------------------------------------------------------------ createForNpc

    @Test
    @DisplayName("createForNpc: dono cria ficha COMPLETED com npcId/npcOwnerId, log e SHEET_CREATED por campanha")
    void createForNpc_ok() {
        Campaign c2 = Campaign.builder().id(UUID.randomUUID()).build();
        CampaignNpc cn2 = CampaignNpc.builder().id(UUID.randomUUID()).campaign(c2).npcId(npc.getId()).build();
        when(npcRepository.findById(npc.getId())).thenReturn(Optional.of(npc));
        when(sheetRepository.findByNpcId(npc.getId())).thenReturn(Optional.empty());
        when(campaignNpcRepository.findByNpcId(npc.getId())).thenReturn(List.of(cn, cn2));

        CharacterSheetResponse r = service.createForNpc(npc.getId(), createReq(), owner.getId());

        assertThat(r.buildStatus()).isEqualTo(BuildStatus.COMPLETED);
        assertThat(r.npcId()).isEqualTo(npc.getId());
        assertThat(r.campaignId()).isNull();
        assertThat(r.ownerUserId()).isEqualTo(owner.getId());
        assertThat(r.resources().hpMax()).isEqualTo(22);
        assertThat(r.resources().spMax()).isEqualTo(11);
        assertThat(r.resources().kpMax()).isEqualTo(4);
        ArgumentCaptor<CharacterSheet> saved = ArgumentCaptor.forClass(CharacterSheet.class);
        verify(sheetRepository).save(saved.capture());
        assertThat(saved.getValue().getNpcId()).isEqualTo(npc.getId());
        assertThat(saved.getValue().getNpcOwnerId()).isEqualTo(owner.getId());
        verify(activityLog).record(any(CharacterSheet.class), eq(owner.getId()), eq(ActorRole.MASTER),
                eq(ActivityCategory.BUILD), eq("CREATE_SHEET"), any(), any(), any(), any(), any());
        ArgumentCaptor<SheetUpdateMessage> ev = ArgumentCaptor.forClass(SheetUpdateMessage.class);
        verify(events, times(2)).publishEvent(ev.capture());
        assertThat(ev.getAllValues()).extracting(SheetUpdateMessage::campaignId)
                .containsExactlyInAnyOrder(campaign.getId(), c2.getId());
        assertThat(ev.getAllValues()).allMatch(m -> m.event() == SheetUpdateMessage.SheetEvent.SHEET_CREATED);
    }

    @Test
    @DisplayName("createForNpc: NPC inexistente -> NpcNotFoundException")
    void createForNpc_npcMissing() {
        when(npcRepository.findById(npc.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.createForNpc(npc.getId(), createReq(), owner.getId()))
                .isInstanceOf(NpcNotFoundException.class);
    }

    @Test
    @DisplayName("createForNpc: quem não é dono -> AccessDeniedException")
    void createForNpc_nonOwner() {
        when(npcRepository.findById(npc.getId())).thenReturn(Optional.of(npc));
        assertThatThrownBy(() -> service.createForNpc(npc.getId(), createReq(), stranger.getId()))
                .isInstanceOf(AccessDeniedException.class);
        verify(sheetRepository, never()).save(any());
    }

    @Test
    @DisplayName("createForNpc: NPC que já tem ficha -> NpcSheetAlreadyExistsException")
    void createForNpc_existing() {
        when(npcRepository.findById(npc.getId())).thenReturn(Optional.of(npc));
        when(sheetRepository.findByNpcId(npc.getId())).thenReturn(Optional.of(sheet));
        assertThatThrownBy(() -> service.createForNpc(npc.getId(), createReq(), owner.getId()))
                .isInstanceOf(NpcSheetAlreadyExistsException.class);
    }

    // ------------------------------------------------------------------ acesso via /character-sheets

    @Test
    @DisplayName("§51.8: createForNpc completa a ficha leve existente (upsert) e a deixa pronta para combate")
    void createForNpc_completesLightSheet() {
        CharacterSheet light = CharacterSheet.builder().id(UUID.randomUUID()).npcId(npc.getId())
                .npcOwnerId(owner.getId()).combatReady(false).build();
        when(npcRepository.findById(npc.getId())).thenReturn(Optional.of(npc));
        when(sheetRepository.findByNpcId(npc.getId())).thenReturn(Optional.of(light));
        when(campaignNpcRepository.findByNpcId(npc.getId())).thenReturn(List.of(cn));

        CharacterSheetResponse r = service.createForNpc(npc.getId(), createReq(), owner.getId());

        assertThat(r.id()).isEqualTo(light.getId());
        assertThat(r.combatReady()).isTrue();
        assertThat(r.resources().hpMax()).isEqualTo(22);
    }

    @Test
    @DisplayName("ficha de NPC: não-dono recebe CharacterSheetNotFoundException em get/update/gm-adjustment")
    void npcSheet_nonOwner_notFound() {
        GmAdjustmentRequest gm = new GmAdjustmentRequest(GmAction.ADJUST_MONEY, null, 5, "x", null, null, null);
        assertThatThrownBy(() -> service.get(sheet.getId(), stranger.getId()))
                .isInstanceOf(CharacterSheetNotFoundException.class);
        assertThatThrownBy(() -> service.update(sheet.getId(), updateReq(), stranger.getId()))
                .isInstanceOf(CharacterSheetNotFoundException.class);
        assertThatThrownBy(() -> service.applyGmAdjustment(sheet.getId(), gm, stranger.getId()))
                .isInstanceOf(CharacterSheetNotFoundException.class);
    }

    @Test
    @DisplayName("ficha de NPC: dono edita mesmo com status COMPLETED")
    void npcSheet_ownerUpdate_ignoresStatus() {
        CharacterSheetResponse r = service.update(sheet.getId(), updateReq(), owner.getId());
        assertThat(r.name()).isEqualTo("Aldric II");
        verify(sheetRepository).save(sheet);
    }

    @Test
    @DisplayName("ficha de NPC: ADD_TRAIT aceita traço de campanha à qual o NPC está associado; outra campanha -> 404")
    void npcSheet_addCampaignTrait() {
        TraitDefinition own = TraitDefinition.builder().id(UUID.randomUUID()).campaignId(campaign.getId())
                .name("Olho de Águia").rarity(TraitRarity.COMMON).category(TraitCategory.values()[0]).version(1).build();
        TraitDefinition foreign = TraitDefinition.builder().id(UUID.randomUUID()).campaignId(UUID.randomUUID())
                .name("Estranho").rarity(TraitRarity.COMMON).category(TraitCategory.values()[0]).version(1).build();
        when(catalogService.findTrait(own.getId())).thenReturn(Optional.of(own));
        when(catalogService.findTrait(foreign.getId())).thenReturn(Optional.of(foreign));
        when(campaignNpcRepository.existsByCampaignIdAndNpcId(campaign.getId(), npc.getId())).thenReturn(true);

        service.applyGmAdjustment(sheet.getId(), new GmAdjustmentRequest(GmAction.ADD_TRAIT, null, null,
                "criação", null, null, own.getId()), owner.getId());
        assertThat(sheet.getTraits()).extracting(CharacterTrait::getTraitId).containsExactly(own.getId());

        assertThatThrownBy(() -> service.applyGmAdjustment(sheet.getId(), new GmAdjustmentRequest(
                GmAction.ADD_TRAIT, null, null, "criação", null, null, foreign.getId()), owner.getId()))
                .isInstanceOf(com.tatakai.manager.sheet.exception.SheetEntryNotFoundException.class);
    }

    @Test
    @DisplayName("ficha de NPC: submit e approve -> InvalidCharacterSheetException")
    void npcSheet_submitApprove_invalid() {
        assertThatThrownBy(() -> service.submit(sheet.getId(), owner.getId()))
                .isInstanceOf(InvalidCharacterSheetException.class);
        assertThatThrownBy(() -> service.approve(sheet.getId(),
                new com.tatakai.manager.sheet.dto.request.ApproveCharacterSheetRequest(true, null), owner.getId()))
                .isInstanceOf(InvalidCharacterSheetException.class);
    }

    // ------------------------------------------------------------------ getNpcSheetInCampaign

    @Test
    @DisplayName("getNpcSheetInCampaign: Mestre da campanha vê todas as seções")
    void inCampaign_master_seesAll() {
        linkCampaignNpc();
        member(owner, Role.MASTER);
        CharacterSheetResponse r = service.getNpcSheetInCampaign(campaign.getId(), npc.getId(), owner.getId());
        assertThat(r.attributes()).isNotNull();
        assertThat(r.resources()).isNotNull();
        assertThat(r.injuries()).isNotNull();
        assertThat(r.inventory()).isNotNull();
    }

    @Test
    @DisplayName("getNpcSheetInCampaign: jogador com NPC oculto -> NpcNotFoundException")
    void inCampaign_player_hiddenNpc() {
        cn.setVisible(false);
        linkCampaignNpc();
        member(playerUser, Role.PLAYER);
        assertThatThrownBy(() -> service.getNpcSheetInCampaign(campaign.getId(), npc.getId(), playerUser.getId()))
                .isInstanceOf(NpcNotFoundException.class);
    }

    @Test
    @DisplayName("getNpcSheetInCampaign: jogador, NPC visível e sem linhas de visibilidade -> 4 seções nulas")
    void inCampaign_player_defaultAllHidden() {
        linkCampaignNpc();
        member(playerUser, Role.PLAYER);
        when(npcVisibilityRepository.findByCampaignNpcId(cn.getId())).thenReturn(List.of());

        CharacterSheetResponse r = service.getNpcSheetInCampaign(campaign.getId(), npc.getId(), playerUser.getId());

        assertThat(r.attributes()).isNull();
        assertThat(r.resources()).isNull();
        assertThat(r.injuries()).isNull();
        assertThat(r.inventory()).isNull();
    }

    @Test
    @DisplayName("getNpcSheetInCampaign: ATTRIBUTES liberado -> só atributos aparecem")
    void inCampaign_player_attributesVisible() {
        linkCampaignNpc();
        member(playerUser, Role.PLAYER);
        when(npcVisibilityRepository.findByCampaignNpcId(cn.getId())).thenReturn(List.of(
                NpcSheetVisibility.builder().campaignNpc(cn).section(SheetSection.ATTRIBUTES).visible(true).build()));

        CharacterSheetResponse r = service.getNpcSheetInCampaign(campaign.getId(), npc.getId(), playerUser.getId());

        assertThat(r.attributes()).isNotNull();
        assertThat(r.resources()).isNull();
        assertThat(r.injuries()).isNull();
        assertThat(r.inventory()).isNull();
    }

    @Test
    @DisplayName("getNpcSheetInCampaign: NPC sem ficha -> CharacterSheetNotFoundException")
    void inCampaign_noSheet() {
        linkCampaignNpc();
        member(owner, Role.MASTER);
        when(sheetRepository.findByNpcId(npc.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getNpcSheetInCampaign(campaign.getId(), npc.getId(), owner.getId()))
                .isInstanceOf(CharacterSheetNotFoundException.class);
    }

    @Test
    @DisplayName("getNpcSheetInCampaign: não-membro -> AccessDeniedException")
    void inCampaign_nonMember() {
        linkCampaignNpc();
        assertThatThrownBy(() -> service.getNpcSheetInCampaign(campaign.getId(), npc.getId(), stranger.getId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    // ------------------------------------------------------------------ visibilidade

    @Test
    @DisplayName("listNpcSheetVisibility: só o Mestre; retorna as 4 seções, padrão false")
    void listVisibility() {
        linkCampaignNpc();
        member(owner, Role.MASTER);
        member(playerUser, Role.PLAYER);
        when(npcVisibilityRepository.findByCampaignNpcId(cn.getId())).thenReturn(List.of());

        assertThatThrownBy(() -> service.listNpcSheetVisibility(campaign.getId(), npc.getId(), playerUser.getId()))
                .isInstanceOf(AccessDeniedException.class);
        List<NpcSectionVisibilityResponse> r = service.listNpcSheetVisibility(campaign.getId(), npc.getId(), owner.getId());

        assertThat(r).extracting(NpcSectionVisibilityResponse::section).containsExactlyInAnyOrder(
                SheetSection.NPC_SECTIONS.toArray(new SheetSection[0]));
        assertThat(r).noneMatch(NpcSectionVisibilityResponse::visible);
    }

    @Test
    @DisplayName("setNpcSheetVisibility: Mestre grava (upsert) e publica SHEET_UPDATED")
    void setVisibility_upsertsAndPublishes() {
        linkCampaignNpc();
        member(owner, Role.MASTER);
        when(npcVisibilityRepository.findByCampaignNpcIdAndSection(cn.getId(), SheetSection.HP))
                .thenReturn(Optional.empty());

        NpcSectionVisibilityResponse r = service.setNpcSheetVisibility(campaign.getId(), npc.getId(),
                new SetNpcSectionVisibilityRequest(SheetSection.HP, true), owner.getId());

        assertThat(r.section()).isEqualTo(SheetSection.HP);
        assertThat(r.visible()).isTrue();
        ArgumentCaptor<NpcSheetVisibility> row = ArgumentCaptor.forClass(NpcSheetVisibility.class);
        verify(npcVisibilityRepository).save(row.capture());
        assertThat(row.getValue().isVisible()).isTrue();
        assertThat(row.getValue().getSection()).isEqualTo(SheetSection.HP);
        ArgumentCaptor<SheetUpdateMessage> ev = ArgumentCaptor.forClass(SheetUpdateMessage.class);
        verify(events).publishEvent(ev.capture());
        assertThat(ev.getValue().event()).isEqualTo(SheetUpdateMessage.SheetEvent.SHEET_UPDATED);
        assertThat(ev.getValue().campaignId()).isEqualTo(campaign.getId());
    }

    @Test
    @DisplayName("setNpcSheetVisibility: jogador -> 403; seção inválida (LOGS) -> InvalidCharacterSheetException")
    void setVisibility_guards() {
        linkCampaignNpc();
        member(owner, Role.MASTER);
        member(playerUser, Role.PLAYER);

        assertThatThrownBy(() -> service.setNpcSheetVisibility(campaign.getId(), npc.getId(),
                new SetNpcSectionVisibilityRequest(SheetSection.HP, true), playerUser.getId()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.setNpcSheetVisibility(campaign.getId(), npc.getId(),
                new SetNpcSectionVisibilityRequest(SheetSection.LOGS, true), owner.getId()))
                .isInstanceOf(InvalidCharacterSheetException.class);
        verify(npcVisibilityRepository, never()).save(any());
    }

    // ---------------------------------------------------------------- §53.2-6 Cansaço e PS

    @Test
    @DisplayName("§53.2-6: ficha de NPC nasce sem Cansaço/PS (desgaste e progresso nulos)")
    void trackingOffByDefault() {
        CharacterSheetResponse r = service.getForNpc(npc.getId(), owner.getId());
        assertThat(r.npcTracking()).isFalse();
        assertThat(r.fatigue()).isNull();
        assertThat(r.progress()).isNull();
    }

    @Test
    @DisplayName("§53.2-6: dono liga Cansaço/PS e a ficha passa a mostrar desgaste e progresso")
    void ownerEnablesTracking() {
        CharacterSheetResponse r = service.setNpcTracking(npc.getId(), true, owner.getId());
        assertThat(sheet.isNpcTracking()).isTrue();
        assertThat(r.npcTracking()).isTrue();
        assertThat(r.fatigue()).isNotNull();
        assertThat(r.progress()).isNotNull();
        verify(sheetRepository).save(sheet);
    }

    @Test
    @DisplayName("§53.2-6: quem não é dono do NPC não alterna Cansaço/PS (404)")
    void strangerCannotToggleTracking() {
        assertThatThrownBy(() -> service.setNpcTracking(npc.getId(), true, stranger.getId()))
                .isInstanceOf(CharacterSheetNotFoundException.class);
        verify(sheetRepository, never()).save(any());
    }
}
