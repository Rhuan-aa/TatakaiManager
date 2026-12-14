package com.tatakai.manager.trait.plugins.legendary;

import com.tatakai.manager.combat.service.rules.VitalRules;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.service.rules.SheetRules;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class RegeneracaoSobreHumanaTrait extends BaseTrait {

    public RegeneracaoSobreHumanaTrait() {
        super("REGENERACAO_SOBRE_HUMANA", Coverage.PARTIAL,
                "Repouso recupera todo o HP; no turno, regenera HP e fecha Ferida por 3 SP (pode suspender).");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.restFullHp(true);
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev != TraitEvent.TURN_START || c.combat().get("SUSPENSA") > 0) return;
        CharacterSheet s = c.self().sheet();
        if (s.getCurrentHp() >= s.getHpMax() || s.getCurrentSp() < 3) return;
        String die = switch (VitalRules.tier(c.self().adrenaline())) {
            case APEX -> "1d8";
            case FLOW -> "1d6";
            default -> "1d4";
        };
        Integer con = SheetRules.mod(s.getCon());
        c.port().hp(c.self(), Math.max(1, c.port().roll(die, "Regeneração") + (con == null ? 0 : con)));
        c.port().sp(c.self(), -3);
        c.port().closeWound(c.self());
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        return List.of(TraitAction.button("SUSPENDER",
                c.combat().get("SUSPENSA") > 0 ? "Retomar regeneração" : "Suspender regeneração"));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        c.combat().put("SUSPENSA", c.combat().get("SUSPENSA") > 0 ? 0 : 1);
    }
}
