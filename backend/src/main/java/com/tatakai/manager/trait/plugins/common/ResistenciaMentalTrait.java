package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ResistenciaMentalTrait extends BaseTrait {
    public ResistenciaMentalTrait() {
        super("RESISTENCIA_MENTAL", Coverage.AUTO, "Faixas de Desgaste Mental começam 1 ponto depois.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.mentalBandShift(1);
    }
}
