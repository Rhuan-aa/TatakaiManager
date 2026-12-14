package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class PassoLeveTrait extends BaseTrait {
    public PassoLeveTrait() {
        super("PASSO_LEVE", Coverage.PARTIAL, "+1,5 m de Movimentação. Ataque de Oportunidade com o Mestre.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.moveMeters(1.5);
    }
}
