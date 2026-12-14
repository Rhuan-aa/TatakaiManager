package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.combat.entity.ReactionType;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class NanismoTrait extends BaseTrait {
    public NanismoTrait() {
        super("NANISMO", Coverage.PARTIAL, "Carga pela metade. Desproporção com o Mestre.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        // ponytail: "categoria maior" = 20 cm a mais; trocar se houver tabela de categorias de altura
        if (mine(q, Query.Kind.REACTION) && q.reaction() == ReactionType.DODGE && q.other() != null
                && q.other().sheet().getHeightM() >= q.self().sheet().getHeightM() + 0.20) {
            out.part("HIT", 2);
        }
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.carryFactor(0.5);
    }
}
