package com.tatakai.manager.trait.plugin;

import com.tatakai.manager.combat.entity.BasicAttack;
import com.tatakai.manager.combat.entity.CombatAction;
import com.tatakai.manager.combat.entity.ReactionType;
import com.tatakai.manager.sheet.entity.Attribute;

import lombok.Builder;

import java.util.List;
import java.util.UUID;

/**
 * Pergunta do núcleo aos traços. self = quem age, other = o alvo. owner/role/combat/sheet são preenchidos pelo
 * registry para o plugin consultado (owner pode ser um terceiro: aura).
 */
@Builder(toBuilder = true)
public record Query(Kind kind, Role role, Actor owner, Actor self, Actor other, int round, String detail,
                    Attribute attribute, ReactionType reaction, String damageType, int raw, boolean critical,
                    int margin, CombatAction action, boolean technique, BasicAttack basic, UUID sourceId,
                    List<String> options, TraitState combat, TraitState sheet,
                    /** conta que não vira rolagem (declaração): efeito de uso único não se gasta */
                    boolean preview,
                    /** golpe com arma */
                    boolean armed) {
    public enum Kind {
        INITIATIVE, ATTACK_HIT, ATTACK_DAMAGE, REACTION, WILL, ATTRIBUTE_TEST, ESCAPE, RESIST_EFFECT,
        INCOMING_DAMAGE, OPENS_WOUND, SP_COST, PA_COST, ADRENALINE_GAIN, CONDITION_BLOCK, BEFORE_KNOCKOUT
    }
    public enum Role { SELF, TARGET, ALLY, ENEMY }

    public Query {
        options = options == null ? List.of() : options;
    }

    public static QueryBuilder of(Kind kind, Actor self, Actor other) {
        return builder().kind(kind).self(self).other(other);
    }
}
