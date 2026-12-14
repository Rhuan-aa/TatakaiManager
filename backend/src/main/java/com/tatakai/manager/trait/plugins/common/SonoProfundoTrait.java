package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class SonoProfundoTrait extends BaseTrait {
    public SonoProfundoTrait() {
        super("SONO_PROFUNDO", Coverage.AUTO, "Repouso remove 1 Desgaste a mais.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.extraFatigueRecovery(1);
    }
}
