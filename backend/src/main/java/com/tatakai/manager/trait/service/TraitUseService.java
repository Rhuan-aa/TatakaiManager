package com.tatakai.manager.trait.service;

import com.tatakai.manager.campaign.entity.CampaignMember;
import com.tatakai.manager.campaign.entity.Role;
import com.tatakai.manager.campaign.repository.CampaignMemberRepository;
import com.tatakai.manager.progression.entity.Rival;
import com.tatakai.manager.progression.repository.RivalRepository;
import com.tatakai.manager.shared.exception.AccessDeniedException;
import com.tatakai.manager.sheet.dto.response.CharacterSheetResponse;
import com.tatakai.manager.sheet.entity.ActivityCategory;
import com.tatakai.manager.sheet.entity.ActorRole;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.sheet.exception.CharacterSheetNotFoundException;
import com.tatakai.manager.sheet.exception.InvalidCharacterSheetException;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.sheet.service.CharacterSheetService;
import com.tatakai.manager.sheet.service.SheetActivityLogService;
import com.tatakai.manager.sheet.service.SheetTraitPort;
import com.tatakai.manager.sheet.dto.response.SheetUpdateMessage;
import com.tatakai.manager.trait.dto.TraitUseRequest;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Actor;
import com.tatakai.manager.trait.plugin.TraitAction;

import com.tatakai.manager.roll.service.RollService;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

/** Botões de traço usados fora de combate, na ficha. */
@Service
public class TraitUseService {

    private final CharacterSheetRepository sheets;
    private final CampaignMemberRepository members;
    private final TraitRegistry traits;
    private final SheetActivityLogService activityLog;
    private final ApplicationEventPublisher events;
    private final RivalRepository rivals;
    private final CharacterSheetService sheetService;
    private final RollService rolls;

    public TraitUseService(CharacterSheetRepository sheets, CampaignMemberRepository members, TraitRegistry traits,
                           SheetActivityLogService activityLog, ApplicationEventPublisher events,
                           RivalRepository rivals, CharacterSheetService sheetService, RollService rolls) {
        this.rolls = rolls;
        this.sheets = sheets;
        this.members = members;
        this.traits = traits;
        this.activityLog = activityLog;
        this.events = events;
        this.rivals = rivals;
        this.sheetService = sheetService;
    }

    @Transactional
    public CharacterSheetResponse use(UUID sheetId, UUID characterTraitId, TraitUseRequest req, UUID userId) {
        CharacterSheet s = sheets.findById(sheetId).orElseThrow(CharacterSheetNotFoundException::new);
        CampaignMember member = null;
        boolean master;
        if (s.isNpcSheet()) {
            if (!userId.equals(s.getNpcOwnerId())) throw new CharacterSheetNotFoundException();
            master = true;
        } else {
            member = members.findByCampaignIdAndUserId(s.getCampaignMember().getCampaign().getId(), userId)
                    .orElseThrow(() -> new AccessDeniedException("Você não pertence a esta campanha"));
            master = member.getRole() == Role.MASTER;
            if (!master && !s.getCampaignMember().getUser().getId().equals(userId)) {
                throw new AccessDeniedException("Apenas o dono da ficha ou o Mestre usa os traços");
            }
        }
        CharacterTrait trait = s.getTraits().stream().filter(t -> characterTraitId.equals(t.getId())).findFirst()
                .orElseThrow(() -> new InvalidCharacterSheetException("Traço não encontrado na ficha"));

        Actor self = new Actor(null, s, Set.of());
        TraitAction offered = traits.action(ActionCtx.of(self, false, true, 0), trait.getTraitKey(), req.action())
                .orElseThrow(() -> new InvalidCharacterSheetException("Ação de traço indisponível")).getValue();
        if (offered.masterOnly() && !master) throw new AccessDeniedException("Apenas o Mestre usa esta ação");
        ActorRole role = master ? ActorRole.MASTER : ActorRole.PLAYER;
        SheetTraitPort port = new SheetTraitPort(s) {
            @Override
            public int roll(String expr, String label) {
                return rolls.rollInternal(s, expr, label, userId, role).getTotal();
            }
            @Override
            public void rivalRead(UUID rivalId, int delta) {
                Rival r = rivals.findById(rivalId).filter(x -> x.getSheet().getId().equals(s.getId()))
                        .orElseThrow(() -> new IllegalArgumentException("Rival não encontrado"));
                r.setReadBonus(Math.max(0, Math.min(Rival.MAX_READ, r.getReadBonus() + delta)));
                rivals.save(r);
            }
        };
        try {
            traits.use(ActionCtx.of(self, false, master, 0), trait.getTraitKey(), req.action(), null, req.option(),
                    req.quantity() == null ? 0 : req.quantity(), port);
        } catch (IllegalArgumentException | IllegalStateException x) {
            throw new InvalidCharacterSheetException(x.getMessage());
        }
        CharacterSheet saved = sheets.save(s);
        activityLog.record(saved, userId, role, ActivityCategory.RESOURCE,
                "TRAIT_USE", trait.getName(), null, offered.label(), null, req.option());
        if (member != null) {
            events.publishEvent(new SheetUpdateMessage(SheetUpdateMessage.SheetEvent.SHEET_UPDATED,
                    member.getCampaign().getId(), saved.getId(), ActivityCategory.RESOURCE, "TRAIT_USE",
                    member.getUser().getName()));
        }
        return sheetService.toResponseFor(saved, userId);
    }
}
