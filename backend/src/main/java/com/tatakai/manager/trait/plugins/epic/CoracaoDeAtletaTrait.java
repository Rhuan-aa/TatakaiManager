package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.combat.service.rules.CombatRules;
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
public class CoracaoDeAtletaTrait extends BaseTrait {

    public CoracaoDeAtletaTrait() {
        super("CORACAO_DE_ATLETA", Coverage.AUTO,
                "SP pode ficar negativo até −(SP máx/4 + mod CON); no limite cai. Respiração entre Golpes.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        Integer con = SheetRules.mod(s.getCon());
        m.spFloor(Math.max(0, s.getSpMax() / 4 + (con == null ? 0 : con)));
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev != TraitEvent.COMBAT_END) return;
        int debt = -c.self().sheet().getCurrentSp();
        if (debt <= 0) return;
        if (debt >= 5) c.port().physicalFatigue(debt / 5);
        c.port().sp(c.self(), debt);
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        return List.of(TraitAction.button("RESPIRACAO", "Respiração entre Golpes").cost(2, 0).uses(1, TraitAction.Per.TURN));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        c.port().sp(c.self(), Math.max(1, CombatRules.breatheRecovery(c.self().sheet().getCon()) / 2));
    }
}
