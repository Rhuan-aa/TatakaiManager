package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class GigantismoTrait extends BaseTrait {
    public GigantismoTrait() {
        super("GIGANTISMO", Coverage.AUTO, "Carga em dobro, ignora Pesada, +1 no mod. de Peso, −1,5 m.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.carryFactor(2).ignoresHeavy(true).weightModBonus(1).moveMeters(-1.5);
    }
}
