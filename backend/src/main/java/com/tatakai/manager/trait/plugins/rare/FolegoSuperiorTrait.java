package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class FolegoSuperiorTrait extends BaseTrait {
    public FolegoSuperiorTrait() {
        super("FOLEGO_SUPERIOR", Coverage.AUTO, "Técnicas custam 1 SP a menos (mínimo 1).");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.techniqueSpDiscount(1);
    }
}
