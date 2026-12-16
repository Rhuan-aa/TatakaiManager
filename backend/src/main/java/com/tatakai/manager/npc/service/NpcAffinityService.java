package com.tatakai.manager.npc.service;

import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.exception.MemberNotFoundException;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.npc.dto.response.AffinityListResponse;
import com.tatakai.manager.npc.entity.CampaignNpc;
import com.tatakai.manager.npc.entity.NpcAffinity;
import com.tatakai.manager.npc.exception.NpcNotFoundException;
import com.tatakai.manager.npc.repository.CampaignNpcRepository;
import com.tatakai.manager.npc.repository.NpcAffinityRepository;
import com.tatakai.manager.shared.exception.AccessDeniedException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Barra de afinidade 0–10 por jogador e NPC (item 1.1). Só o Mestre altera; o jogador vê a própria se o Mestre liberar. */
@Service
public class NpcAffinityService {

    private final NpcAffinityRepository affinityRepository;
    private final CampaignNpcRepository campaignNpcRepository;
    private final CampaignMemberRepository memberRepository;

    public NpcAffinityService(NpcAffinityRepository affinityRepository, CampaignNpcRepository campaignNpcRepository,
                              CampaignMemberRepository memberRepository) {
        this.affinityRepository = affinityRepository;
        this.campaignNpcRepository = campaignNpcRepository;
        this.memberRepository = memberRepository;
    }

    @Transactional(readOnly = true)
    public AffinityListResponse list(UUID campaignId, UUID requesterId) {
        Role role = member(campaignId, requesterId).getRole();
        List<CampaignNpc> npcs = campaignNpcRepository.findByCampaignId(campaignId);
        boolean master = role == Role.MASTER;
        List<UUID> shown = npcs.stream().filter(n -> n.isAffinityVisible() && (master || n.isVisible()))
                .map(CampaignNpc::getNpcId).toList();
        List<AffinityListResponse.Row> rows = affinityRepository.findByCampaignId(campaignId).stream()
                .filter(a -> master || (a.getUserId().equals(requesterId) && shown.contains(a.getNpcId())))
                .map(a -> new AffinityListResponse.Row(a.getNpcId(), a.getUserId(), nameOf(campaignId, a.getUserId()), a.getLevel()))
                .toList();
        return new AffinityListResponse(rows, shown);
    }

    @Transactional
    public AffinityListResponse setLevel(UUID campaignId, UUID npcId, UUID userId, int level, UUID requesterId) {
        requireMaster(campaignId, requesterId);
        if (level < 0 || level > NpcAffinity.MAX) throw new IllegalArgumentException("A afinidade vai de 0 a 10");
        campaignNpcRepository.findByCampaignIdAndNpcId(campaignId, npcId).orElseThrow(NpcNotFoundException::new);
        if (member(campaignId, userId).getRole() != Role.PLAYER) throw new MemberNotFoundException();
        NpcAffinity a = affinityRepository.findByCampaignIdAndUserIdAndNpcId(campaignId, userId, npcId)
                .orElseGet(() -> NpcAffinity.builder().campaignId(campaignId).userId(userId).npcId(npcId).build());
        a.setLevel(level);
        affinityRepository.save(a);
        return list(campaignId, requesterId);
    }

    @Transactional
    public AffinityListResponse setVisible(UUID campaignId, UUID npcId, boolean visible, UUID requesterId) {
        requireMaster(campaignId, requesterId);
        CampaignNpc assoc = campaignNpcRepository.findByCampaignIdAndNpcId(campaignId, npcId).orElseThrow(NpcNotFoundException::new);
        assoc.setAffinityVisible(visible);
        campaignNpcRepository.save(assoc);
        return list(campaignId, requesterId);
    }

    private CampaignMember member(UUID campaignId, UUID userId) {
        return memberRepository.findByCampaignIdAndUserId(campaignId, userId)
                .orElseThrow(() -> new AccessDeniedException("Você não pertence a esta campanha"));
    }

    private void requireMaster(UUID campaignId, UUID userId) {
        if (member(campaignId, userId).getRole() != Role.MASTER) throw new AccessDeniedException("Apenas o Mestre pode alterar a afinidade");
    }

    private String nameOf(UUID campaignId, UUID userId) {
        return memberRepository.findByCampaignIdAndUserId(campaignId, userId).map(m -> m.getUser().getName()).orElse("?");
    }
}
