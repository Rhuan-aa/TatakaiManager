package com.tatakai.manager.trait.plugins;

import com.tatakai.manager.trait.plugin.TraitState;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitPlugin;

/** Cabeçalho comum dos plugins: chave, cobertura e a nota da ficha. */
public abstract class BaseTrait implements TraitPlugin {
    private final String key;
    private final Coverage coverage;
    private final String note;

    protected BaseTrait(String key, Coverage coverage, String note) {
        this.key = key;
        this.coverage = coverage;
        this.note = note;
    }

    @Override public String key() { return key; }
    @Override public Coverage coverage() { return coverage; }
    @Override public String note() { return note; }

    /** Opção de ataque deste traço marcada na pergunta: o valor, "" se sem valor, null se não marcada. */
    protected String option(Query q, String id) {
        String k = key() + "." + id;
        for (String o : q.options()) {
            if (o.equals(k)) return "";
            if (o.startsWith(k + ":")) return o.substring(k.length() + 1);
        }
        return null;
    }

    protected static void clear(TraitState st, String prefix) {
        st.view().keySet().stream().filter(k -> k.startsWith(prefix)).toList().forEach(st::remove);
    }

    /** A pergunta é sobre mim (e do tipo pedido)? */
    protected static boolean mine(Query q, Query.Kind kind) {
        return q.kind() == kind && q.role() == Query.Role.SELF;
    }
}
