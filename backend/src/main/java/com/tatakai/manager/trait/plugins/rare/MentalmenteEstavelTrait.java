package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class MentalmenteEstavelTrait extends BaseTrait {
    public MentalmenteEstavelTrait() {
        super("MENTALMENTE_ESTAVEL", Coverage.AUTO, "Vantagem em Vontade e +2 em testes de Mental.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.WILL)) {
            out.advantage(1);
            out.part("HIT", 2);
        }
        if (mine(q, Query.Kind.ATTRIBUTE_TEST) && q.attribute() == Attribute.MEN) out.part("HIT", 2);
    }
}
