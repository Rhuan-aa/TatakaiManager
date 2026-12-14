package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class VelocidadeElevadaTrait extends BaseTrait {
    public VelocidadeElevadaTrait() {
        super("VELOCIDADE_ELEVADA", Coverage.AUTO, "+1,5 m de Movimentação.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.moveMeters(1.5);
    }
}
