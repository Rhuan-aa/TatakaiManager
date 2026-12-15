package com.tatakai.manager.timeskip;

import com.tatakai.manager.auth.entity.User;
import com.tatakai.manager.campaign.dto.response.CampaignUpdateMessage;
import com.tatakai.manager.campaign.entity.Campaign;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.campaign.repository.CampaignRepository;
import com.tatakai.manager.log.repository.InteractionLogRepository;
import com.tatakai.manager.progression.service.TrainingService;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import com.tatakai.manager.timeskip.dto.request.CreateTimeSkipRequest;
import com.tatakai.manager.timeskip.dto.response.TimeSkipResponse;
import com.tatakai.manager.timeskip.entity.Booking;
import com.tatakai.manager.timeskip.entity.TimeSkip;
import com.tatakai.manager.timeskip.entity.TimeSkipDay;
import com.tatakai.manager.timeskip.entity.TimeSkipStatus;
import com.tatakai.manager.timeskip.exception.ActiveTimeSkipExistsException;
import com.tatakai.manager.timeskip.exception.InvalidTimeSkipException;
import com.tatakai.manager.timeskip.exception.TimeSkipClosedException;
import com.tatakai.manager.timeskip.exception.TimeSkipNotFoundException;
import com.tatakai.manager.timeskip.repository.BookingRepository;
import com.tatakai.manager.timeskip.repository.TimeSkipRepository;
import com.tatakai.manager.timeskip.service.TimeSkipService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TimeSkipService — Sprint 4 (US-09, US-10, US-11)")
class TimeSkipServiceTest {

    @Mock private TimeSkipRepository timeSkipRepository;
    @Mock private com.tatakai.manager.progression.service.TrainingService trainingService;
    @Mock private CampaignRepository campaignRepository;
    @Mock private CampaignMemberRepository memberRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private InteractionLogRepository logRepository;
    @Mock private com.tatakai.manager.timeskip.repository.TimeSkipSubmissionRepository submissionRepository;
    @Mock private com.tatakai.manager.timeskip.repository.TimeSkipActivityRepository activityRepository;

    private TimeSkipService service;

    private User master;
    private User player;
    private Campaign campaign;

    private final org.springframework.context.ApplicationEventPublisher events =
            org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class);

    @BeforeEach
    void setUp() {
        service = new TimeSkipService(timeSkipRepository, campaignRepository, memberRepository,
                bookingRepository, logRepository, trainingService,
                org.mockito.Mockito.mock(com.tatakai.manager.sheet.repository.CharacterSheetRepository.class), events, submissionRepository, activityRepository);
        master = User.builder().id(UUID.randomUUID()).name("Mestre").build();
        player = User.builder().id(UUID.randomUUID()).name("Player").build();
        campaign = Campaign.builder().id(UUID.randomUUID()).name("Aether").master(master).build();
    }

    private void mockMaster(boolean isMaster) {
        when(memberRepository.existsByCampaignIdAndUserIdAndRole(
                campaign.getId(), master.getId(), Role.MASTER)).thenReturn(isMaster);
    }

    private TimeSkip createAndCapture(CreateTimeSkipRequest req) {
        when(campaignRepository.findById(campaign.getId())).thenReturn(Optional.of(campaign));
        mockMaster(true);
        when(timeSkipRepository.existsByCampaignIdAndStatus(campaign.getId(), TimeSkipStatus.ACTIVE))
                .thenReturn(false);
        when(timeSkipRepository.save(any(TimeSkip.class))).thenAnswer(inv -> {
            TimeSkip ts = inv.getArgument(0);
            ts.setId(UUID.randomUUID());
            return ts;
        });
        service.create(campaign.getId(), master.getId(), req);
        ArgumentCaptor<TimeSkip> captor = ArgumentCaptor.forClass(TimeSkip.class);
        verify(timeSkipRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("TimeSkip comum sem pontos informados: 2 por dia (14 por semana, regra do livro)")
    void create_timeSkipMode_defaultsToTwoSlotsPerDay() {
        TimeSkip ts = createAndCapture(new CreateTimeSkipRequest("Temporada", (short) 7));
        assertThat(ts.getSlotsPerDay()).isEqualTo((short) 2);
    }

    @Test
    @DisplayName("Período Ocioso sem pontos informados: 4 por dia (dia normal)")
    void create_idlePeriod_defaultsToFourSlotsPerDay() {
        TimeSkip ts = createAndCapture(new CreateTimeSkipRequest("Dia", (short) 1,
                com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD));
        assertThat(ts.getSlotsPerDay()).isEqualTo((short) 4);
    }

    @Test
    @DisplayName("TimeSkip comum aceita pontos por dia configurados")
    void create_timeSkipMode_keepsConfiguredSlotsPerDay() {
        TimeSkip ts = createAndCapture(new CreateTimeSkipRequest("Temporada", (short) 7,
                com.tatakai.manager.timeskip.entity.TimeSkipMode.TIMESKIP, (short) 3));
        assertThat(ts.getSlotsPerDay()).isEqualTo((short) 3);
    }

    @Test
    @DisplayName("US-09: Mestre cria TimeSkip e os dias são gerados (status ACTIVE)")
    void create_byMaster_generatesDays() {
        when(campaignRepository.findById(campaign.getId())).thenReturn(Optional.of(campaign));
        mockMaster(true);
        when(timeSkipRepository.existsByCampaignIdAndStatus(campaign.getId(), TimeSkipStatus.ACTIVE))
                .thenReturn(false);
        when(timeSkipRepository.save(any(TimeSkip.class))).thenAnswer(inv -> {
            TimeSkip ts = inv.getArgument(0);
            ts.setId(UUID.randomUUID());
            return ts;
        });

        TimeSkipResponse res = service.create(campaign.getId(), master.getId(),
                new CreateTimeSkipRequest("Inverno em Velmoor", (short) 5));

        assertThat(res.name()).isEqualTo("Inverno em Velmoor");
        assertThat(res.totalDays()).isEqualTo((short) 5);
        assertThat(res.status()).isEqualTo(TimeSkipStatus.ACTIVE);

        ArgumentCaptor<TimeSkip> captor = ArgumentCaptor.forClass(TimeSkip.class);
        verify(timeSkipRepository).save(captor.capture());
        assertThat(captor.getValue().getDays()).hasSize(5);
        assertThat(captor.getValue().getDays()).extracting(TimeSkipDay::getDayNumber)
                .containsExactly((short) 1, (short) 2, (short) 3, (short) 4, (short) 5);
    }

    @Test
    @DisplayName("US-09: criar com TimeSkip já ativo é rejeitado (409)")
    void create_withActiveExisting_throwsConflict() {
        when(campaignRepository.findById(campaign.getId())).thenReturn(Optional.of(campaign));
        mockMaster(true);
        when(timeSkipRepository.existsByCampaignIdAndStatus(campaign.getId(), TimeSkipStatus.ACTIVE))
                .thenReturn(true);

        assertThatThrownBy(() -> service.create(campaign.getId(), master.getId(),
                new CreateTimeSkipRequest("Outro", (short) 3)))
                .isInstanceOf(ActiveTimeSkipExistsException.class);

        verify(timeSkipRepository, never()).save(any());
    }

    @Test
    @DisplayName("US-09: jogador não pode criar TimeSkip — AccessDenied")
    void create_byNonMaster_throwsAccessDenied() {
        when(campaignRepository.findById(campaign.getId())).thenReturn(Optional.of(campaign));
        when(memberRepository.existsByCampaignIdAndUserIdAndRole(
                campaign.getId(), player.getId(), Role.MASTER)).thenReturn(false);

        assertThatThrownBy(() -> service.create(campaign.getId(), player.getId(),
                new CreateTimeSkipRequest("X", (short) 3)))
                .isInstanceOf(AccessDeniedException.class);

        verify(timeSkipRepository, never()).save(any());
    }

    @Test
    @DisplayName("US-10: Mestre encerra TimeSkip ativo (status CLOSED + closedAt)")
    void close_byMaster_setsClosed() {
        TimeSkip ts = TimeSkip.builder()
                .id(UUID.randomUUID()).campaign(campaign).name("Inverno")
                .totalDays((short) 5).status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);
        when(timeSkipRepository.save(any(TimeSkip.class))).thenAnswer(inv -> inv.getArgument(0));

        TimeSkipResponse res = service.close(ts.getId(), master.getId());

        assertThat(res.status()).isEqualTo(TimeSkipStatus.CLOSED);
        assertThat(res.closedAt()).isNotNull();
        assertThat(ts.getStatus()).isEqualTo(TimeSkipStatus.CLOSED);
    }

    @Test
    @DisplayName("US-10: encerrar TimeSkip já encerrado é rejeitado")
    void close_alreadyClosed_throws() {
        TimeSkip ts = TimeSkip.builder()
                .id(UUID.randomUUID()).campaign(campaign).name("Inverno")
                .totalDays((short) 5).status(TimeSkipStatus.CLOSED).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);

        assertThatThrownBy(() -> service.close(ts.getId(), master.getId()))
                .isInstanceOf(TimeSkipClosedException.class);

        verify(timeSkipRepository, never()).save(any());
    }

    @Test
    @DisplayName("US-10: jogador não pode encerrar TimeSkip — AccessDenied")
    void close_byNonMaster_throwsAccessDenied() {
        TimeSkip ts = TimeSkip.builder()
                .id(UUID.randomUUID()).campaign(campaign).name("Inverno")
                .totalDays((short) 5).status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        when(memberRepository.existsByCampaignIdAndUserIdAndRole(
                campaign.getId(), player.getId(), Role.MASTER)).thenReturn(false);

        assertThatThrownBy(() -> service.close(ts.getId(), player.getId()))
                .isInstanceOf(AccessDeniedException.class);

        verify(timeSkipRepository, never()).save(any());
    }

    @Test
    @DisplayName("Exclusão: Mestre apaga TimeSkip removendo agendamentos e logs vinculados")
    void delete_byMaster_removesBookingsLogsAndTimeSkip() {
        TimeSkip ts = TimeSkip.builder()
                .id(UUID.randomUUID()).campaign(campaign).name("Engano")
                .totalDays((short) 5).status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);
        List<Booking> bookings = List.of(
                Booking.builder().id(UUID.randomUUID()).build(),
                Booking.builder().id(UUID.randomUUID()).build());
        when(bookingRepository.findByTimeSkipDay_TimeSkipId(ts.getId())).thenReturn(bookings);

        service.delete(ts.getId(), master.getId());

        verify(logRepository).deleteByBookingIn(bookings);
        verify(bookingRepository).deleteAll(bookings);
        verify(timeSkipRepository).delete(ts);
    }

    @Test
    @DisplayName("Exclusão: apaga as atividades customizadas antes do TimeSkip (FK sem cascade)")
    void delete_withCustomActivities_removesActivitiesBeforeTimeSkip() {
        TimeSkip ts = TimeSkip.builder()
                .id(UUID.randomUUID()).campaign(campaign).name("Com atividade")
                .totalDays((short) 3).status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);
        when(bookingRepository.findByTimeSkipDay_TimeSkipId(ts.getId())).thenReturn(List.of());
        List<com.tatakai.manager.timeskip.entity.TimeSkipActivity> acts = List.of(
                com.tatakai.manager.timeskip.entity.TimeSkipActivity.builder().id(UUID.randomUUID()).name("Festival").build());
        when(activityRepository.findByTimeSkipIdOrderByCreatedAt(ts.getId())).thenReturn(acts);

        service.delete(ts.getId(), master.getId());

        org.mockito.InOrder order = inOrder(activityRepository, timeSkipRepository);
        order.verify(activityRepository).deleteAll(acts);
        order.verify(timeSkipRepository).delete(ts);
    }

    @Test
    @DisplayName("TimeSkip Especial: Período Ocioso com vários dias gera N dias de 4 slots")
    void create_idlePeriod_multipleDays_generatesNDaysWithFourSlots() {
        TimeSkip ts = createAndCapture(new CreateTimeSkipRequest("Especial", (short) 5,
                com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD));
        assertThat(ts.getDays()).hasSize(5);
        assertThat(ts.getSlotsPerDay()).isEqualTo((short) 4);
        assertThat(ts.getMode()).isEqualTo(com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD);
    }

    @Test
    @DisplayName("Exclusão: sem agendamentos, apaga só o TimeSkip")
    void delete_noBookings_removesOnlyTimeSkip() {
        TimeSkip ts = TimeSkip.builder()
                .id(UUID.randomUUID()).campaign(campaign).name("Vazio")
                .totalDays((short) 3).status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);
        when(bookingRepository.findByTimeSkipDay_TimeSkipId(ts.getId())).thenReturn(List.of());

        service.delete(ts.getId(), master.getId());

        verify(logRepository, never()).deleteByBookingIn(any());
        verify(bookingRepository, never()).deleteAll(any());
        verify(timeSkipRepository).delete(ts);
    }

    @Test
    @DisplayName("Exclusão: jogador não pode apagar TimeSkip — AccessDenied")
    void delete_byNonMaster_throwsAccessDenied() {
        TimeSkip ts = TimeSkip.builder()
                .id(UUID.randomUUID()).campaign(campaign).name("Alvo")
                .totalDays((short) 5).status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        when(memberRepository.existsByCampaignIdAndUserIdAndRole(
                campaign.getId(), player.getId(), Role.MASTER)).thenReturn(false);

        assertThatThrownBy(() -> service.delete(ts.getId(), player.getId()))
                .isInstanceOf(AccessDeniedException.class);

        verify(timeSkipRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Exclusão: TimeSkip inexistente — TimeSkipNotFound")
    void delete_notFound_throws() {
        UUID missing = UUID.randomUUID();
        when(timeSkipRepository.findById(missing)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(missing, master.getId()))
                .isInstanceOf(TimeSkipNotFoundException.class);

        verify(timeSkipRepository, never()).delete(any());
    }

    @Test
    @DisplayName("US-11: membro consulta histórico de TimeSkips da campanha")
    void listForCampaign_returnsHistory() {
        TimeSkip ativo = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign)
                .name("Atual").totalDays((short) 5).status(TimeSkipStatus.ACTIVE).build();
        TimeSkip antigo = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign)
                .name("Passado").totalDays((short) 3).status(TimeSkipStatus.CLOSED).build();

        when(memberRepository.existsByCampaignIdAndUserId(campaign.getId(), player.getId()))
                .thenReturn(true);
        when(timeSkipRepository.findByCampaignIdOrderByCreatedAtDesc(campaign.getId()))
                .thenReturn(List.of(ativo, antigo));

        List<TimeSkipResponse> result = service.listForCampaign(campaign.getId(), player.getId());

        assertThat(result).hasSize(2);
        assertThat(result).extracting(TimeSkipResponse::name)
                .containsExactly("Atual", "Passado");
    }

    @Test
    @DisplayName("US-11: não-membro não consulta TimeSkips da campanha")
    void listForCampaign_byNonMember_throwsAccessDenied() {
        when(memberRepository.existsByCampaignIdAndUserId(campaign.getId(), player.getId()))
                .thenReturn(false);

        assertThatThrownBy(() -> service.listForCampaign(campaign.getId(), player.getId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Tempo de jogo: Mestre avança manualmente o dia atual da campanha")
    void setCurrentDay_byMaster_updates() {
        TimeSkip ts = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign)
                .name("Inverno").totalDays((short) 7).currentDay((short) 1)
                .status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);
        when(timeSkipRepository.save(any(TimeSkip.class))).thenAnswer(inv -> inv.getArgument(0));

        TimeSkipResponse res = service.setCurrentDay(ts.getId(), master.getId(), (short) 4);

        assertThat(res.currentDay()).isEqualTo((short) 4);
        assertThat(ts.getCurrentDay()).isEqualTo((short) 4);
        // §37: os outros clientes da campanha recebem o aviso em tempo real
        verify(events).publishEvent(new com.tatakai.manager.campaign.dto.response.CampaignUpdateMessage(campaign.getId(), "TIMESKIP", ts.getId()));
    }

    @Test
    @DisplayName("§51.2: em TIMESKIP avançar o dia não processa treino/desgaste")
    void setCurrentDay_timeSkipMode_doesNotProcess() {
        TimeSkip ts = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign)
                .name("Inverno").totalDays((short) 7).currentDay((short) 1)
                .mode(com.tatakai.manager.timeskip.entity.TimeSkipMode.TIMESKIP)
                .status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);
        when(timeSkipRepository.save(any(TimeSkip.class))).thenAnswer(inv -> inv.getArgument(0));

        service.setCurrentDay(ts.getId(), master.getId(), (short) 4);

        verify(trainingService, never()).processUpTo(any(), anyShort());
    }

    @Test
    @DisplayName("§51.2: encerrar TIMESKIP consolida todos os dias de uma vez")
    void close_timeSkipMode_processesWholeRange() {
        TimeSkip ts = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign).name("Inverno")
                .totalDays((short) 5).currentDay((short) 3)
                .mode(com.tatakai.manager.timeskip.entity.TimeSkipMode.TIMESKIP)
                .status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);
        when(timeSkipRepository.save(any(TimeSkip.class))).thenAnswer(inv -> inv.getArgument(0));

        service.close(ts.getId(), master.getId());

        assertThat(ts.getProcessedDay()).isEqualTo((short) 0);
        verify(trainingService).processUpTo(ts, (short) 6);
    }

    @Test
    @DisplayName("Tempo de jogo: jogador não pode avançar o dia — AccessDenied")
    void setCurrentDay_byNonMaster_throwsAccessDenied() {
        TimeSkip ts = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign)
                .name("Inverno").totalDays((short) 7).status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        when(memberRepository.existsByCampaignIdAndUserIdAndRole(
                campaign.getId(), player.getId(), Role.MASTER)).thenReturn(false);

        assertThatThrownBy(() -> service.setCurrentDay(ts.getId(), player.getId(), (short) 3))
                .isInstanceOf(AccessDeniedException.class);

        verify(timeSkipRepository, never()).save(any());
    }

    @Test
    @DisplayName("Tempo de jogo: dia fora do intervalo (1..totalDays) é rejeitado (400)")
    void setCurrentDay_outOfRange_throws() {
        TimeSkip ts = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign)
                .name("Inverno").totalDays((short) 7).status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);

        assertThatThrownBy(() -> service.setCurrentDay(ts.getId(), master.getId(), (short) 8))
                .isInstanceOf(InvalidTimeSkipException.class);

        verify(timeSkipRepository, never()).save(any());
    }

    @Test
    @DisplayName("Tempo de jogo: não se avança o dia de um TimeSkip encerrado")
    void setCurrentDay_onClosed_throws() {
        TimeSkip ts = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign)
                .name("Velho").totalDays((short) 7).status(TimeSkipStatus.CLOSED).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);

        assertThatThrownBy(() -> service.setCurrentDay(ts.getId(), master.getId(), (short) 3))
                .isInstanceOf(TimeSkipClosedException.class);

        verify(timeSkipRepository, never()).save(any());
    }

    @Test
    @DisplayName("Envio: encerrar TIMESKIP com envio PENDING é recusado (SubmissionPending)")
    void close_timeSkipMode_withPendingSubmission_throws() {
        TimeSkip ts = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign).name("Inverno")
                .totalDays((short) 5).mode(com.tatakai.manager.timeskip.entity.TimeSkipMode.TIMESKIP)
                .status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);
        when(submissionRepository.findByTimeSkipIdInAndStatus(
                List.of(ts.getId()), com.tatakai.manager.timeskip.entity.SubmissionStatus.PENDING))
                .thenReturn(List.of(com.tatakai.manager.timeskip.entity.TimeSkipSubmission.builder()
                        .timeSkipId(ts.getId()).userId(player.getId()).build()));

        assertThatThrownBy(() -> service.close(ts.getId(), master.getId()))
                .isInstanceOf(com.tatakai.manager.timeskip.exception.SubmissionPendingException.class);

        verify(trainingService, never()).processUpTo(any(), anyShort());
        assertThat(ts.getStatus()).isEqualTo(TimeSkipStatus.ACTIVE);
    }

    @Test
    @DisplayName("Envio: em IDLE_PERIOD, envios não bloqueiam o encerramento")
    void close_idlePeriod_ignoresSubmissions() {
        TimeSkip ts = TimeSkip.builder().id(UUID.randomUUID()).campaign(campaign).name("Inverno")
                .totalDays((short) 5).mode(com.tatakai.manager.timeskip.entity.TimeSkipMode.IDLE_PERIOD)
                .status(TimeSkipStatus.ACTIVE).build();
        when(timeSkipRepository.findById(ts.getId())).thenReturn(Optional.of(ts));
        mockMaster(true);
        when(timeSkipRepository.save(any(TimeSkip.class))).thenAnswer(inv -> inv.getArgument(0));

        service.close(ts.getId(), master.getId());

        assertThat(ts.getStatus()).isEqualTo(TimeSkipStatus.CLOSED);
        verify(submissionRepository, never()).findByTimeSkipIdInAndStatus(any(), any());
    }
}
