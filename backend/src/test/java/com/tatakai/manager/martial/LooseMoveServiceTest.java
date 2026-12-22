package com.tatakai.manager.martial;

import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.catalog.entity.ArtTechnique;
import com.tatakai.manager.catalog.entity.AssemblyItem;
import com.tatakai.manager.catalog.entity.AssemblyItemKind;
import com.tatakai.manager.catalog.entity.AssemblyVariation;
import com.tatakai.manager.catalog.entity.Graduation;
import com.tatakai.manager.catalog.entity.MoveKind;
import com.tatakai.manager.catalog.entity.TechniqueCore;
import com.tatakai.manager.martial.dto.request.LooseMoveRequest;
import com.tatakai.manager.martial.entity.LooseMove;
import com.tatakai.manager.martial.repository.LooseMoveRepository;
import com.tatakai.manager.martial.service.LooseMoveService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LooseMoveServiceTest {

    @Mock LooseMoveRepository repository;
    @Mock CampaignMemberRepository memberRepository;
    @InjectMocks LooseMoveService service;

    @Test
    @DisplayName("Mestre cadastra avulsa acima do teto de Complexidade da graduação")
    void masterIgnoresCeiling() {
        UUID cid = UUID.randomUUID(), uid = UUID.randomUUID();
        when(memberRepository.findByCampaignIdAndUserId(cid, uid))
                .thenReturn(Optional.of(CampaignMember.builder().role(Role.MASTER).build()));
        when(repository.save(any(LooseMove.class))).thenAnswer(i -> i.getArgument(0));
        AssemblyItem big = new AssemblyItem("Dado Maior", "Dado Maior ×8", 8, 20, AssemblyItemKind.MODULE, false, false, null);
        ArtTechnique t = new ArtTechnique();
        t.setGraduation(Graduation.BEGINNER); // teto Criada Iniciante = 6; a montagem custa 20
        t.setVariations(List.of(new AssemblyVariation(null, TechniqueCore.STRIKE, List.of(big))));

        var res = service.create(cid, new LooseMoveRequest(MoveKind.TECHNIQUE, "Forte", false, t, null, null), uid);

        assertThat(res.complexity()).isEqualTo(20);
    }
}
