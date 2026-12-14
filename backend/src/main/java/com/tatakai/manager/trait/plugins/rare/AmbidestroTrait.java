package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class AmbidestroTrait extends BaseTrait {
    public AmbidestroTrait() {
        super("AMBIDESTRO", Coverage.AUTO, "Conta como ambidestro.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.ambidextrous(true);
    }
}
