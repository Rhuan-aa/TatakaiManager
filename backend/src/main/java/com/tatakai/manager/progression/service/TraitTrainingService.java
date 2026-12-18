package com.tatakai.manager.progression.service;

import com.tatakai.manager.catalog.entity.TraitCategory;
import com.tatakai.manager.catalog.entity.TraitRarity;
import com.tatakai.manager.progression.dto.response.TraitTrainingResponse;
import com.tatakai.manager.progression.entity.TraitTraining;
import com.tatakai.manager.progression.repository.TraitTrainingRepository;
import com.tatakai.manager.sheet.entity.ActivityCategory;
import com.tatakai.manager.sheet.entity.ActorRole;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.sheet.service.SheetActivityLogService;
import com.tatakai.manager.timeskip.entity.Booking;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/** Acúmulo de pontos de treino em Traços e Specs (livro: Aquisição 5, Comum→Raro 6, Raro→Épico 8, Épico→Lendário 10). */
@Service
public class TraitTrainingService {

    private final TraitTrainingRepository repository;
    private final SheetActivityLogService activityLog;

    public TraitTrainingService(TraitTrainingRepository repository, SheetActivityLogService activityLog) {
        this.repository = repository;
        this.activityLog = activityLog;
    }

    /** Pontos para o próximo degrau; nulo quando não há mais (Lendário em diante). */
    public static Integer cost(TraitRarity from) {
        if (from == null) return 5;
        return switch (from) {
            case COMMON -> 6;
            case RARE -> 8;
            case EPIC -> 10;
            default -> null;
        };
    }

    /** Resultado de um treino: texto para o livro e se o Desgaste é mental. */
    public record Result(String note, boolean mental) {}

    /** Soma `gain` ao alvo do booking (traço da ficha ou Spec/aquisição por nome). Nulo = alvo indisponível. */
    public Result apply(CharacterSheet sheet, Booking b, int gain) {
        TraitTraining t;
        if (b.getCharacterTraitId() != null) {
            CharacterTrait trait = sheet.getTraits().stream().filter(x -> b.getCharacterTraitId().equals(x.getId()))
                    .findFirst().orElse(null);
            if (trait == null || cost(trait.getRarity()) == null) return null;
            t = repository.findBySheetIdAndCharacterTraitId(sheet.getId(), trait.getId()).orElseGet(() ->
                    TraitTraining.builder().sheet(sheet).characterTraitId(trait.getId()).name(trait.getName())
                            .category(trait.getCategory()).fromRarity(trait.getRarity()).build());
        } else {
            String name = b.getDescription() == null ? "" : b.getDescription().trim();
            if (name.isEmpty()) return null;
            t = repository.findBySheetIdAndNameIgnoreCase(sheet.getId(), name).orElseGet(() ->
                    TraitTraining.builder().sheet(sheet).name(name).build());
        }
        t.setPoints(t.getPoints() + gain);
        repository.save(t);
        int cost = cost(t.getFromRarity());
        String note = t.getName() + ": " + t.getPoints() + "/" + cost
                + (t.getPoints() >= cost ? " (pronto: falta cumprir o Requisito de Evolução)" : "");
        return new Result(note, t.getCategory() == TraitCategory.MENTAL);
    }

    /** Mestre confirma o Requisito: sobe a raridade do traço da ficha e recomeça do degrau seguinte. */
    public void evolve(TraitTraining t) {
        Integer cost = cost(t.getFromRarity());
        if (cost == null || t.getPoints() < cost) {
            throw new IllegalArgumentException("Pontos de treino insuficientes para evoluir");
        }
        TraitRarity next = t.getFromRarity() == null ? TraitRarity.COMMON : TraitRarity.values()[t.getFromRarity().ordinal() + 1];
        if (t.getCharacterTraitId() != null) {
            t.getSheet().getTraits().stream().filter(x -> t.getCharacterTraitId().equals(x.getId()))
                    .findFirst().ifPresent(x -> x.setRarity(next));
        }
        t.setFromRarity(next);
        t.setPoints(t.getPoints() - cost);
        repository.save(t);
        activityLog.record(t.getSheet(), null, ActorRole.SYSTEM, ActivityCategory.PROGRESSION, "TRAIT_EVOLVED",
                "traitTraining", null, next.name(), null, t.getName());
    }

    public TraitTraining find(UUID sheetId, UUID id) {
        return repository.findById(id).filter(t -> t.getSheet().getId().equals(sheetId))
                .orElseThrow(() -> new IllegalArgumentException("Treino de traço não encontrado"));
    }

    public List<TraitTrainingResponse> list(UUID sheetId) {
        return repository.findBySheetIdOrderByCreatedAt(sheetId).stream().map(t -> {
            Integer c = cost(t.getFromRarity());
            return new TraitTrainingResponse(t.getId(), t.getCharacterTraitId(), t.getName(), t.getFromRarity(),
                    t.getPoints(), c, c != null && t.getPoints() >= c);
        }).toList();
    }
}
