package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ResistenciaCorporalTrait extends BaseTrait {
    public ResistenciaCorporalTrait() {
        super("RESISTENCIA_CORPORAL", Coverage.AUTO, "Faixas de Desgaste Físico começam 1 ponto depois.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.physicalBandShift(1);
    }
}
