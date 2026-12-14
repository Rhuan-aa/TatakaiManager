package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class DuploEstiloTrait extends BaseTrait {
    public DuploEstiloTrait() {
        super("DUPLO_ESTILO", Coverage.PARTIAL, "+1 espaço de técnica ativa por graduação. Pontos de arte com o Mestre.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.techniqueSlotsBonus(1);
    }
}
