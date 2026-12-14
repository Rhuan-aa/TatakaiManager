package com.tatakai.manager.trait.plugins.legendary;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class BiologiaSuperAvancadaTrait extends BaseTrait {
    public BiologiaSuperAvancadaTrait() {
        super("BIOLOGIA_SUPER_AVANCADA", Coverage.PARTIAL, "Sem Colateral de consumível comum; Dose repetida integral.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.noNonBombCollateral(true).fullRepeatDose(true).mutationsBonus(2);
    }
}
