package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class CriatividadeTrait extends BaseTrait {
    public CriatividadeTrait() {
        super("CRIATIVIDADE", Coverage.PARTIAL, "Forja custa 2× a Complexidade. Desconstrução e Vício com o Mestre.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.forgeCostFactor(2);
    }
}
