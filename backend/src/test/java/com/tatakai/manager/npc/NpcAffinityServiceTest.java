package com.tatakai.manager.npc;

import com.tatakai.manager.auth.entity.User;
import com.tatakai.manager.campaign.entity.Campaign;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.npc.dto.response.AffinityListResponse;
import com.tatakai.manager.npc.entity.CampaignNpc;
import com.tatakai.manager.npc.entity.NpcAffinity;
import com.tatakai.manager.npc.repository.CampaignNpcRepository;
import com.tatakai.manager.npc.repository.NpcAffinityRepository;
import com.tatakai.manager.npc.service.NpcAffinityService;
import com.tatakai.manager.shared.exception.AccessDeniedException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("NpcAffinityService — barra de afinidade 0–10 por jogador e NPC")
class NpcAffinityServiceTest {

    @Mock private NpcAffinityRepository affinityRepository;
    @Mock private CampaignNpcRepository campaignNpcRepository;
    @Mock private CampaignMemberRepository memberRepository;

    private NpcAffinityService service;
    private final List<NpcAffinity> rows = new ArrayList<>();
    private Campaign campaign;
    private User master, ana, bia;
    private final UUID npcId = UUID.randomUUID();
    private CampaignNpc assoc;

    private User member(String name, Role role) {
        User u = User.builder().id(UUID.randomUUID()).name(name).build();
        lenient().when(memberRepository.findByCampaignIdAndUserId(campaign.getId(), u.getId())).thenReturn(Optional.of(
                CampaignMember.builder().campaign(campaign).user(u).role(role).build()));
        return u;
    }

    @BeforeEach
    void setUp() {
        service = new NpcAffinityService(affinityRepository, campaignNpcRepository, memberRepository);
        campaign = Campaign.builder().id(UUID.randomUUID()).build();
        master = member("Mestre", Role.MASTER);
        ana = member("Ana", Role.PLAYER);
        bia = member("Bia", Role.PLAYER);
        assoc = CampaignNpc.builder().campaign(campaign).npcId(npcId).visible(true).build();
        lenient().when(campaignNpcRepository.findByCampaignIdAndNpcId(campaign.getId(), npcId)).thenReturn(Optional.of(assoc));
        lenient().when(campaignNpcRepository.findByCampaignId(campaign.getId())).thenReturn(List.of(assoc));
        lenient().when(affinityRepository.findByCampaignId(campaign.getId())).thenAnswer(i -> List.copyOf(rows));
        lenient().when(affinityRepository.findByCampaignIdAndUserIdAndNpcId(any(), any(), any())).thenAnswer(i ->
                rows.stream().filter(r -> r.getUserId().equals(i.getArgument(1)) && r.getNpcId().equals(i.getArgument(2))).findFirst());
        lenient().when(affinityRepository.save(any())).thenAnswer(i -> {
            NpcAffinity a = i.getArgument(0);
            if (!rows.contains(a)) rows.add(a);
            return a;
        });
    }

    @Test
    @DisplayName("Mestre define o nível 0–10; fora da faixa ou jogador comum dá erro")
    void setLevel() {
        service.setLevel(campaign.getId(), npcId, ana.getId(), 7, master.getId());
        service.setLevel(campaign.getId(), npcId, ana.getId(), 9, master.getId());
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getLevel()).isEqualTo(9);

        assertThatThrownBy(() -> service.setLevel(campaign.getId(), npcId, ana.getId(), 11, master.getId()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.setLevel(campaign.getId(), npcId, ana.getId(), 5, ana.getId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Mestre vê todas as linhas; jogador só a própria e só com a barra liberada no NPC")
    void listVisibility() {
        service.setLevel(campaign.getId(), npcId, ana.getId(), 4, master.getId());
        service.setLevel(campaign.getId(), npcId, bia.getId(), 8, master.getId());

        AffinityListResponse m = service.list(campaign.getId(), master.getId());
        assertThat(m.rows()).hasSize(2);

        assertThat(service.list(campaign.getId(), ana.getId()).rows()).isEmpty(); // barra oculta (padrão)

        service.setVisible(campaign.getId(), npcId, true, master.getId());
        AffinityListResponse a = service.list(campaign.getId(), ana.getId());
        assertThat(a.rows()).hasSize(1);
        assertThat(a.rows().get(0).level()).isEqualTo(4);
        assertThat(a.visibleNpcIds()).containsExactly(npcId);

        assoc.setVisible(false); // NPC oculto some também da barra do jogador
        assertThat(service.list(campaign.getId(), ana.getId()).rows()).isEmpty();
    }
}
