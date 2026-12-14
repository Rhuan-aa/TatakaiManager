package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ForcaAnormalTrait extends BaseTrait {
    public ForcaAnormalTrait() {
        super("FORCA_ANORMAL", Coverage.AUTO, "Carga em dobro e ignora a propriedade Pesada.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.carryFactor(2).ignoresHeavy(true);
    }
}
