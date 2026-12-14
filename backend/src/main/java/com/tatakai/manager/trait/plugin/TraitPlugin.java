package com.tatakai.manager.trait.plugin;

import com.tatakai.manager.sheet.entity.CharacterSheet;

import java.util.List;
import java.util.Set;

/** Um traço = uma implementação anotada com @Component. O núcleo não conhece nenhum traço. */
public interface TraitPlugin {
    /** = TraitDefinition.key = CharacterTrait.traitKey. */
    String key();
    Coverage coverage();
    /** Uma linha para a ficha: o que é automático e o que fica com o Mestre. */
    String note();
    /** Efeitos (sem os pontos) de outros traços que este concede. */
    default Set<String> grants() { return Set.of(); }
    default void mods(TraitMods.Builder m, CharacterSheet s) {}
    default void modify(Query q, Contribution out) {}
    default void on(TraitEvent ev, EventCtx c) {}
    default List<TraitCounter> counters(ActionCtx c) { return List.of(); }
    default List<TraitAction> actions(ActionCtx c) { return List.of(); }
    default void use(String actionId, UseCtx c) {}
}
