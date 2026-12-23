package com.tatakai.manager.trait.plugins;

import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.*;
import com.tatakai.manager.trait.plugins.legendary.DnaAssimilasseTrait;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OndaQuatroDnaTest {

    private final CharacterSheet s = CharacterSheet.builder().con(40).spMax(40).currentSp(40).build();
    private final Actor me = new Actor(EncounterParticipant.builder().id(UUID.randomUUID()).build(), s, Set.of());
    private final TraitPort port = Mockito.mock(TraitPort.class);
    private final TraitState combat = TraitState.detached();
    private final TraitState sheet = TraitState.detached();
    private final DnaAssimilasseTrait p = new DnaAssimilasseTrait();

    private UseCtx use(String option) {
        return new UseCtx(me, null, option, 0, combat, sheet, port);
    }

    private void fire(TraitEvent ev, int round, String detail) {
        EventCtx c = new EventCtx(me, null, round, detail, 0, port);
        c.scope(combat, sheet);
        p.on(ev, c);
    }

    private TraitAction action(boolean inCombat, String id) {
        return p.actions(new ActionCtx(me, combat, sheet, inCombat, false, 1)).stream()
                .filter(a -> a.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void coletaComTesteDeConstituicao() {
        assertThat(action(false, "COLETAR").masterOnly()).isTrue();
        assertThat(action(false, "COLETAR").options()).extracting(TraitAction.Option::id)
                .contains("MAOS_RAPIDAS.QUENTE", "OSSAGEM.DIA").doesNotContain("FISICO_PERFEITO.QUENTE");
        when(port.roll(eq("1d20"), anyString())).thenReturn(2, 19);
        p.use("COLETAR", use("MAOS_RAPIDAS.QUENTE")); // vantagem: fica com 19
        assertThat(sheet.get("GENE.MAOS_RAPIDAS")).isEqualTo(1);
        when(port.roll(eq("1d20"), anyString())).thenReturn(19, 2);
        p.use("COLETAR", use("OSSAGEM.DIA")); // desvantagem: fica com 2
        assertThat(sheet.get("GENE.OSSAGEM")).isZero();
        verify(port).physicalFatigue(1);
        assertThatThrownBy(() -> p.use("COLETAR", use("FISICO_PERFEITO.QUENTE")))
                .isInstanceOf(IllegalArgumentException.class);
        for (String k : new String[]{"A", "B", "C", "D", "E", "F"}) sheet.put("GENE." + k, 1);
        assertThat(action(false, "COLETAR").available()).isFalse();
    }

    @Test
    void coletaTracoCriadoNaCampanha() {
        var campaign = java.util.List.of(new CatalogTrait("c-1", "Garras de Gelo", "PHYSICAL", "RARE"),
                new CatalogTrait("c-2", "Mente Afiada", "MENTAL", "RARE"));
        var ctx = new ActionCtx(me, combat, sheet, false, false, 1, 0, () -> campaign);
        assertThat(p.actions(ctx).stream().filter(a -> a.id().equals("COLETAR")).findFirst().orElseThrow().options())
                .extracting(TraitAction.Option::id).contains("c-1.QUENTE").doesNotContain("c-2.QUENTE");
        when(port.roll(eq("1d20"), anyString())).thenReturn(19, 19);
        p.use("COLETAR", new UseCtx(me, null, "c-1.QUENTE", 0, combat, sheet, port, () -> campaign));
        assertThat(sheet.get("GENE.c-1")).isEqualTo(1);
    }

    @Test
    void expressarConcedeTraco() {
        sheet.put("GENE.MAOS_RAPIDAS", 1);
        sheet.put("GENE.OSSAGEM", 4);
        sheet.put("GENE.GIGANTISMO", 1);
        fire(TraitEvent.TURN_START, 3, null);
        p.use("EXPRESSAR", use("MAOS_RAPIDAS"));
        verify(port).sp(me, -2);
        assertThat(combat.get("GRANT.MAOS_RAPIDAS")).isEqualTo(7);
        assertThat(combat.get("RECARGA.MAOS_RAPIDAS")).isEqualTo(9);
        p.use("EXPRESSAR", use("OSSAGEM")); // Raro, Maturação 3: SP metade, +1 rodada
        verify(port, times(2)).sp(me, -2);
        assertThat(combat.get("GRANT.OSSAGEM")).isEqualTo(7);
        assertThatThrownBy(() -> p.use("EXPRESSAR", use("GIGANTISMO"))).isInstanceOf(IllegalArgumentException.class);
        fire(TraitEvent.TURN_START, 8, null);
        assertThatThrownBy(() -> p.use("EXPRESSAR", use("MAOS_RAPIDAS"))).isInstanceOf(IllegalArgumentException.class);
        fire(TraitEvent.TURN_START, 10, null);
        p.use("EXPRESSAR", use("MAOS_RAPIDAS"));
    }

    @Test
    void maturacaoNoFimDeLutaReal() {
        sheet.put("GENE.MAOS_RAPIDAS", 1);
        fire(TraitEvent.TURN_START, 1, null);
        p.use("EXPRESSAR", use("MAOS_RAPIDAS"));
        fire(TraitEvent.COMBAT_END, 2, "EASY");
        assertThat(sheet.get("GENE.MAOS_RAPIDAS")).isEqualTo(1);
        p.use("EXPRESSAR", use("MAOS_RAPIDAS")); // outra luta: o fim da anterior zera o combate
        fire(TraitEvent.COMBAT_END, 2, "LETHAL");
        assertThat(sheet.get("GENE.MAOS_RAPIDAS")).isEqualTo(2);
    }
}
