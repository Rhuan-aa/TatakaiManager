package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class AltaEstaminaTrait extends BaseTrait {
    public AltaEstaminaTrait() {
        super("ALTA_ESTAMINA", Coverage.AUTO, "Respirar recupera +2 SP.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.breatheBonusSp(2);
    }
}
