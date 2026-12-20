package com.tatakai.manager.trait.plugins;

import com.tatakai.manager.sheet.entity.BombState;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.*;
import com.tatakai.manager.trait.plugins.divine.FisicoPerfeitoTrait;
import com.tatakai.manager.trait.plugins.epic.*;
import com.tatakai.manager.trait.plugins.legendary.*;
import com.tatakai.manager.trait.plugins.rare.*;
import com.tatakai.manager.trait.service.TraitRegistry;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.tatakai.manager.trait.FakeTraits.registry;
import static com.tatakai.manager.trait.FakeTraits.sheet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OndaTresTest {

    private final CharacterSheet s = CharacterSheet.builder().str(40).con(40).tal(5).build();
    private final Actor me = new Actor(null, s, Set.of());
    private final TraitPort port = Mockito.mock(TraitPort.class);
    private final TraitState state = TraitState.detached();

    private int fire(TraitPlugin p, TraitEvent ev, String detail, int amount, int day) {
        EventCtx c = new EventCtx(me, null, day, detail, amount, port);
        c.scope(state, state);
        p.on(ev, c);
        return c.amount();
    }

    private UseCtx use(String option) {
        return new UseCtx(me, null, option, 0, state, state, port);
    }

    private ActionCtx ctx() {
        return new ActionCtx(me, state, state, false, true, 0);
    }

    @Test
    void ganhosDeTreino() {
        assertThat(fire(new EstiloBasicoTrait(), TraitEvent.TRAINING_GAIN, "TECHNIQUE:x", 2, 1)).isEqualTo(3);
        assertThat(fire(new EstiloBasicoTrait(), TraitEvent.TRAINING_GAIN, "STR", 2, 1)).isEqualTo(2);
        assertThat(fire(new GeneticaUnicaTrait(), TraitEvent.TRAINING_GAIN, "CON", 2, 1)).isEqualTo(3);
        assertThat(fire(new GeneticaUnicaTrait(), TraitEvent.TRAINING_GAIN, "INT", 2, 1)).isEqualTo(2);
    }

    @Test
    void fisicoPerfeitoDobraEGeneticaSomaUm() {
        TraitRegistry r = registry(new FisicoPerfeitoTrait(), new GeneticaUnicaTrait());
        CharacterSheet own = sheet("FISICO_PERFEITO");
        assertThat(r.sheetEvent(TraitEvent.TRAINING_GAIN, own, 1, "STR", 2)).isEqualTo(5);
        assertThat(r.sheetEvent(TraitEvent.TRAINING_GAIN, own, 1, "KP", 1)).isEqualTo(1); // o "conta como dois" do pescoço já está em TrainingRules
        r.sheetEvent(TraitEvent.FIGHT_RECORDED, own, 0, "LETHAL", 0);
        assertThat(own.getPendingOvercomePoints()).isEqualTo(2);
    }

    @Test
    void longevidade() {
        var p = new LongevidadeTrait();
        var a = p.actions(ctx()).getFirst();
        assertThat(a.masterOnly()).isTrue();
        assertThat(a.combat()).isFalse();
        for (int i = 0; i < 3; i++) p.use("FIM_DO_MES", use("STR"));
        verify(port, times(3)).adjustLimiter("STR", 5);
        assertThatThrownBy(() -> p.use("FIM_DO_MES", use("STR"))).isInstanceOf(IllegalArgumentException.class);
        assertThat(p.actions(ctx()).getFirst().options()).extracting(TraitAction.Option::id).doesNotContain("STR");
    }

    @Test
    void memoriaForaDoCombate() {
        var p = new MemoriaMuscularProfundaTrait();
        UUID t = UUID.randomUUID();
        for (int i = 0; i < 3; i++) fire(p, TraitEvent.HIT, t.toString(), 0, 1);
        fire(p, TraitEvent.COMBAT_END, "EASY", 0, 1);
        verifyNoInteractions(port);
        fire(p, TraitEvent.COMBAT_END, "REAL", 0, 1);
        verify(port).masteryPoints(t, 1);
        assertThat(fire(p, TraitEvent.TRAINING_GAIN, "DEX", 2, 4)).isEqualTo(2);
        assertThat(fire(p, TraitEvent.TRAINING_GAIN, "DEX", 2, 5)).isEqualTo(2);
        assertThat(fire(p, TraitEvent.TRAINING_GAIN, "DEX", 2, 6)).isEqualTo(3);
        assertThat(fire(p, TraitEvent.TRAINING_GAIN, "DEX", 2, 9)).isEqualTo(2);
    }

    @Test
    void musculosVontadeEGenio() {
        fire(new MusculosDensosTrait(), TraitEvent.BUILD_SUBMITTED, null, 12, 0);
        verify(port).adjustLimiter("STR", 12);
        fire(new VontadeDeFerroTrait(), TraitEvent.FIGHT_RECORDED, "SPARRING", 0, 0);
        verify(port, never()).pendingOvercome(anyInt());
        fire(new VontadeDeFerroTrait(), TraitEvent.FIGHT_RECORDED, "REAL", 0, 0);
        verify(port).pendingOvercome(4); // Talento 5 (faixa 4–6): 1 + 3
        assertThat(fire(new GenioPerfeitoTrait(), TraitEvent.TRAINING_GAIN, "FORGE_DONE", 0, 0)).isEqualTo(1);
    }

    @Test
    void receptaculo() {
        var p = new ReceptaculoTrait();
        assertThat(p.actions(ctx()).getFirst().available()).isFalse();
        fire(p, TraitEvent.BOMB_CYCLE_DONE, "HORMONIO", 0, 0);
        var a = p.actions(ctx()).getFirst();
        assertThat(a.available()).isTrue();
        assertThat(a.options()).extracting(TraitAction.Option::id).contains("TOLERANCIA", "MUSCULO_HORMONAL.CON");
        p.use("MUTACAO", use("MUSCULO_HORMONAL.CON"));
        verify(port).adjustLimiter("CON", 5);
        assertThat(p.actions(ctx()).getFirst().available()).isFalse();

        CharacterSheet own = sheet("RECEPTACULO");
        own.getTraits().get(0).setState(new java.util.HashMap<>(java.util.Map.of(
                "RECEPTACULO.MUT.TOLERANCIA", 1, "RECEPTACULO.MUT.CORACAO_REDUNDANTE", 1,
                "RECEPTACULO.MUT.PLAQUETAS_ATIVAS", 1, "RECEPTACULO.MUT.PRESSAO_UTIL", 1)));
        TraitRegistry r = registry(p);
        assertThat(r.mods(own).pressureAdvantage()).isTrue();
        assertThat(r.mods(own).doubleMedicalHeal()).isTrue();
        assertThat(r.mods(own).breatheBonusSp()).isEqualTo(1);
        BombState bombs = new BombState();
        bombs.setPressure(20);
        own.setBombs(bombs);
        var out = r.modify(Query.of(Query.Kind.ATTACK_DAMAGE, new Actor(null, own, Set.of()), null).build(), List.of());
        assertThat(out.parts("DAMAGE")).extracting(x -> x.value()).containsExactly(3);
    }

    @Test
    void treinoSombra() {
        var p = new TreinoSombraSuperiorTrait();
        UUID rival = UUID.randomUUID();
        p.use("SOMBRA_RIVAL", use(rival.toString()));
        verify(port).rivalRead(rival, 1);
        assertThatThrownBy(() -> p.use("SOMBRA_RIVAL", use(rival.toString()))).isInstanceOf(IllegalArgumentException.class);
        fire(p, TraitEvent.FIGHT_RECORDED, "REAL", 0, 0);
        p.use("SOMBRA_RIVAL", use(rival.toString()));
    }
}
