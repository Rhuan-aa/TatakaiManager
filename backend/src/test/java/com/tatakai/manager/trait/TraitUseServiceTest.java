package com.tatakai.manager.trait;

import com.tatakai.manager.campaign.entity.Campaign;
import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.auth.entity.User;
import com.tatakai.manager.progression.repository.RivalRepository;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.exception.InvalidCharacterSheetException;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.sheet.service.CharacterSheetService;
import com.tatakai.manager.sheet.service.SheetActivityLogService;
import com.tatakai.manager.trait.dto.TraitUseRequest;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.service.TraitUseService;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.tatakai.manager.trait.FakeTraits.registry;
import static com.tatakai.manager.trait.FakeTraits.sheet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TraitUseServiceTest {

    private final UUID owner = UUID.randomUUID(), gm = UUID.randomUUID(), other = UUID.randomUUID();
    private final CharacterSheetRepository sheets = mock(CharacterSheetRepository.class);
    private final CampaignMemberRepository members = mock(CampaignMemberRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CharacterSheet s = sheet("T");

    private TraitUseService service() {
        var traits = registry(new FakeTraits.Fake() {
            public String key() { return "T"; }
            public List<TraitAction> actions(ActionCtx c) {
                return List.of(TraitAction.button("USAR", "Usar").outOfCombat(),
                        TraitAction.button("MESTRE", "Mestre").outOfCombat().forMaster(),
                        TraitAction.button("LUTA", "Luta"),
                        TraitAction.button("EFEITO", "Efeito de luta").outOfCombat());
            }
            public void use(String id, UseCtx c) {
                if (id.equals("EFEITO")) c.port().willTest(null, 10, "x");
                c.sheet().add("N", 1);
                c.port().adjustLimiter("STR", 5);
            }
        });
        Campaign campaign = Campaign.builder().id(UUID.randomUUID()).build();
        CampaignMember mine = member(campaign, owner, Role.PLAYER);
        s.setId(UUID.randomUUID());
        s.setCampaignMember(mine);
        s.getTraits().get(0).setId(UUID.randomUUID());
        when(sheets.findById(s.getId())).thenReturn(Optional.of(s));
        when(sheets.save(s)).thenReturn(s);
        for (CampaignMember m : List.of(mine, member(campaign, gm, Role.MASTER), member(campaign, other, Role.PLAYER))) {
            when(members.findByCampaignIdAndUserId(campaign.getId(), m.getUser().getId())).thenReturn(Optional.of(m));
        }
        return new TraitUseService(sheets, members, traits, mock(SheetActivityLogService.class), events,
                mock(RivalRepository.class), mock(CharacterSheetService.class),
                mock(com.tatakai.manager.roll.service.RollService.class));
    }

    private static CampaignMember member(Campaign c, UUID user, Role role) {
        return CampaignMember.builder().campaign(c).user(User.builder().id(user).name("U").build()).role(role).build();
    }

    private void use(TraitUseService service, UUID user, String action) {
        service.use(s.getId(), s.getTraits().get(0).getId(), new TraitUseRequest(action, null, null), user);
    }

    @Test
    void usoForaDeCombateDonoOuMestre() {
        var service = service();
        use(service, owner, "USAR");
        var first = s.getTraits().get(0).getState();
        use(service, gm, "USAR");
        assertThat(s.getTraits().get(0).getState()).isNotSameAs(first).containsValue(2);
        assertThat(s.getLimiterAdjustments()).containsEntry("STR", 10);
        verify(events, times(2)).publishEvent(any(Object.class));
        assertThatThrownBy(() -> use(service, other, "USAR")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void masterOnlyJogador403() {
        var service = service();
        assertThatThrownBy(() -> use(service, owner, "MESTRE")).isInstanceOf(AccessDeniedException.class);
        use(service, gm, "MESTRE");
    }

    @Test
    void acaoDeCombateForaDeCombate400() {
        var service = service();
        assertThatThrownBy(() -> use(service, owner, "LUTA")).isInstanceOf(InvalidCharacterSheetException.class);
    }

    @Test
    void efeitoDeCombateForaDeCombate400() {
        var service = service();
        assertThatThrownBy(() -> use(service, owner, "EFEITO")).isInstanceOf(InvalidCharacterSheetException.class);
    }
}
