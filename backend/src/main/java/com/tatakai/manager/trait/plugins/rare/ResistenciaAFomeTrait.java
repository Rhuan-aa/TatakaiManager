package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ResistenciaAFomeTrait extends BaseTrait {
    public ResistenciaAFomeTrait() {
        super("RESISTENCIA_A_FOME", Coverage.PARTIAL, "Repouso um grau melhor (até Confortável). Alimentação com o Mestre.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.restQualitySteps(1);
    }
}
