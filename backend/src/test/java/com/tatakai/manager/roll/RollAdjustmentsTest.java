package com.tatakai.manager.roll;

import com.tatakai.manager.roll.dto.request.RollAdjustment;
import com.tatakai.manager.roll.dto.request.RollAdjustment.Kind;
import com.tatakai.manager.roll.entity.RollPart;
import com.tatakai.manager.roll.entity.RollVariable;
import com.tatakai.manager.roll.exception.InvalidRollException;
import com.tatakai.manager.roll.service.rules.RollRules;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RollAdjustmentsTest {

    private final List<RollPart> hit = List.of(new RollPart("HIT", "DES", 3, null, false));
    private final List<RollPart> dmg = List.of(new RollPart("DAMAGE", "FOR", 2, null, false));
    private final Map<RollVariable, Integer> vars = Map.of(RollVariable.STR, 3, RollVariable.WEIGHT, 1);

    private RollRules.Adjusted run(RollAdjustment... a) {
        return RollRules.applyAdjustments(hit, dmg, List.of(a), vars, sides -> 2);
    }

    @Test
    @DisplayName("VALUE vira parcela editada com o rótulo dado, no acerto ou no dano")
    void value() {
        var r = run(new RollAdjustment("HIT", Kind.VALUE, "Posição alta", null, 2, null),
                new RollAdjustment("DAMAGE", Kind.VALUE, "Pedra", null, -1, null));
        assertThat(r.hit()).contains(new RollPart("HIT", "Posição alta", 2, null, true));
        assertThat(r.damage()).contains(new RollPart("DAMAGE", "Pedra", -1, null, true));
    }

    @Test
    @DisplayName("VARIABLE resolve no servidor (mod FOR = 3) e aceita multiplicador")
    void variable() {
        var r = run(new RollAdjustment("DAMAGE", Kind.VARIABLE, null, RollVariable.STR, null, null),
                new RollAdjustment("HIT", Kind.VARIABLE, null, RollVariable.STR, 2, null));
        assertThat(r.damage()).anyMatch(p -> p.value() == 3 && p.edited() && p.source().contains("FOR"));
        assertThat(r.hit()).anyMatch(p -> p.value() == 6 && p.source().startsWith("2×"));
    }

    @Test
    @DisplayName("DICE no acerto rola no servidor; no dano vira dado extra, sem parcela")
    void dice() {
        var r = run(new RollAdjustment("HIT", Kind.DICE, null, null, 1, 4),
                new RollAdjustment("DAMAGE", Kind.DICE, null, null, 2, 6));
        assertThat(r.hit()).anyMatch(p -> p.dice() != null && p.value() == 2 && p.edited());
        assertThat(r.damage()).hasSize(1);
        assertThat(r.extraDamageDice()).containsExactly(new RollRules.Dice(2, 6));
    }

    @Test
    @DisplayName("REMOVE zera a parcela e marca editada; parcela inexistente -> erro")
    void remove() {
        var r = run(new RollAdjustment("HIT", Kind.REMOVE, "DES", null, null, null));
        assertThat(r.hit()).containsExactly(new RollPart("HIT", "DES", 0, null, true));
        assertThatThrownBy(() -> run(new RollAdjustment("HIT", Kind.REMOVE, "Inexistente", null, null, null)))
                .isInstanceOf(InvalidRollException.class);
    }

    @Test
    @DisplayName("entradas inválidas: VALUE sem rótulo, multiplicador 0, lados inválidos, dado de dano negativo")
    void invalid() {
        assertThatThrownBy(() -> run(new RollAdjustment("HIT", Kind.VALUE, " ", null, 1, null)))
                .isInstanceOf(InvalidRollException.class);
        assertThatThrownBy(() -> run(new RollAdjustment("HIT", Kind.VARIABLE, null, RollVariable.STR, 0, null)))
                .isInstanceOf(InvalidRollException.class);
        assertThatThrownBy(() -> run(new RollAdjustment("HIT", Kind.DICE, null, null, 1, 7)))
                .isInstanceOf(InvalidRollException.class);
        assertThatThrownBy(() -> run(new RollAdjustment("DAMAGE", Kind.DICE, null, null, -1, 6)))
                .isInstanceOf(InvalidRollException.class);
    }
}
