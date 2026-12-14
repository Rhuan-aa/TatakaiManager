package com.tatakai.manager.trait.plugins.legendary;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class TriploEstiloTrait extends BaseTrait {
    public TriploEstiloTrait() {
        super("TRIPLO_ESTILO", Coverage.PARTIAL, "+2 espaços de técnica ativa por graduação. Pontos de arte com o Mestre.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.techniqueSlotsBonus(2);
    }
}
