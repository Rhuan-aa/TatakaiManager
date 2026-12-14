package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class RecuperacaoRapidaTrait extends BaseTrait {
    public RecuperacaoRapidaTrait() {
        super("RECUPERACAO_RAPIDA", Coverage.AUTO, "Dado do Repouso sobe um passo.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.restDieSteps(1);
    }
}
