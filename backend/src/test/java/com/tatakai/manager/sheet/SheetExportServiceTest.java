package com.tatakai.manager.sheet;

import com.tatakai.manager.auth.entity.User;
import com.tatakai.manager.auth.repository.UserRepository;
import com.tatakai.manager.build.entity.BuildStatus;
import com.tatakai.manager.campaign.entity.Campaign;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.catalog.entity.Clan;
import com.tatakai.manager.catalog.repository.ClanRepository;
import com.tatakai.manager.catalog.repository.InstinctRepository;
import com.tatakai.manager.catalog.repository.MartialArtRepository;
import com.tatakai.manager.catalog.repository.TraitDefinitionRepository;
import com.tatakai.manager.martial.entity.CharacterArt;
import com.tatakai.manager.martial.entity.CharacterTechnique;
import com.tatakai.manager.martial.repository.CharacterArtRepository;
import com.tatakai.manager.martial.repository.CharacterTechniqueRepository;
import com.tatakai.manager.npc.dto.request.CreateNpcRequest;
import com.tatakai.manager.npc.dto.response.NpcResponse;
import com.tatakai.manager.npc.entity.Didactics;
import com.tatakai.manager.npc.entity.Npc;
import com.tatakai.manager.npc.entity.NpcInteraction;
import com.tatakai.manager.npc.repository.NpcRepository;
import com.tatakai.manager.npc.service.NpcService;
import com.tatakai.manager.sheet.dto.response.NpcImportResponse;
import com.tatakai.manager.sheet.entity.CharacterKnowledge;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.progression.entity.Rival;
import com.tatakai.manager.progression.repository.CharacterInstinctRepository;
import com.tatakai.manager.progression.repository.RivalRepository;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import com.tatakai.manager.sheet.dto.response.SheetExportFile;
import com.tatakai.manager.sheet.dto.response.SheetImportResponse;
import com.tatakai.manager.sheet.entity.ActivityCategory;
import com.tatakai.manager.sheet.entity.ActorRole;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.BodyType;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.CharacterSheetVisibility;
import com.tatakai.manager.sheet.entity.Dominance;
import com.tatakai.manager.sheet.entity.InventoryItem;
import com.tatakai.manager.sheet.entity.SheetSection;
import com.tatakai.manager.sheet.exception.CharacterSheetNotFoundException;
import com.tatakai.manager.sheet.exception.InvalidCharacterSheetException;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.sheet.repository.CharacterSheetVisibilityRepository;
import com.tatakai.manager.sheet.service.CharacterSheetService;
import com.tatakai.manager.sheet.service.SheetActivityLogService;
import com.tatakai.manager.sheet.service.SheetExportService;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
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
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("SheetExportService — F7 exportar/importar ficha")
class SheetExportServiceTest {

    @Mock private CharacterSheetRepository sheetRepository;
    @Mock private CampaignMemberRepository memberRepository;
    @Mock private CharacterSheetVisibilityRepository visibilityRepository;
    @Mock private CharacterArtRepository artRepository;
    @Mock private CharacterTechniqueRepository techniqueRepository;
    @Mock private CharacterInstinctRepository instinctRepository;
    @Mock private RivalRepository rivalRepository;
    @Mock private UserRepository userRepository;
    @Mock private TraitDefinitionRepository traitCatalog;
    @Mock private ClanRepository clanCatalog;
    @Mock private MartialArtRepository artCatalog;
    @Mock private InstinctRepository instinctCatalog;
    @Mock private SheetActivityLogService activityLog;
    @Mock private CharacterSheetService sheetService;
    @Mock private NpcRepository npcRepository;
    @Mock private NpcService npcService;

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private SheetExportService service;

    private Campaign campaign;
    private User masterUser, playerUser, otherUser;
    private CampaignMember masterMember, playerMember, otherMember;
    private CharacterSheet sheet;

    @BeforeEach
    void setUp() {
        service = new SheetExportService(sheetRepository, memberRepository, visibilityRepository, artRepository,
                techniqueRepository, instinctRepository, rivalRepository, userRepository, traitCatalog, clanCatalog,
                artCatalog, instinctCatalog, activityLog, sheetService, mapper,
                npcRepository, npcService, jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator());
        campaign = Campaign.builder().id(UUID.randomUUID()).name("Mesa").build();
        masterUser = user("Mestre");
        playerUser = user("Ana");
        otherUser = user("Bia");
        masterMember = member(masterUser, Role.MASTER);
        playerMember = member(playerUser, Role.PLAYER);
        otherMember = member(otherUser, Role.PLAYER);
        sheet = CharacterSheet.builder().id(UUID.randomUUID()).campaignMember(playerMember).name("Kaito")
                .buildStatus(BuildStatus.COMPLETED).bodyType(BodyType.MESOMORPH).dominance(Dominance.RIGHT)
                .heightM(1.8).weightKg(75).str(10).dex(11).con(12).intl(13).cha(14).men(15).tal(16)
                .hpMax(22).spMax(11).kpMax(4).currentHp(20).currentSp(11).currentKp(4).money(50)
                .injuries(new ArrayList<>()).inventory(new ArrayList<>())
                .build();
        sheet.getInventory().add(InventoryItem.builder().sheet(sheet).name("Faca").quantity(1).build());
        lenient().when(sheetRepository.findById(sheet.getId())).thenReturn(Optional.of(sheet));
        lenient().when(sheetRepository.save(any(CharacterSheet.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(artRepository.save(any(CharacterArt.class))).thenAnswer(i -> i.getArgument(0));
    }

    private User user(String name) {
        return User.builder().id(UUID.randomUUID()).name(name).email(name + "@rpg.com").build();
    }

    private CampaignMember member(User u, Role role) {
        CampaignMember m = CampaignMember.builder().id(UUID.randomUUID()).campaign(campaign).user(u).role(role).build();
        lenient().when(memberRepository.findByCampaignIdAndUserId(campaign.getId(), u.getId())).thenReturn(Optional.of(m));
        return m;
    }

    private byte[] json(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ exportar

    @Test
    @DisplayName("dono e Mestre exportam; grava log BUILD/EXPORT")
    void exportOwnerAndMaster() {
        SheetExportFile f = service.export(sheet.getId(), playerUser.getId());
        assertThat(f.schemaVersion()).isEqualTo(1);
        assertThat(f.sheet().name()).isEqualTo("Kaito");
        assertThat(f.sheet().attributes()).containsEntry(Attribute.CON, 12);
        assertThat(f.sheet().inventory()).hasSize(1);
        assertThat(f.source().campaignId()).isEqualTo(campaign.getId());
        verify(activityLog).record(any(CharacterSheet.class), eq(playerUser.getId()), eq(ActorRole.PLAYER),
                eq(ActivityCategory.BUILD), eq("EXPORT"), any(), any(), any(), any(), any());

        assertThat(service.export(sheet.getId(), masterUser.getId()).sheet().name()).isEqualTo("Kaito");
    }

    @Test
    @DisplayName("outro jogador e não-membro recebem 404")
    void exportOthersNotFound() {
        assertThatThrownBy(() -> service.export(sheet.getId(), otherUser.getId()))
                .isInstanceOf(CharacterSheetNotFoundException.class);
        assertThatThrownBy(() -> service.export(sheet.getId(), UUID.randomUUID()))
                .isInstanceOf(CharacterSheetNotFoundException.class);
        verify(activityLog, never()).record(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("seções ocultas pelo Mestre ficam de fora para o jogador, mas não para o Mestre")
    void exportOmitsHiddenByMaster() {
        lenient().when(visibilityRepository.findByCampaignMemberId(playerMember.getId())).thenReturn(List.of(
                CharacterSheetVisibility.builder().section(SheetSection.ATTRIBUTES).hiddenByMaster(true).build(),
                CharacterSheetVisibility.builder().section(SheetSection.INVENTORY).hiddenByMaster(true).build()));

        SheetExportFile player = service.export(sheet.getId(), playerUser.getId());
        assertThat(player.sheet().attributes()).isNull();
        assertThat(player.sheet().inventory()).isNull();
        assertThat(player.sheet().money()).isNull();
        assertThat(player.sheet().hpMax()).isEqualTo(22);

        SheetExportFile master = service.export(sheet.getId(), masterUser.getId());
        assertThat(master.sheet().attributes()).isNotNull();
        assertThat(master.sheet().inventory()).hasSize(1);
    }

    @Test
    @DisplayName("ficha de NPC: só o dono exporta")
    void exportNpcSheet() {
        UUID owner = UUID.randomUUID();
        CharacterSheet npc = CharacterSheet.builder().id(UUID.randomUUID()).npcId(UUID.randomUUID()).npcOwnerId(owner)
                .name("Rival").injuries(new ArrayList<>()).inventory(new ArrayList<>()).build();
        lenient().when(sheetRepository.findById(npc.getId())).thenReturn(Optional.of(npc));
        assertThat(service.export(npc.getId(), owner).source().npcId()).isEqualTo(npc.getNpcId());
        assertThatThrownBy(() -> service.export(npc.getId(), masterUser.getId()))
                .isInstanceOf(CharacterSheetNotFoundException.class);
    }

    // ------------------------------------------------------------------ importar

    @Test
    @DisplayName("importar: ida e volta cria ficha PENDING_APPROVAL com os dados do arquivo")
    void importHappyPath() throws Exception {
        byte[] bytes = mapper.writeValueAsBytes(service.export(sheet.getId(), playerUser.getId()));
        UUID newcomer = otherUser.getId();

        SheetImportResponse r = service.importSheet(campaign.getId(), bytes, "kaito.tatakai.json", newcomer);

        ArgumentCaptor<CharacterSheet> cap = ArgumentCaptor.forClass(CharacterSheet.class);
        verify(sheetRepository).save(cap.capture());
        CharacterSheet s = cap.getValue();
        assertThat(s.getBuildStatus()).isEqualTo(BuildStatus.PENDING_APPROVAL);
        assertThat(s.getCampaignMember()).isSameAs(otherMember);
        assertThat(s.getName()).isEqualTo("Kaito");
        assertThat(s.getCon()).isEqualTo(12);
        assertThat(s.getCurrentHp()).isEqualTo(20);
        assertThat(s.getInventory()).hasSize(1);
        assertThat(r.warnings()).isEmpty();
        verify(activityLog).record(any(CharacterSheet.class), eq(newcomer), eq(ActorRole.PLAYER),
                eq(ActivityCategory.BUILD), eq("IMPORT"), any(), any(), eq("kaito.tatakai.json"), any(), any());
    }

    @Test
    @DisplayName("importar: avisos para catálogo ausente, versão diferente e atual > máximo (cortado)")
    void importWarnings() {
        UUID traitId = UUID.randomUUID();
        UUID clanId = UUID.randomUUID();
        lenient().when(clanCatalog.findById(clanId)).thenReturn(Optional.of(Clan.builder().id(clanId).version(5).build()));
        String body = """
                {"schemaVersion":1,
                 "sheet":{"name":"Zed","attributes":{"STR":1500,"DEX":10,"CON":10,"INT":10,"CHA":10,"MEN":10,"TAL":10},
                          "hpMax":20,"spMax":10,"kpMax":3,"currentHp":99,"currentSp":10,"currentKp":3},
                 "traits":[{"traitId":"%s","traitVersion":1,"name":"Sumido"}],
                 "clans":[{"clanId":"%s","clanVersion":1,"name":"Velho"}],
                 "arts":[{"artId":"%s","artName":"Arte X","techniques":[{"name":"Golpe"}]}],
                 "instincts":[{"instinctId":"%s","name":"Faro"}]}
                """.formatted(traitId, clanId, UUID.randomUUID(), UUID.randomUUID());

        SheetImportResponse r = service.importSheet(campaign.getId(), json(body), "z.json", otherUser.getId());

        assertThat(r.warnings()).hasSize(6)
                .anyMatch(w -> w.contains("STR")).anyMatch(w -> w.contains("HP atual"))
                .anyMatch(w -> w.contains("Sumido")).anyMatch(w -> w.contains("Velho"))
                .anyMatch(w -> w.contains("Arte X")).anyMatch(w -> w.contains("Faro"));
        ArgumentCaptor<CharacterSheet> cap = ArgumentCaptor.forClass(CharacterSheet.class);
        verify(sheetRepository).save(cap.capture());
        assertThat(cap.getValue().getCurrentHp()).isEqualTo(20);
        assertThat(cap.getValue().getStr()).isEqualTo(999);
        assertThat(cap.getValue().getTraits()).hasSize(1); // snapshot mantido
        verify(techniqueRepository).save(any(CharacterTechnique.class));
    }

    @Test
    @DisplayName("importar: 403 para Mestre e não membro")
    void importGuards() {
        byte[] ok = json("{\"schemaVersion\":1,\"sheet\":{\"name\":\"A\"}}");
        assertThatThrownBy(() -> service.importSheet(campaign.getId(), ok, "a.json", masterUser.getId()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.importSheet(campaign.getId(), ok, "a.json", UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
        verify(sheetRepository, never()).save(any());
    }

    @Test
    @DisplayName("importar: 400 para schemaVersion errado, JSON inválido, grande demais e extensão errada")
    void importInvalid() {
        UUID u = otherUser.getId();
        assertThatThrownBy(() -> service.importSheet(campaign.getId(),
                json("{\"schemaVersion\":2,\"sheet\":{\"name\":\"A\"}}"), "a.json", u))
                .isInstanceOf(InvalidCharacterSheetException.class).hasMessageContaining("2");
        assertThatThrownBy(() -> service.importSheet(campaign.getId(), json("não é json"), "a.json", u))
                .isInstanceOf(InvalidCharacterSheetException.class);
        assertThatThrownBy(() -> service.importSheet(campaign.getId(), new byte[1024 * 1024 + 1], "a.json", u))
                .isInstanceOf(InvalidCharacterSheetException.class).hasMessageContaining("1 MB");
        assertThatThrownBy(() -> service.importSheet(campaign.getId(),
                json("{\"schemaVersion\":1,\"sheet\":{\"name\":\"A\"}}"), "a.txt", u))
                .isInstanceOf(InvalidCharacterSheetException.class);
        verify(sheetRepository, never()).save(any());
    }

    // ------------------------------------------------------------------ §53.6 partes perdidas e marcas

    @Test
    @DisplayName("§53.6: export leva partes perdidas e marcas desenhadas; import devolve as duas")
    void exportImportBodyMarks() throws Exception {
        var hand = com.tatakai.manager.sheet.entity.BodyPart.LEFT_HAND;
        sheet.setMissingParts(new ArrayList<>(List.of(hand)));
        sheet.getWounds().add(com.tatakai.manager.sheet.entity.WoundMark.builder().sheet(sheet)
                .part(com.tatakai.manager.sheet.entity.BodyPart.TORSO).type(com.tatakai.manager.sheet.entity.WoundType.SCAR)
                .geometry(new com.tatakai.manager.sheet.dto.request.WoundGeometry(List.of(List.of(0.1, 0.1), List.of(0.5, 0.6)), null))
                .build());

        SheetExportFile f = service.export(sheet.getId(), playerUser.getId());
        assertThat(f.sheet().missingParts()).containsExactly(hand);
        assertThat(f.sheet().wounds()).hasSize(1);

        service.importSheet(campaign.getId(), mapper.writeValueAsBytes(f), "k.json", otherUser.getId());
        ArgumentCaptor<CharacterSheet> cap = ArgumentCaptor.forClass(CharacterSheet.class);
        verify(sheetRepository).save(cap.capture());
        assertThat(cap.getValue().getMissingParts()).containsExactly(hand);
        assertThat(cap.getValue().getWounds()).singleElement()
                .satisfies(w -> assertThat(w.getSheet()).isSameAs(cap.getValue()));
    }

    @Test
    @DisplayName("§53.6: marca com forma inválida no arquivo é descartada com aviso")
    void importInvalidWound() {
        String body = """
                {"schemaVersion":1,
                 "sheet":{"name":"Zed","hpMax":20,"spMax":10,"kpMax":3,
                          "wounds":[{"part":"HEAD","type":"HOLE","geometry":{"points":[[0.5,0.5]]}}]}}
                """;
        SheetImportResponse r = service.importSheet(campaign.getId(), json(body), "z.json", otherUser.getId());
        assertThat(r.warnings()).anyMatch(w -> w.contains("Marca"));
        ArgumentCaptor<CharacterSheet> cap = ArgumentCaptor.forClass(CharacterSheet.class);
        verify(sheetRepository).save(cap.capture());
        assertThat(cap.getValue().getWounds()).isEmpty();
    }

    @Test
    @DisplayName("exportar e importar preserva a chave do traço")
    void exportImportPreservaTraitKey() throws Exception {
        sheet.setTraits(new ArrayList<>(List.of(com.tatakai.manager.sheet.entity.CharacterTrait.builder()
                .sheet(sheet).name("Ossagem").traitKey("OSSAGEM").build())));
        byte[] bytes = mapper.writeValueAsBytes(service.export(sheet.getId(), playerUser.getId()));
        var global = com.tatakai.manager.catalog.entity.TraitDefinition.builder().id(UUID.randomUUID())
                .name("Ossagem").key("OSSAGEM").build();
        lenient().when(traitCatalog.findFirstByName("Ossagem")).thenReturn(Optional.of(global));

        service.importSheet(campaign.getId(), bytes, "kaito.tatakai.json", otherUser.getId());

        ArgumentCaptor<CharacterSheet> cap = ArgumentCaptor.forClass(CharacterSheet.class);
        verify(sheetRepository).save(cap.capture());
        assertThat(cap.getValue().getTraits()).extracting("traitKey").containsExactly("OSSAGEM");
    }

    @Test
    void importNaoConfiaNaChaveDoArquivo() throws Exception {
        sheet.setTraits(new ArrayList<>(List.of(com.tatakai.manager.sheet.entity.CharacterTrait.builder()
                .sheet(sheet).name("Ossagem").traitKey("FISICO_PERFEITO").build())));
        byte[] bytes = mapper.writeValueAsBytes(service.export(sheet.getId(), playerUser.getId()));
        var homonym = com.tatakai.manager.catalog.entity.TraitDefinition.builder().id(UUID.randomUUID())
                .name("Ossagem").campaignId(UUID.randomUUID()).build();
        lenient().when(traitCatalog.findFirstByName("Ossagem")).thenReturn(Optional.of(homonym));

        service.importSheet(campaign.getId(), bytes, "kaito.tatakai.json", otherUser.getId());

        ArgumentCaptor<CharacterSheet> cap = ArgumentCaptor.forClass(CharacterSheet.class);
        verify(sheetRepository).save(cap.capture());
        assertThat(cap.getValue().getTraits()).extracting("traitKey").containsOnlyNulls();
    }

    @Test
    @DisplayName("1.3: export leva Fama, Fama do submundo e Calor; import devolve os cinco valores")
    void exportImportSocial() throws Exception {
        sheet.setFame(com.tatakai.manager.sheet.entity.FameLevel.NATIONAL);
        sheet.setFameAdjustment(1);
        sheet.setUnderworldFame(com.tatakai.manager.sheet.entity.FameLevel.LOCAL);
        sheet.setUnderworldFameAdjustment(-1);
        sheet.setHeat(4);
        sheet.setHeatAdjustment(2);

        SheetExportFile f = service.export(sheet.getId(), playerUser.getId());
        assertThat(f.sheet().social()).isNotNull();

        service.importSheet(campaign.getId(), mapper.writeValueAsBytes(f), "k.json", otherUser.getId());
        ArgumentCaptor<CharacterSheet> cap = ArgumentCaptor.forClass(CharacterSheet.class);
        verify(sheetRepository).save(cap.capture());
        CharacterSheet c = cap.getValue();
        assertThat(c.getFame()).isEqualTo(com.tatakai.manager.sheet.entity.FameLevel.NATIONAL);
        assertThat(c.getFameAdjustment()).isEqualTo(1);
        assertThat(c.getUnderworldFame()).isEqualTo(com.tatakai.manager.sheet.entity.FameLevel.LOCAL);
        assertThat(c.getUnderworldFameAdjustment()).isEqualTo(-1);
        assertThat(c.getHeat()).isEqualTo(4);
        assertThat(c.getHeatAdjustment()).isEqualTo(2);
    }

    // ------------------------------------------------------------------ NPC

    private CharacterSheet lightNpcSheet(UUID owner) {
        CharacterSheet s = CharacterSheet.builder().id(UUID.randomUUID()).npcId(UUID.randomUUID()).npcOwnerId(owner)
                .name("Rival").combatReady(false).build();
        lenient().when(sheetRepository.findById(s.getId())).thenReturn(Optional.of(s));
        return s;
    }

    @Test
    @DisplayName("exportar: ficha leve de NPC sai com o bloco npc; ficha de jogador não tem bloco")
    void exportLightNpcSheet() {
        UUID owner = UUID.randomUUID();
        CharacterSheet s = lightNpcSheet(owner);
        lenient().when(npcRepository.findById(s.getNpcId())).thenReturn(Optional.of(Npc.builder().id(s.getNpcId())
                .description("Velho mestre").didactics(Didactics.SAGE)
                .interactions(new ArrayList<>(List.of(new NpcInteraction("Treino", "Aula", null, (short) 1))))
                .build()));

        SheetExportFile f = service.export(s.getId(), owner);

        assertThat(f.npc().description()).isEqualTo("Velho mestre");
        assertThat(f.npc().interactions()).singleElement().satisfies(i -> assertThat(i.name()).isEqualTo("Aula"));
        assertThat(f.npc().didactics()).isEqualTo(Didactics.SAGE);
        assertThat(f.npc().combatReady()).isFalse();
        assertThat(service.export(sheet.getId(), playerUser.getId()).npc()).isNull();
    }

    @Test
    @DisplayName("exportar: Conhecimentos saem, menos para o jogador com a seção oculta")
    void exportKnowledge() {
        sheet.getKnowledge().add(CharacterKnowledge.builder().sheet(sheet).knowledgeKey("MEDICINA").name("Medicina")
                .level(2).points(3).build());
        assertThat(service.export(sheet.getId(), playerUser.getId()).knowledge())
                .singleElement().satisfies(k -> assertThat(k.level()).isEqualTo(2));

        lenient().when(visibilityRepository.findByCampaignMemberId(playerMember.getId())).thenReturn(List.of(
                CharacterSheetVisibility.builder().section(SheetSection.KNOWLEDGE).hiddenByMaster(true).build()));
        assertThat(service.export(sheet.getId(), playerUser.getId()).knowledge()).isNull();
        assertThat(service.export(sheet.getId(), masterUser.getId()).knowledge()).hasSize(1);
    }

    @Test
    @DisplayName("ida e volta preserva Spec e Conhecimento; conhecimento inválido vira aviso")
    void roundTripSpecAndKnowledge() throws Exception {
        sheet.setTraits(new ArrayList<>(List.of(CharacterTrait.builder().sheet(sheet).name("Boxeador").kind("SPEC")
                .build())));
        sheet.getKnowledge().add(CharacterKnowledge.builder().sheet(sheet).knowledgeKey("MEDICINA").name("Medicina")
                .restricted(true).level(2).points(3).build());
        sheet.getKnowledge().add(CharacterKnowledge.builder().sheet(sheet).knowledgeKey("X").name("<b>").build());
        byte[] bytes = mapper.writeValueAsBytes(service.export(sheet.getId(), playerUser.getId()));

        SheetImportResponse r = service.importSheet(campaign.getId(), bytes, "k.json", otherUser.getId());

        ArgumentCaptor<CharacterSheet> cap = ArgumentCaptor.forClass(CharacterSheet.class);
        verify(sheetRepository).save(cap.capture());
        assertThat(cap.getValue().getTraits()).singleElement()
                .satisfies(t -> assertThat(t.getKind()).isEqualTo("SPEC"));
        assertThat(cap.getValue().getKnowledge()).singleElement().satisfies(k -> {
            assertThat(k.getKnowledgeKey()).isEqualTo("MEDICINA");
            assertThat(k.isRestricted()).isTrue();
            assertThat(k.getPoints()).isEqualTo(3);
        });
        assertThat(r.warnings()).singleElement().asString().contains("Conhecimento");
    }

    @Test
    @DisplayName("importar ficha: arquivo de NPC é recusado")
    void importSheetRejectsNpcFile() {
        byte[] body = json("{\"schemaVersion\":1,\"sheet\":{\"name\":\"A\"},\"npc\":{}}");
        assertThatThrownBy(() -> service.importSheet(campaign.getId(), body, "a.json", otherUser.getId()))
                .isInstanceOf(InvalidCharacterSheetException.class).hasMessageContaining("NPC");
        verify(sheetRepository, never()).save(any());
    }

    @Test
    @DisplayName("importar NPC: arte fora do catálogo não cria CharacterArt; técnicas viram avulsas e vem aviso")
    void importNpcArteForaDoCatalogo() {
        UUID master = masterUser.getId();
        UUID npcId = UUID.randomUUID();
        CharacterSheet created = lightNpcSheet(master);
        lenient().when(npcService.create(eq(master), any(CreateNpcRequest.class))).thenReturn(new NpcResponse(npcId,
                "Zed", "d", null, null, null, master, false, null, created.getId(), false, null, null));
        lenient().when(sheetRepository.findByNpcId(npcId)).thenReturn(Optional.of(created));
        String file = """
                {"schemaVersion":1,"sheet":{"name":"Zed","attributes":{"STR":12},"hpMax":20,"spMax":10,"kpMax":3},
                 "arts":[{"artName":"Arte Nova","category":"CREATED","graduation":"MASTER","status":"ACTIVE","graduationPoints":0,
                          "techniques":[{"kind":"TECHNIQUE","name":"Golpe","graduation":"BEGINNER","complexity":5,"trainingPoints":5,
                                         "trainingProgress":5,"state":"ACTIVE","mastery":"STANDARD","masteryPoints":0,"bonuses":[]}]}],
                 "npc":{"description":"d","interactions":[],"combatReady":true}}
                """;

        NpcImportResponse r = service.importNpc(campaign.getId(), json(file), "z.json", master);

        verify(artRepository, never()).save(any(CharacterArt.class));
        verify(techniqueRepository).save(org.mockito.ArgumentMatchers.argThat((CharacterTechnique t) -> t.getCharacterArt() == null && "Golpe".equals(t.getName())));
        assertThat(r.warnings()).anyMatch(w -> w.contains("avulsas"));
    }

    private static final String NPC_FILE = """
            {"schemaVersion":1,
             "sheet":{"name":"Zed","attributes":{"STR":12},"hpMax":20,"spMax":10,"kpMax":3},
             "npc":{"description":"d","interactions":[{"type":"Treino","name":"Aula","idlePointCost":1}],
                    "didactics":"SAGE","temperament":"calmo","combatReady":false}}
            """;

    @Test
    @DisplayName("importar em NPC existente: substitui a ficha leve, mantém o nome e exige dono e ficha leve")
    void importIntoExistingNpc() {
        UUID master = masterUser.getId();
        CharacterSheet light = lightNpcSheet(master);
        light.setName("Zed antigo");
        UUID npcId = light.getNpcId();
        lenient().when(sheetRepository.findByNpcId(npcId)).thenReturn(Optional.of(light));

        NpcImportResponse r = service.importIntoNpc(npcId, json(NPC_FILE.replace("\"combatReady\":false", "\"combatReady\":true")),
                "z.json", master);

        assertThat(light.getStr()).isEqualTo(12);
        assertThat(light.getName()).isEqualTo("Zed antigo");
        assertThat(light.isCombatReady()).isTrue();
        assertThat(r.sheetId()).isEqualTo(light.getId());
        assertThatThrownBy(() -> service.importIntoNpc(npcId, json(NPC_FILE), "z.json", master))
                .isInstanceOf(InvalidCharacterSheetException.class);
        assertThatThrownBy(() -> service.importIntoNpc(npcId, json(NPC_FILE), "z.json", UUID.randomUUID()))
                .isInstanceOf(CharacterSheetNotFoundException.class);
    }

    @Test
    @DisplayName("importar NPC: cria no acervo, preenche a ficha, associa oculto e registra")
    void importNpcHappyPath() {
        UUID master = masterUser.getId();
        UUID npcId = UUID.randomUUID();
        CharacterSheet created = lightNpcSheet(master);
        lenient().when(npcService.create(eq(master), any(CreateNpcRequest.class))).thenReturn(new NpcResponse(npcId,
                "Zed", "d", null, null, null, master, false, null, created.getId(), false, null, null));
        lenient().when(sheetRepository.findByNpcId(npcId)).thenReturn(Optional.of(created));

        NpcImportResponse r = service.importNpc(campaign.getId(), json(NPC_FILE), "z.json", master);

        ArgumentCaptor<CreateNpcRequest> req = ArgumentCaptor.forClass(CreateNpcRequest.class);
        verify(npcService).create(eq(master), req.capture());
        assertThat(req.getValue().name()).isEqualTo("Zed");
        assertThat(req.getValue().description()).isEqualTo("d");
        assertThat(req.getValue().interactions()).hasSize(1);
        assertThat(req.getValue().didactics()).isEqualTo(Didactics.SAGE);
        assertThat(req.getValue().temperament()).isEqualTo("calmo");
        assertThat(created.getStr()).isEqualTo(12);
        assertThat(created.isCombatReady()).isFalse();
        verify(npcService).associate(npcId, campaign.getId(), master);
        verify(npcService).setVisibility(campaign.getId(), npcId, master, false);
        verify(activityLog).record(eq(created), eq(master), eq(ActorRole.MASTER), eq(ActivityCategory.BUILD),
                eq("IMPORT"), any(), any(), eq("z.json"), any(), any());
        assertThat(r.npcId()).isEqualTo(npcId);
        assertThat(r.sheetId()).isEqualTo(created.getId());
    }

    @Test
    @DisplayName("importar NPC: 403 para jogador e não-membro; 400 sem bloco npc ou com dados inválidos")
    void importNpcGuards() {
        UUID master = masterUser.getId();
        assertThatThrownBy(() -> service.importNpc(campaign.getId(), json(NPC_FILE), "z.json", playerUser.getId()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.importNpc(campaign.getId(), json(NPC_FILE), "z.json", UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
        for (String bad : List.of(
                "{\"schemaVersion\":1,\"sheet\":{\"name\":\"A\"}}",
                NPC_FILE.replace("\"Aula\"", "\"<script>\""),
                NPC_FILE.replace("\"Aula\"", "\"" + "a".repeat(101) + "\""),
                NPC_FILE.replace("\"description\":\"d\"", "\"specs\":[null]"))) {
            assertThatThrownBy(() -> service.importNpc(campaign.getId(), json(bad), "z.json", master))
                    .isInstanceOf(InvalidCharacterSheetException.class);
        }
        verify(npcService, never()).create(any(), any());
    }
}
