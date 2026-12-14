package com.tatakai.manager.trait.plugins.legendary;

import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.service.rules.SheetRules;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class GenioPerfeitoTrait extends BaseTrait {
    public GenioPerfeitoTrait() {
        super("GENIO_PERFEITO", Coverage.PARTIAL, "Caderno 3 + mod. INT e 2 Forjas. O resto com o Mestre.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        Integer intl = SheetRules.mod(s.getAttribute(Attribute.INT));
        m.notebookSlotsBonus(intl == null ? 0 : Math.max(0, intl)).forgeSlots(2);
    }

    /** A Forja concluída por um Gênio não nasce em Esboço. */
    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.TRAINING_GAIN && "FORGE_DONE".equals(c.detail())) c.amount(1);
    }
}
