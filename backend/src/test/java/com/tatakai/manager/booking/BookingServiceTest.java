package com.tatakai.manager.booking;

import com.tatakai.manager.auth.entity.User;
import com.tatakai.manager.auth.repository.UserRepository;
import com.tatakai.manager.campaign.entity.Campaign;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.log.repository.InteractionLogRepository;
import com.tatakai.manager.npc.entity.CampaignNpc;
import com.tatakai.manager.npc.entity.Npc;
import com.tatakai.manager.npc.entity.NpcInteraction;
import com.tatakai.manager.npc.exception.NpcNotFoundException;
import com.tatakai.manager.npc.repository.CampaignNpcRepository;
import com.tatakai.manager.npc.repository.NpcRepository;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import com.tatakai.manager.timeskip.dto.request.CreateBookingRequest;
import com.tatakai.manager.timeskip.dto.response.BookingResponse;
import com.tatakai.manager.timeskip.dto.response.SlotUpdateMessage;
import com.tatakai.manager.timeskip.entity.Booking;
import com.tatakai.manager.timeskip.entity.SoloActivityType;
import com.tatakai.manager.timeskip.entity.TimeSkip;
import com.tatakai.manager.timeskip.entity.TimeSkipActivity;
import com.tatakai.manager.timeskip.entity.TimeSkipDay;
import com.tatakai.manager.timeskip.entity.TimeSkipStatus;
import com.tatakai.manager.timeskip.exception.BookingAlreadyPassedException;
import com.tatakai.manager.timeskip.entity.TimeSkipMode;
import com.tatakai.manager.timeskip.exception.InvalidBookingException;
import com.tatakai.manager.timeskip.exception.SlotTakenException;
import com.tatakai.manager.timeskip.exception.TimeSkipActivityNotFoundException;
import com.tatakai.manager.timeskip.exception.TimeSkipClosedException;
import com.tatakai.manager.timeskip.repository.BookingRepository;
import com.tatakai.manager.timeskip.repository.TimeSkipActivityRepository;
import com.tatakai.manager.timeskip.repository.TimeSkipDayRepository;
import com.tatakai.manager.timeskip.repository.TimeSkipRepository;
import com.tatakai.manager.timeskip.service.BookingService;
import com.tatakai.manager.timeskip.websocket.SlotEventPublisher;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("BookingService — Sprint 5 (US-12, US-13, US-14)")
class BookingServiceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private TimeSkipRepository timeSkipRepository;
    @Mock private TimeSkipDayRepository timeSkipDayRepository;
    @Mock private CampaignNpcRepository campaignNpcRepository;
    @Mock private CampaignMemberRepository memberRepository;
    @Mock private UserRepository userRepository;
    @Mock private NpcRepository npcRepository;
    @Mock private TimeSkipActivityRepository timeSkipActivityRepository;
    @Mock private SlotEventPublisher slotEventPublisher;
    @Mock private com.tatakai.manager.log.repository.InteractionLogRepository logRepository;
    @Mock private com.tatakai.manager.timeskip.repository.TimeSkipSubmissionRepository submissionRepository;
    @Mock private com.tatakai.manager.martial.repository.CharacterTechniqueRepository techniqueRepository;

    private BookingService service;

    private User master;
    private User player;
    private Campaign campaign;
    private TimeSkip activeSkip;
    private TimeSkipDay day3;
    private Npc aldric;

    @BeforeEach
    void setUp() {
        service = new BookingService(bookingRepository, timeSkipRepository, timeSkipDayRepository,
                campaignNpcRepository, memberRepository, userRepository, npcRepository,
                timeSkipActivityRepository, slotEventPublisher, logRepository, submissionRepository, techniqueRepository);

        master = User.builder().id(UUID.randomUUID()).name("Mestre").build();
        player = User.builder().id(UUID.randomUUID()).name("Ana").build();
        campaign = Campaign.builder().id(UUID.randomUUID()).name("Aether").master(master).build();
        activeSkip = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign)
                .name("Inverno").totalDays((short) 7).status(TimeSkipStatus.ACTIVE).build();
        day3 = TimeSkipDay.builder().id(UUID.randomUUID()).timeSkip(activeSkip).dayNumber((short) 3).build();
        aldric = Npc.builder().id(UUID.randomUUID()).name("Aldric").ownerId(master.getId())
                .interactions(new java.util.ArrayList<>(java.util.List.of(
                        new NpcInteraction("Treino", "Treino", "Sessão de treino", (short) 2)))).build();
    }

    private void mockPlayerMember() {
        when(memberRepository.findByCampaignIdAndUserId(campaign.getId(), player.getId()))
                .thenReturn(Optional.of(CampaignMember.builder()
                        .campaign(campaign).user(player).role(Role.PLAYER).build()));
    }

    private void mockVisibleAssociation() {
        when(campaignNpcRepository.findByCampaignIdAndNpcId(campaign.getId(), aldric.getId()))
                .thenReturn(Optional.of(CampaignNpc.builder()
                        .campaign(campaign).npcId(aldric.getId()).visible(true).build()));
        when(npcRepository.findById(aldric.getId())).thenReturn(Optional.of(aldric));
    }

    private CreateBookingRequest req(short slot) {
        return new CreateBookingRequest(aldric.getId(), (short) 3, slot, "Treino", null, null, null, null, null, null, null);
    }

    private CreateBookingRequest soloReq(short slot, SoloActivityType type, String description) {
        return new CreateBookingRequest(null, (short) 3, slot, null, type, null, description, null, null, null, null);
    }

    private CreateBookingRequest customActivityReq(short slot, UUID activityId) {
        return new CreateBookingRequest(null, (short) 3, slot, null, null, activityId, null, null, null, null, null);
    }

    @Test
    @DisplayName("US-13: reserva de slot livre com sucesso")
    void book_availableSlot_success() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId()))
                .thenReturn(java.util.List.of());
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(UUID.randomUUID());
            return b;
        });

        BookingResponse res = service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 2));

        assertThat(res.npcName()).isEqualTo("Aldric");
        assertThat(res.userName()).isEqualTo("Ana");
        assertThat(res.slotNumber()).isEqualTo((short) 2);
        assertThat(res.dayNumber()).isEqualTo((short) 3);
        assertThat(res.interactionName()).isEqualTo("Treino");
        assertThat(res.idlePointCost()).isEqualTo((short) 2);

        // US-15: broadcast de BOOKED no canal da campanha
        var captor = org.mockito.ArgumentCaptor.forClass(SlotUpdateMessage.class);
        verify(slotEventPublisher).publish(captor.capture());
        SlotUpdateMessage msg = captor.getValue();
        assertThat(msg.event()).isEqualTo(SlotUpdateMessage.SlotEvent.BOOKED);
        assertThat(msg.campaignId()).isEqualTo(campaign.getId());
        assertThat(msg.npcId()).isEqualTo(aldric.getId());
        assertThat(msg.slotNumber()).isEqualTo((short) 2);
    }

    @Test
    @DisplayName("US-13: reservar slot já ocupado retorna conflito (409)")
    void book_takenSlot_throwsConflict() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        Booking existing = Booking.builder().id(UUID.randomUUID()).timeSkipDay(day3)
                .npcId(aldric.getId()).user(master).slotNumber((short) 1)
                .interactionName("Treino").idlePointCost((short) 1).build();
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId()))
                .thenReturn(java.util.List.of(existing));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 1)))
                .isInstanceOf(SlotTakenException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("US-13: corrida concorrente — violação de unicidade vira conflito (409)")
    void book_concurrentRace_dataIntegrity_throwsConflict() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId()))
                .thenReturn(java.util.List.of());
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        // Dois jogadores passaram pela checagem de sobreposição; o banco rejeita o segundo via constraint única
        when(bookingRepository.save(any(Booking.class)))
                .thenThrow(new DataIntegrityViolationException("uk_booking_slot"));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 1)))
                .isInstanceOf(SlotTakenException.class);
    }

    @Test
    @DisplayName("US-13: mesmo jogador pode ocupar mais de um slot do mesmo NPC no dia")
    void book_multipleSlotsSameNpcSameDay_allowed() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        // a faixa 3-4 está livre: a reserva existente no slot 1 (custo 2) ocupa só 1-2
        Booking existing = Booking.builder().id(UUID.randomUUID()).timeSkipDay(day3)
                .npcId(aldric.getId()).user(player).slotNumber((short) 1)
                .interactionName("Treino").idlePointCost((short) 2).build();
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId()))
                .thenReturn(java.util.List.of(existing));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingResponse res = service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 3));

        assertThat(res.slotNumber()).isEqualTo((short) 3);
    }

    @Test
    @DisplayName("US-13: não é possível agendar em TimeSkip encerrado (409)")
    void book_onClosedTimeSkip_rejected() {
        TimeSkip closed = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign)
                .name("Velho").totalDays((short) 3).status(TimeSkipStatus.CLOSED).build();
        mockPlayerMember();
        when(timeSkipRepository.findById(closed.getId())).thenReturn(Optional.of(closed));

        assertThatThrownBy(() -> service.book(campaign.getId(), closed.getId(), player.getId(), req((short) 1)))
                .isInstanceOf(TimeSkipClosedException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("US-13: tipo de interação não aceito pelo NPC é rejeitado (400)")
    void book_invalidInteractionType_rejected() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();

        var badReq = new CreateBookingRequest(aldric.getId(), (short) 3, (short) 1, "Trabalho", null, null, null, null, null, null, null);

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), badReq))
                .isInstanceOf(InvalidBookingException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("US-13: jogador não pode agendar NPC oculto (404)")
    void book_hiddenNpc_asPlayer_throwsNotFound() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(campaignNpcRepository.findByCampaignIdAndNpcId(campaign.getId(), aldric.getId()))
                .thenReturn(Optional.of(CampaignNpc.builder()
                        .campaign(campaign).npcId(aldric.getId()).visible(false).build()));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 1)))
                .isInstanceOf(NpcNotFoundException.class);
    }

    @Test
    @DisplayName("NPC só de combate (bookable=false) não aceita agendamento (400)")
    void book_notBookableNpc_throwsInvalid() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(campaignNpcRepository.findByCampaignIdAndNpcId(campaign.getId(), aldric.getId()))
                .thenReturn(Optional.of(CampaignNpc.builder()
                        .campaign(campaign).npcId(aldric.getId()).visible(true).bookable(false).build()));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 1)))
                .isInstanceOf(InvalidBookingException.class);
    }

    @Test
    @DisplayName("F4a: TREINO com alvo dispensa descrição; alvo inválido -> 400; REPOUSO exige qualidade")
    void book_trainingAndRest_validation() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));

        var bad = new CreateBookingRequest(null, (short) 3, (short) 1, null, SoloActivityType.TREINO, null, null,
                "TAL", null, null, null);
        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), bad))
                .isInstanceOf(InvalidBookingException.class);
        var rest = new CreateBookingRequest(null, (short) 3, (short) 1, null, SoloActivityType.REPOUSO, null, null,
                null, null, null, null);
        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), rest))
                .isInstanceOf(InvalidBookingException.class);
        var grad = new CreateBookingRequest(null, (short) 3, (short) 1, null, SoloActivityType.TREINO, null, null,
                "GRADUATION", null, null, null);
        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), grad))
                .isInstanceOf(InvalidBookingException.class);
    }

    @Test
    @DisplayName("US-13: não-membro não pode agendar (403)")
    void book_byNonMember_throwsAccessDenied() {
        when(memberRepository.findByCampaignIdAndUserId(campaign.getId(), player.getId()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 1)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Treino solo com alvo nomeado: o rótulo vai para activityName e aparece para todos")
    void book_training_storesTargetLabel() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(bookingRepository.findByTimeSkipDayIdAndUserId(day3.getId(), player.getId())).thenReturn(java.util.List.of());
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(UUID.randomUUID());
            return b;
        });

        BookingResponse res = service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                new CreateBookingRequest(null, (short) 3, (short) 1, null, SoloActivityType.TREINO, null, null,
                        "STR", null, null, null, null, "Atributo: Força"));

        assertThat(res.activityName()).isEqualTo("Atributo: Força");
    }

    // ---------- treino solo (sem NPC) ----------

    @Test
    @DisplayName("Treino solo: reserva de slot sem NPC com sucesso")
    void book_soloActivity_success() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(bookingRepository.findByTimeSkipDayIdAndUserId(
                day3.getId(), player.getId())).thenReturn(java.util.List.of());
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(UUID.randomUUID());
            return b;
        });

        BookingResponse res = service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                soloReq((short) 2, SoloActivityType.TREINO, "Treinar esgrima sozinho no pátio"));

        assertThat(res.npcId()).isNull();
        assertThat(res.npcName()).isNull();
        assertThat(res.interactionName()).isNull();
        assertThat(res.soloActivityType()).isEqualTo(SoloActivityType.TREINO);
        assertThat(res.description()).isEqualTo("Treinar esgrima sozinho no pátio");
        assertThat(res.idlePointCost()).isEqualTo((short) 1);

        var captor = org.mockito.ArgumentCaptor.forClass(SlotUpdateMessage.class);
        verify(slotEventPublisher).publish(captor.capture());
        assertThat(captor.getValue().npcId()).isNull();
        assertThat(captor.getValue().soloActivityType()).isEqualTo(SoloActivityType.TREINO);
    }

    @Test
    @DisplayName("Treino solo: mesmo jogador não pode ocupar duas vezes o mesmo slot do dia (409)")
    void book_soloActivity_slotTakenBySameUser_rejected() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        Booking existing = Booking.builder().id(UUID.randomUUID()).timeSkipDay(day3)
                .user(player).slotNumber((short) 1)
                .soloActivityType(SoloActivityType.TREINO).description("Treino matinal")
                .idlePointCost((short) 1).build();
        when(bookingRepository.findByTimeSkipDayIdAndUserId(
                day3.getId(), player.getId())).thenReturn(java.util.List.of(existing));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                soloReq((short) 1, SoloActivityType.ESTUDO, "Estudar táticas de combate")))
                .isInstanceOf(SlotTakenException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Treino solo: descrição em branco é rejeitada (400)")
    void book_soloActivity_blankDescription_rejected() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                soloReq((short) 1, SoloActivityType.ACAO_GERAL, "  ")))
                .isInstanceOf(InvalidBookingException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Treino solo: tipo da atividade é obrigatório (400)")
    void book_soloActivity_missingType_rejected() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                soloReq((short) 1, null, "Alguma descrição")))
                .isInstanceOf(InvalidBookingException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Atividade customizada do TimeSkip: reserva com sucesso, usa custo do catálogo")
    void book_customTimeSkipActivity_success() {
        TimeSkipActivity rebuild = TimeSkipActivity.builder().id(UUID.randomUUID())
                .timeSkip(activeSkip).name("Reconstrução da vila")
                .description("Ajudar a reconstruir as casas destruídas").idlePointCost((short) 3).build();
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(bookingRepository.findByTimeSkipDayIdAndUserId(
                day3.getId(), player.getId())).thenReturn(java.util.List.of());
        when(timeSkipActivityRepository.findByIdAndTimeSkipId(rebuild.getId(), activeSkip.getId()))
                .thenReturn(Optional.of(rebuild));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingResponse res = service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                customActivityReq((short) 2, rebuild.getId()));

        assertThat(res.soloActivityType()).isNull();
        assertThat(res.activityId()).isEqualTo(rebuild.getId());
        assertThat(res.activityName()).isEqualTo("Reconstrução da vila");
        assertThat(res.description()).isEqualTo("Ajudar a reconstruir as casas destruídas");
        assertThat(res.idlePointCost()).isEqualTo((short) 3);
    }

    @Test
    @DisplayName("Atividade customizada de outro TimeSkip é rejeitada (404)")
    void book_customTimeSkipActivity_fromOtherTimeSkip_rejected() {
        UUID foreignActivityId = UUID.randomUUID();
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(timeSkipActivityRepository.findByIdAndTimeSkipId(foreignActivityId, activeSkip.getId()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                customActivityReq((short) 2, foreignActivityId)))
                .isInstanceOf(TimeSkipActivityNotFoundException.class);

        verify(bookingRepository, never()).save(any());
    }

    // ---------- ocupação por custo: cada ponto de ócio ocupa um slot ----------

    @Test
    @DisplayName("Ocupação: ação de custo 2 bloqueia também o slot seguinte do NPC (409)")
    void book_rangeOverlap_throwsConflict() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        // reserva existente no slot 2 com custo 2 ocupa a faixa 2-3
        Booking existing = Booking.builder().id(UUID.randomUUID()).timeSkipDay(day3)
                .npcId(aldric.getId()).user(master).slotNumber((short) 2)
                .interactionName("Treino").idlePointCost((short) 2).build();
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId()))
                .thenReturn(java.util.List.of(existing));

        // agendar no slot 3 colide com o fim da faixa do existente
        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 3)))
                .isInstanceOf(SlotTakenException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Ocupação: ação que não cabe nos slots restantes do dia é rejeitada (400)")
    void book_costDoesNotFitDay_rejected() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));

        // Treino custa 2: no slot 4 a faixa iria até o slot 5, além dos 4 do dia
        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 4)))
                .isInstanceOf(InvalidBookingException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Slot extra: ação de custo zero só pode usar o slot extra (400)")
    void book_zeroCost_inNormalSlot_rejected() {
        aldric.getInteractions().add(new NpcInteraction("Conversa", "Conversa", "Só um papo", (short) 0));
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));

        var zeroReq = new CreateBookingRequest(aldric.getId(), (short) 3, (short) 1, "Conversa", null, null, null, null, null, null, null);

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), zeroReq))
                .isInstanceOf(InvalidBookingException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Slot extra: ação com custo maior que zero não pode usar o slot extra (400)")
    void book_nonZeroCost_inExtraSlot_rejected() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));

        // Treino custa 2 — não entra no slot extra (5)
        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                req(TimeSkipDay.EXTRA_SLOT_NUMBER)))
                .isInstanceOf(InvalidBookingException.class);

        verify(bookingRepository, never()).save(any());
    }

    private CreateBookingRequest extraDialogueReq() {
        return new CreateBookingRequest(aldric.getId(), (short) 3, TimeSkipDay.EXTRA_SLOT_NUMBER, "Conversa",
                null, null, null, null, null, null, null);
    }

    @Test
    @DisplayName("Slot extra: interação de NPC de custo zero agendada no slot extra com sucesso")
    void book_zeroCost_inExtraSlot_success() {
        aldric.getInteractions().add(new NpcInteraction("Diálogo", "Conversa", "Papo rápido", (short) 0));
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId()))
                .thenReturn(java.util.List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingResponse res = service.book(campaign.getId(), activeSkip.getId(), player.getId(), extraDialogueReq());

        assertThat(res.slotNumber()).isEqualTo(TimeSkipDay.EXTRA_SLOT_NUMBER);
        assertThat(res.idlePointCost()).isEqualTo((short) 0);
    }

    @Test
    @DisplayName("Slot extra: Período Ocioso: atividade customizada de custo zero não entra no slot extra (400)")
    void book_customZeroCostActivity_inExtraSlot_idlePeriod_rejected() {
        activeSkip.setMode(com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD);
        TimeSkipActivity festival = TimeSkipActivity.builder().id(UUID.randomUUID())
                .timeSkip(activeSkip).name("Festival da colheita")
                .description("Participar do festival da vila").idlePointCost((short) 0).build();
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(timeSkipActivityRepository.findByIdAndTimeSkipId(festival.getId(), activeSkip.getId()))
                .thenReturn(Optional.of(festival));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                customActivityReq(TimeSkipDay.EXTRA_SLOT_NUMBER, festival.getId())))
                .isInstanceOf(InvalidBookingException.class)
                .hasMessageContaining("NPC");

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Repouso extra: atividade do Mestre com qualidade entra no slot extra do Período Ocioso e vira reserva de REPOUSO")
    void book_restActivity_inExtraSlot_idlePeriod_accepted() {
        activeSkip.setMode(com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD);
        TimeSkipActivity sesta = TimeSkipActivity.builder().id(UUID.randomUUID())
                .timeSkip(activeSkip).name("Sesta").description("Descanso extra").idlePointCost((short) 0)
                .restQuality(com.tatakai.manager.progression.entity.RestQuality.COMFORTABLE).build();
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3)).thenReturn(Optional.of(day3));
        when(timeSkipActivityRepository.findByIdAndTimeSkipId(sesta.getId(), activeSkip.getId())).thenReturn(Optional.of(sesta));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(UUID.randomUUID());
            return b;
        });

        var res = service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                customActivityReq(TimeSkipDay.EXTRA_SLOT_NUMBER, sesta.getId()));

        assertThat(res.soloActivityType()).isEqualTo(SoloActivityType.REPOUSO);
        assertThat(res.slotNumber()).isEqualTo(TimeSkipDay.EXTRA_SLOT_NUMBER);
        assertThat(res.idlePointCost()).isEqualTo((short) 0);
    }

    @Test
    @DisplayName("Slot extra: TimeSkip comum: atividade customizada de custo zero segue aceita no slot extra")
    void book_customZeroCostActivity_inExtraSlot_timeSkip_accepted() {
        TimeSkipActivity festival = TimeSkipActivity.builder().id(UUID.randomUUID())
                .timeSkip(activeSkip).name("Festival da colheita")
                .description("Participar do festival da vila").idlePointCost((short) 0).build();
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(timeSkipActivityRepository.findByIdAndTimeSkipId(festival.getId(), activeSkip.getId()))
                .thenReturn(Optional.of(festival));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));

        when(bookingRepository.findByTimeSkipDayIdAndUserId(day3.getId(), player.getId()))
                .thenReturn(java.util.List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingResponse res = service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                customActivityReq(TimeSkipDay.EXTRA_SLOT_NUMBER, festival.getId()));

        assertThat(res.slotNumber()).isEqualTo(TimeSkipDay.EXTRA_SLOT_NUMBER);
    }

    @Test
    @DisplayName("Slot extra: jogador só pode usar o slot extra uma vez por dia (400)")
    void book_secondExtraSlotSameDay_rejected() {
        aldric.getInteractions().add(new NpcInteraction("Diálogo", "Conversa", "Papo rápido", (short) 0));
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.findByTimeSkipDayIdAndUserId(day3.getId(), player.getId()))
                .thenReturn(java.util.List.of(extraBooking(aldric.getId(), null)));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), extraDialogueReq()))
                .isInstanceOf(InvalidBookingException.class)
                .hasMessageContaining("já usou");

        verify(bookingRepository, never()).save(any());
    }

    /** Reserva já existente do jogador no slot extra do dia 3: conversa com NPC (restQuality nulo) ou Repouso extra. */
    private Booking extraBooking(UUID npcId, com.tatakai.manager.progression.entity.RestQuality rest) {
        return Booking.builder().id(UUID.randomUUID()).timeSkipDay(day3).user(player)
                .slotNumber(TimeSkipDay.EXTRA_SLOT_NUMBER).idlePointCost((short) 0)
                .npcId(npcId).restQuality(rest).build();
    }

    private void mockRestExtraEnv(TimeSkipActivity sesta, java.util.List<Booking> mine) {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3)).thenReturn(Optional.of(day3));
        when(timeSkipActivityRepository.findByIdAndTimeSkipId(sesta.getId(), activeSkip.getId())).thenReturn(Optional.of(sesta));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.findByTimeSkipDayIdAndUserId(day3.getId(), player.getId())).thenReturn(mine);
    }

    private TimeSkipActivity sestaActivity() {
        activeSkip.setMode(com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD);
        return TimeSkipActivity.builder().id(UUID.randomUUID()).timeSkip(activeSkip).name("Sesta")
                .description("Descanso extra").idlePointCost((short) 0)
                .restQuality(com.tatakai.manager.progression.entity.RestQuality.COMFORTABLE).build();
    }

    @Test
    @DisplayName("Repouso extra não limita o extra de NPC: com conversa no extra, o Repouso extra do mesmo dia entra")
    void book_restExtra_afterNpcExtra_sameDay_accepted() {
        TimeSkipActivity sesta = sestaActivity();
        mockRestExtraEnv(sesta, java.util.List.of(extraBooking(aldric.getId(), null)));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        var res = service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                customActivityReq(TimeSkipDay.EXTRA_SLOT_NUMBER, sesta.getId()));

        assertThat(res.soloActivityType()).isEqualTo(SoloActivityType.REPOUSO);
    }

    @Test
    @DisplayName("Repouso extra não limita o extra de NPC: com Repouso extra no dia, a conversa no extra ainda entra")
    void book_npcExtra_afterRestExtra_sameDay_accepted() {
        activeSkip.setMode(com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD);
        aldric.getInteractions().add(new NpcInteraction("Diálogo", "Conversa", "Papo rápido", (short) 0));
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3)).thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.findByTimeSkipDayIdAndUserId(day3.getId(), player.getId()))
                .thenReturn(java.util.List.of(extraBooking(null, com.tatakai.manager.progression.entity.RestQuality.COMFORTABLE)));
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId())).thenReturn(java.util.List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        var res = service.book(campaign.getId(), activeSkip.getId(), player.getId(), extraDialogueReq());

        assertThat(res.slotNumber()).isEqualTo(TimeSkipDay.EXTRA_SLOT_NUMBER);
        assertThat(res.npcId()).isEqualTo(aldric.getId());
    }

    @Test
    @DisplayName("TimeSkip normal: o Repouso no extra também não fecha a conversa com NPC")
    void book_npcExtra_afterRestExtra_timeSkipMode_accepted() {
        activeSkip.setMode(com.tatakai.manager.timeskip.entity.TimeSkipMode.TIMESKIP);
        aldric.getInteractions().add(new NpcInteraction("Diálogo", "Conversa", "Papo rápido", (short) 0));
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3)).thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.findByTimeSkipDayIdAndUserId(day3.getId(), player.getId()))
                .thenReturn(java.util.List.of(extraBooking(null, com.tatakai.manager.progression.entity.RestQuality.COMFORTABLE)));
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId())).thenReturn(java.util.List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        var res = service.book(campaign.getId(), activeSkip.getId(), player.getId(), extraDialogueReq());

        assertThat(res.slotNumber()).isEqualTo(TimeSkipDay.EXTRA_SLOT_NUMBER);
        assertThat(res.npcId()).isEqualTo(aldric.getId());
    }

    @Test
    @DisplayName("Repouso extra: só um por dia (400)")
    void book_secondRestExtraSameDay_rejected() {
        TimeSkipActivity sesta = sestaActivity();
        mockRestExtraEnv(sesta, java.util.List.of(
                extraBooking(null, com.tatakai.manager.progression.entity.RestQuality.COMFORTABLE)));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                customActivityReq(TimeSkipDay.EXTRA_SLOT_NUMBER, sesta.getId())))
                .isInstanceOf(InvalidBookingException.class)
                .hasMessageContaining("já usou");
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Descanso no extra: Repouso fixo entra no slot extra de qualquer TimeSkip, a custo zero, sem atividade cadastrada")
    void book_fixedRest_inExtraSlot_costsZero() {
        activeSkip.setMode(com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD);
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3)).thenReturn(Optional.of(day3));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        var res = service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                new CreateBookingRequest(null, (short) 3, TimeSkipDay.EXTRA_SLOT_NUMBER, null, SoloActivityType.REPOUSO,
                        null, null, null, null, com.tatakai.manager.progression.entity.RestQuality.SIMPLE, null));

        assertThat(res.idlePointCost()).isEqualTo((short) 0);
        assertThat(res.restQuality()).isEqualTo(com.tatakai.manager.progression.entity.RestQuality.SIMPLE);
    }

    private CreateBookingRequest lessonReq(String target, UUID techniqueId) {
        return new CreateBookingRequest(aldric.getId(), (short) 3, (short) 1, "Aula de técnica", null, null, null,
                target, techniqueId, null, null);
    }

    private void mockLessonEnv() {
        aldric.getInteractions().add(new NpcInteraction("Aula", "Aula de técnica", "Ensino", (short) 1));
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
    }

    @Test
    @DisplayName("Didática: interação \"Aula\" exige técnica a ensinar (400)")
    void book_lesson_withoutTechnique_rejected() {
        mockLessonEnv();

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), lessonReq(null, null)))
                .isInstanceOf(InvalidBookingException.class)
                .hasMessageContaining("técnica");
        verify(bookingRepository, never()).save(any());
    }

    private com.tatakai.manager.martial.entity.CharacterTechnique techniqueOfArt(UUID techniqueId, UUID artId) {
        var art = com.tatakai.manager.martial.entity.CharacterArt.builder().id(UUID.randomUUID()).artId(artId).build();
        return com.tatakai.manager.martial.entity.CharacterTechnique.builder().id(techniqueId).characterArt(art).build();
    }

    @Test
    @DisplayName("Aula de uma arte: técnica ou base de outra arte é recusada (400)")
    void book_artLesson_otherArt_rejected() {
        UUID arte = UUID.randomUUID(), tid = UUID.randomUUID();
        aldric.getInteractions().add(new NpcInteraction("Aula", "Aula de técnica", "Ensino", (short) 1, null, arte.toString()));
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3)).thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(techniqueRepository.findById(tid)).thenReturn(Optional.of(techniqueOfArt(tid, UUID.randomUUID())));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), lessonReq("TECHNIQUE", tid)))
                .isInstanceOf(InvalidBookingException.class).hasMessageContaining("arte");
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Aula de uma arte: técnica da arte da interação é aceita")
    void book_artLesson_sameArt_accepted() {
        UUID arte = UUID.randomUUID(), tid = UUID.randomUUID();
        aldric.getInteractions().add(new NpcInteraction("Aula", "Aula de técnica", "Ensino", (short) 1, null, arte.toString()));
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3)).thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(techniqueRepository.findById(tid)).thenReturn(Optional.of(techniqueOfArt(tid, arte)));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId())).thenReturn(java.util.List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        service.book(campaign.getId(), activeSkip.getId(), player.getId(), lessonReq("TECHNIQUE", tid));

        verify(bookingRepository).save(any(Booking.class));
    }

    @Test
    @DisplayName("Sensei: interação \"Sensei\" exige a arte a graduar (400)")
    void book_sensei_withoutArt_rejected() {
        aldric.getInteractions().add(new NpcInteraction("Sensei", "Treino sob mestre", "Ensino", (short) 1));
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        var r = new CreateBookingRequest(aldric.getId(), (short) 3, (short) 1, "Treino sob mestre", null, null, null,
                "GRADUATION", null, null, null);

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), r))
                .isInstanceOf(InvalidBookingException.class).hasMessageContaining("arte");
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Didática: \"Aula\" guarda TREINO + técnica no booking com NPC")
    void book_lesson_storesTrainingTarget() {
        mockLessonEnv();
        UUID techniqueId = UUID.randomUUID();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId())).thenReturn(java.util.List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        service.book(campaign.getId(), activeSkip.getId(), player.getId(), lessonReq("TECHNIQUE", techniqueId));

        org.mockito.ArgumentCaptor<Booking> cap = org.mockito.ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(cap.capture());
        assertThat(cap.getValue().getSoloActivityType()).isEqualTo(com.tatakai.manager.timeskip.entity.SoloActivityType.TREINO);
        assertThat(cap.getValue().getTrainingTarget()).isEqualTo("TECHNIQUE");
        assertThat(cap.getValue().getTechniqueId()).isEqualTo(techniqueId);
    }

    @Test
    @DisplayName("Treino com NPC: interação ligada a um atributo guarda TREINO + alvo, sem pedir mais nada")
    void book_linkedAttribute_storesTarget() {
        aldric.getInteractions().add(new NpcInteraction("Treino", "Supino com o mestre", "", (short) 1, "STR"));
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId())).thenReturn(java.util.List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                new CreateBookingRequest(aldric.getId(), (short) 3, (short) 1, "Supino com o mestre", null, null, null,
                        null, null, null, null));

        org.mockito.ArgumentCaptor<Booking> cap = org.mockito.ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(cap.capture());
        assertThat(cap.getValue().getSoloActivityType()).isEqualTo(com.tatakai.manager.timeskip.entity.SoloActivityType.TREINO);
        assertThat(cap.getValue().getTrainingTarget()).isEqualTo("STR");
    }

    @Test
    @DisplayName("Treino solo: faixas de custo do próprio jogador não podem se sobrepor (409)")
    void book_soloRangeOverlap_rejected() {
        TimeSkipActivity rebuild = TimeSkipActivity.builder().id(UUID.randomUUID())
                .timeSkip(activeSkip).name("Reconstrução da vila")
                .description("Ajudar a reconstruir as casas destruídas").idlePointCost((short) 3).build();
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(timeSkipActivityRepository.findByIdAndTimeSkipId(rebuild.getId(), activeSkip.getId()))
                .thenReturn(Optional.of(rebuild));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        // treino existente no slot 3 (custo 1); a atividade de custo 3 no slot 1 ocuparia 1-3
        Booking existing = Booking.builder().id(UUID.randomUUID()).timeSkipDay(day3)
                .user(player).slotNumber((short) 3)
                .soloActivityType(SoloActivityType.TREINO).description("Treino noturno")
                .idlePointCost((short) 1).build();
        when(bookingRepository.findByTimeSkipDayIdAndUserId(
                day3.getId(), player.getId())).thenReturn(java.util.List.of(existing));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                customActivityReq((short) 1, rebuild.getId())))
                .isInstanceOf(SlotTakenException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Slot ocupado por outro NPC do mesmo jogador não aceita nova reserva com NPC nem solo (409)")
    void book_overlapWithOwnNpcBooking_rejected() {
        aldric.getInteractions().add(new NpcInteraction("Treino", "Supino", "", (short) 1, "STR"));
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        Booking other = Booking.builder().id(UUID.randomUUID()).timeSkipDay(day3).user(player).slotNumber((short) 1)
                .npcId(UUID.randomUUID()).idlePointCost((short) 2).build();
        when(bookingRepository.findByTimeSkipDayIdAndUserId(day3.getId(), player.getId())).thenReturn(java.util.List.of(other));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                new CreateBookingRequest(aldric.getId(), (short) 3, (short) 2, "Supino", null, null, null,
                        null, null, null, null)))
                .isInstanceOf(SlotTakenException.class);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Treino solo: dono cancela e libera o slot")
    void cancel_soloActivity_deletesBooking() {
        Booking booking = Booking.builder().id(UUID.randomUUID())
                .timeSkipDay(day3).user(player).slotNumber((short) 1)
                .soloActivityType(SoloActivityType.ESTUDO).description("Estudar história local")
                .idlePointCost((short) 0).build();
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        service.cancel(booking.getId(), player.getId());

        verify(bookingRepository).delete(booking);

        var captor = org.mockito.ArgumentCaptor.forClass(SlotUpdateMessage.class);
        verify(slotEventPublisher).publish(captor.capture());
        assertThat(captor.getValue().npcId()).isNull();
        assertThat(captor.getValue().slotNumber()).isEqualTo((short) 1);
    }

    @Test
    @DisplayName("US-14: dono cancela o próprio agendamento e libera o slot")
    void cancel_byOwner_deletesBooking() {
        Booking booking = Booking.builder().id(UUID.randomUUID())
                .timeSkipDay(day3).npcId(aldric.getId()).npcName(aldric.getName()).user(player)
                .slotNumber((short) 1).interactionName("Treino").idlePointCost((short) 2).build();
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        service.cancel(booking.getId(), player.getId());

        // logs ligados ao agendamento saem antes dele (FK interaction_logs.booking_id)
        var order = org.mockito.Mockito.inOrder(logRepository, bookingRepository);
        order.verify(logRepository).deleteByBookingIn(java.util.List.of(booking));
        order.verify(bookingRepository).delete(booking);

        // US-15: broadcast de CANCELLED liberando o slot
        var captor = org.mockito.ArgumentCaptor.forClass(SlotUpdateMessage.class);
        verify(slotEventPublisher).publish(captor.capture());
        SlotUpdateMessage msg = captor.getValue();
        assertThat(msg.event()).isEqualTo(SlotUpdateMessage.SlotEvent.CANCELLED);
        assertThat(msg.npcId()).isEqualTo(aldric.getId());
        assertThat(msg.slotNumber()).isEqualTo((short) 1);
    }

    @Test
    @DisplayName("Tempo de jogo: jogador não pode cancelar agendamento de dia que já passou (409)")
    void cancel_pastBooking_rejected() {
        // dia atual da campanha = 5; o agendamento é no dia 3 (já passou)
        activeSkip.setMode(TimeSkipMode.IDLE_PERIOD);
        activeSkip.setCurrentDay((short) 5);
        Booking booking = Booking.builder().id(UUID.randomUUID())
                .timeSkipDay(day3).npcId(aldric.getId()).npcName(aldric.getName()).user(player)
                .slotNumber((short) 1).interactionName("Treino").idlePointCost((short) 2).build();
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.cancel(booking.getId(), player.getId()))
                .isInstanceOf(BookingAlreadyPassedException.class);

        verify(bookingRepository, never()).delete(any());
        verify(slotEventPublisher, never()).publish(any());
    }

    @Test
    @DisplayName("Tempo de jogo: não é possível agendar em um dia que já passou (400)")
    void book_onPastDay_rejected() {
        activeSkip.setMode(TimeSkipMode.IDLE_PERIOD);
        activeSkip.setCurrentDay((short) 5);
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 1)))
                .isInstanceOf(InvalidBookingException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("§51.2: em TIMESKIP, dia anterior ao atual continua cancelável")
    void cancel_pastBooking_allowedInTimeSkipMode() {
        activeSkip.setMode(TimeSkipMode.TIMESKIP);
        activeSkip.setCurrentDay((short) 5);
        Booking booking = Booking.builder().id(UUID.randomUUID())
                .timeSkipDay(day3).npcId(aldric.getId()).npcName(aldric.getName()).user(player)
                .slotNumber((short) 1).interactionName("Treino").idlePointCost((short) 2).build();
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        service.cancel(booking.getId(), player.getId());

        verify(bookingRepository).delete(booking);
    }

    @Test
    @DisplayName("§51.2: em TIMESKIP, dia anterior ao atual continua agendável")
    void book_onPastDay_allowedInTimeSkipMode() {
        activeSkip.setMode(TimeSkipMode.TIMESKIP);
        activeSkip.setCurrentDay((short) 5);
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(i -> i.getArgument(0));

        service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 1));

        verify(bookingRepository).save(any(Booking.class));
    }

    @Test
    @DisplayName("§51.2: ação que passa dos slotsPerDay do período é rejeitada (400)")
    void book_beyondSlotsPerDay_rejected() {
        activeSkip.setSlotsPerDay((short) 2);
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));

        // custo 2 a partir do slot 2 ocupa 2..3, mas o período só tem 2 slots
        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 2)))
                .isInstanceOf(InvalidBookingException.class);
    }

    @Test
    @DisplayName("TimeSkip personalizado: com 8 slots, custo 2 no slot 7 cabe (7..8) e o slot 5 é comum")
    void book_customSlots_fitsWithinEight() {
        activeSkip.setSlotsPerDay((short) 8);
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId())).thenReturn(java.util.List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 7)).slotNumber())
                .isEqualTo((short) 7);
        // slot 5 deixa de ser o extra: aceita ação com custo
        assertThat(service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 5)).slotNumber())
                .isEqualTo((short) 5);
    }

    @Test
    @DisplayName("TimeSkip personalizado: com 8 slots, custo 2 no slot 8 não cabe e o extra (9) recusa custo > 0")
    void book_customSlots_rejectsOverflowAndPaidExtra() {
        activeSkip.setSlotsPerDay((short) 8);
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 8)))
                .isInstanceOf(InvalidBookingException.class);
        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 9)))
                .isInstanceOf(InvalidBookingException.class).hasMessageContaining("slot extra");
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("TimeSkip personalizado: o slot extra é 5 até 4 slots por dia e slots + 1 a partir de 5")
    void extraSlotNumber_byslotsPerDay() {
        for (short[] c : new short[][]{{1, 5}, {3, 5}, {4, 5}, {5, 6}, {8, 9}, {12, 13}}) {
            activeSkip.setSlotsPerDay(c[0]);
            assertThat(activeSkip.extraSlotNumber()).isEqualTo(c[1]);
        }
    }

    @Test
    @DisplayName("TimeSkip padrão (4 slots): slot 6 não existe (400)")
    void book_defaultSlots_slotSixRejected() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        mockVisibleAssociation();
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(), req((short) 6)))
                .isInstanceOf(InvalidBookingException.class);
    }

    @Test
    @DisplayName("Mestre da campanha exclui o agendamento de um jogador")
    void cancel_byCampaignMaster_deletesPlayersBooking() {
        Booking booking = Booking.builder().id(UUID.randomUUID())
                .timeSkipDay(day3).npcId(aldric.getId()).npcName(aldric.getName()).user(player)
                .slotNumber((short) 1).interactionName("Treino").idlePointCost((short) 1).build();
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        when(memberRepository.existsByCampaignIdAndUserIdAndRole(campaign.getId(), master.getId(),
                com.tatakai.manager.campaign.entity.Role.MASTER)).thenReturn(true);

        service.cancel(booking.getId(), master.getId());

        verify(bookingRepository).delete(booking);
    }

    @Test
    @DisplayName("US-14: jogador não pode cancelar agendamento de outro (403)")
    void cancel_byNonOwner_throwsAccessDenied() {
        Booking booking = Booking.builder().id(UUID.randomUUID())
                .timeSkipDay(day3).npcId(aldric.getId()).npcName(aldric.getName()).user(player)
                .slotNumber((short) 1).interactionName("Treino").idlePointCost((short) 2).build();
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.cancel(booking.getId(), master.getId()))
                .isInstanceOf(AccessDeniedException.class);

        verify(bookingRepository, never()).delete(any());
    }

    @Test
    @DisplayName("US-12: lista agendamentos do TimeSkip para um membro")
    void listBookings_returnsForTimeSkip() {
        Booking b = Booking.builder().id(UUID.randomUUID())
                .timeSkipDay(day3).npcId(aldric.getId()).npcName(aldric.getName()).user(player)
                .slotNumber((short) 1).interactionName("Treino").idlePointCost((short) 2).build();
        when(memberRepository.existsByCampaignIdAndUserId(campaign.getId(), player.getId()))
                .thenReturn(true);
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(bookingRepository.findByTimeSkipDay_TimeSkipId(activeSkip.getId()))
                .thenReturn(java.util.List.of(b));

        var result = service.listBookings(campaign.getId(), activeSkip.getId(), player.getId());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).slotNumber()).isEqualTo((short) 1);
    }

    // ---------- envio para aprovação (modo TIMESKIP) ----------

    private void mockSubmission(com.tatakai.manager.timeskip.entity.SubmissionStatus status, UUID userId) {
        when(submissionRepository.findByTimeSkipIdAndUserId(activeSkip.getId(), userId))
                .thenReturn(Optional.of(com.tatakai.manager.timeskip.entity.TimeSkipSubmission.builder()
                        .timeSkipId(activeSkip.getId()).userId(userId).status(status).build()));
    }

    private Booking playerBooking() {
        Booking booking = Booking.builder().id(UUID.randomUUID())
                .timeSkipDay(day3).user(player).slotNumber((short) 1)
                .soloActivityType(SoloActivityType.ESTUDO).description("Estudar").idlePointCost((short) 1).build();
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        return booking;
    }

    @Test
    @DisplayName("Envio: jogador com envio PENDING não agenda (SubmissionLocked)")
    void book_withPendingSubmission_locked() {
        mockPlayerMember();
        activeSkip.setMode(TimeSkipMode.TIMESKIP);
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        mockSubmission(com.tatakai.manager.timeskip.entity.SubmissionStatus.PENDING, player.getId());

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                soloReq((short) 1, SoloActivityType.ESTUDO, "x")))
                .isInstanceOf(com.tatakai.manager.timeskip.exception.SubmissionLockedException.class);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Envio: jogador com envio APPROVED não agenda (SubmissionLocked)")
    void book_withApprovedSubmission_locked() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        mockSubmission(com.tatakai.manager.timeskip.entity.SubmissionStatus.APPROVED, player.getId());

        assertThatThrownBy(() -> service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                soloReq((short) 1, SoloActivityType.ESTUDO, "x")))
                .isInstanceOf(com.tatakai.manager.timeskip.exception.SubmissionLockedException.class);
    }

    @Test
    @DisplayName("Envio: envio REJECTED libera o agendamento")
    void book_withRejectedSubmission_passes() {
        mockPlayerMember();
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        mockSubmission(com.tatakai.manager.timeskip.entity.SubmissionStatus.REJECTED, player.getId());
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(UUID.randomUUID());
            return b;
        });

        BookingResponse res = service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                soloReq((short) 1, SoloActivityType.ESTUDO, "x"));

        assertThat(res.slotNumber()).isEqualTo((short) 1);
    }

    @Test
    @DisplayName("Envio: em IDLE_PERIOD não há trava (nem consulta ao envio)")
    void book_idlePeriod_noLock() {
        mockPlayerMember();
        activeSkip.setMode(TimeSkipMode.IDLE_PERIOD);
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(userRepository.findById(player.getId())).thenReturn(Optional.of(player));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        service.book(campaign.getId(), activeSkip.getId(), player.getId(),
                soloReq((short) 1, SoloActivityType.ESTUDO, "x"));

        verify(submissionRepository, never()).findByTimeSkipIdAndUserId(any(), any());
    }

    @Test
    @DisplayName("Envio: Mestre nunca é travado ao agendar")
    void book_master_neverLocked() {
        when(memberRepository.findByCampaignIdAndUserId(campaign.getId(), master.getId()))
                .thenReturn(Optional.of(CampaignMember.builder()
                        .campaign(campaign).user(master).role(Role.MASTER).build()));
        when(timeSkipRepository.findById(activeSkip.getId())).thenReturn(Optional.of(activeSkip));
        when(timeSkipDayRepository.findByTimeSkipIdAndDayNumber(activeSkip.getId(), (short) 3))
                .thenReturn(Optional.of(day3));
        when(userRepository.findById(master.getId())).thenReturn(Optional.of(master));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        service.book(campaign.getId(), activeSkip.getId(), master.getId(),
                soloReq((short) 1, SoloActivityType.ESTUDO, "x"));

        verify(submissionRepository, never()).findByTimeSkipIdAndUserId(any(), any());
    }

    @Test
    @DisplayName("Envio: jogador com envio PENDING não cancela (SubmissionLocked)")
    void cancel_withPendingSubmission_locked() {
        Booking booking = playerBooking();
        mockPlayerMember();
        mockSubmission(com.tatakai.manager.timeskip.entity.SubmissionStatus.PENDING, player.getId());

        assertThatThrownBy(() -> service.cancel(booking.getId(), player.getId()))
                .isInstanceOf(com.tatakai.manager.timeskip.exception.SubmissionLockedException.class);
        verify(bookingRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Envio: envio REJECTED libera o cancelamento")
    void cancel_withRejectedSubmission_passes() {
        Booking booking = playerBooking();
        mockSubmission(com.tatakai.manager.timeskip.entity.SubmissionStatus.REJECTED, player.getId());

        service.cancel(booking.getId(), player.getId());

        verify(bookingRepository).delete(booking);
    }

    @Test
    @DisplayName("Envio: Mestre nunca é travado ao cancelar")
    void cancel_master_neverLocked() {
        Booking booking = Booking.builder().id(UUID.randomUUID())
                .timeSkipDay(day3).user(master).slotNumber((short) 1)
                .soloActivityType(SoloActivityType.ESTUDO).description("x").idlePointCost((short) 1).build();
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        mockSubmission(com.tatakai.manager.timeskip.entity.SubmissionStatus.APPROVED, master.getId());
        when(memberRepository.findByCampaignIdAndUserId(campaign.getId(), master.getId()))
                .thenReturn(Optional.of(CampaignMember.builder()
                        .campaign(campaign).user(master).role(Role.MASTER).build()));

        service.cancel(booking.getId(), master.getId());

        verify(bookingRepository).delete(booking);
    }

    @Test
    @DisplayName("Envio: em IDLE_PERIOD o cancelamento não é travado")
    void cancel_idlePeriod_noLock() {
        activeSkip.setMode(TimeSkipMode.IDLE_PERIOD);
        Booking booking = playerBooking();

        service.cancel(booking.getId(), player.getId());

        verify(bookingRepository).delete(booking);
        verify(submissionRepository, never()).findByTimeSkipIdAndUserId(any(), any());
    }
}
