package com.tatakai.manager.martial.controller;

import com.tatakai.manager.catalog.dto.request.ReviewArtRequest;
import com.tatakai.manager.martial.dto.request.CharacterArtRequest;
import com.tatakai.manager.martial.dto.request.GraduateRequest;
import com.tatakai.manager.martial.dto.request.GraduationRequest;
import com.tatakai.manager.martial.dto.request.LearnLooseRequest;
import com.tatakai.manager.martial.dto.request.LearnLooseRequest;
import com.tatakai.manager.martial.dto.request.LearnMoveRequest;
import com.tatakai.manager.martial.dto.request.LevelUpRequest;
import com.tatakai.manager.martial.dto.request.MasteryRequest;
import com.tatakai.manager.martial.dto.request.PointsRequest;
import com.tatakai.manager.martial.dto.request.TechniqueStateRequest;
import com.tatakai.manager.martial.dto.response.SheetMartialResponse;
import com.tatakai.manager.martial.service.CharacterTechniqueService;
import com.tatakai.manager.progression.dto.response.TrainingEntryResponse;
import com.tatakai.manager.progression.service.TrainingService;
import com.tatakai.manager.shared.security.AuthenticatedUser;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/character-sheets/{sheetId}")
public class CharacterTechniqueController {

    private final CharacterTechniqueService service;
    private final com.tatakai.manager.progression.service.TrainingService trainingService;

    public CharacterTechniqueController(CharacterTechniqueService service,
                                        com.tatakai.manager.progression.service.TrainingService trainingService) {
        this.service = service;
        this.trainingService = trainingService;
    }

    @GetMapping("/training")
    public ResponseEntity<java.util.List<com.tatakai.manager.progression.dto.response.TrainingEntryResponse>> training(
            @PathVariable UUID sheetId) {
        return ResponseEntity.ok(trainingService.list(sheetId, AuthenticatedUser.id()));
    }

    @GetMapping("/trait-training")
    public ResponseEntity<java.util.List<com.tatakai.manager.progression.dto.response.TraitTrainingResponse>> traitTraining(
            @PathVariable UUID sheetId) {
        return ResponseEntity.ok(trainingService.listTraits(sheetId, AuthenticatedUser.id()));
    }

    @PostMapping("/trait-training/{trainingId}/evolve")
    public ResponseEntity<Void> evolveTrait(@PathVariable UUID sheetId, @PathVariable UUID trainingId) {
        trainingService.evolveTrait(sheetId, trainingId, AuthenticatedUser.id());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/martial")
    public ResponseEntity<SheetMartialResponse> get(@PathVariable UUID sheetId) {
        return ResponseEntity.ok(service.get(sheetId, AuthenticatedUser.id()));
    }

    @PostMapping("/arts")
    public ResponseEntity<SheetMartialResponse> requestArt(@PathVariable UUID sheetId,
                                                           @Valid @RequestBody CharacterArtRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.requestArt(sheetId, request, AuthenticatedUser.id()));
    }

    @PostMapping("/arts/{artId}/review")
    public ResponseEntity<SheetMartialResponse> reviewArt(@PathVariable UUID sheetId, @PathVariable UUID artId,
                                                          @Valid @RequestBody ReviewArtRequest request) {
        return ResponseEntity.ok(service.reviewArt(sheetId, artId, request, AuthenticatedUser.id()));
    }

    @PostMapping("/arts/{artId}/graduate")
    public ResponseEntity<SheetMartialResponse> graduate(@PathVariable UUID sheetId, @PathVariable UUID artId,
                                                         @RequestBody GraduateRequest request) {
        return ResponseEntity.ok(service.graduate(sheetId, artId, request, AuthenticatedUser.id()));
    }

    @PostMapping("/arts/{artId}/graduation-points")
    public ResponseEntity<SheetMartialResponse> graduationPoints(@PathVariable UUID sheetId, @PathVariable UUID artId,
                                                                 @Valid @RequestBody PointsRequest request) {
        return ResponseEntity.ok(service.addGraduationPoints(sheetId, artId, request, AuthenticatedUser.id()));
    }

    @PatchMapping("/arts/{artId}/graduation")
    public ResponseEntity<SheetMartialResponse> setGraduation(@PathVariable UUID sheetId, @PathVariable UUID artId,
                                                              @Valid @RequestBody GraduationRequest request) {
        return ResponseEntity.ok(service.setGraduation(sheetId, artId, request, AuthenticatedUser.id()));
    }

    @DeleteMapping("/arts/{artId}")
    public ResponseEntity<SheetMartialResponse> removeArt(@PathVariable UUID sheetId, @PathVariable UUID artId) {
        return ResponseEntity.ok(service.removeArt(sheetId, artId, AuthenticatedUser.id()));
    }

    @PostMapping("/techniques")
    public ResponseEntity<SheetMartialResponse> learn(@PathVariable UUID sheetId,
                                                      @Valid @RequestBody LearnMoveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.learn(sheetId, request, AuthenticatedUser.id()));
    }

    /** Técnica/base avulsa: do catálogo, sem exigir a arte na ficha (jogador pede, Mestre concede direto). */
    @PostMapping("/techniques/loose")
    public ResponseEntity<SheetMartialResponse> learnLoose(@PathVariable UUID sheetId,
                                                           @Valid @RequestBody LearnLooseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.learnLoose(sheetId, request, AuthenticatedUser.id()));
    }

    /** Ensina uma avulsa a outra ficha da campanha (jogador: vira pedido; Mestre: entra em treino). */
    @PostMapping("/techniques/{techniqueId}/teach")
    public ResponseEntity<SheetMartialResponse> teach(@PathVariable UUID sheetId, @PathVariable UUID techniqueId,
                                                      @Valid @RequestBody com.tatakai.manager.martial.dto.request.TeachRequest request) {
        return ResponseEntity.ok(service.teach(sheetId, techniqueId, request.targetSheetId(), AuthenticatedUser.id()));
    }

    @PostMapping("/techniques/{techniqueId}/review")
    public ResponseEntity<SheetMartialResponse> reviewTechnique(@PathVariable UUID sheetId, @PathVariable UUID techniqueId,
                                                                @Valid @RequestBody ReviewArtRequest request) {
        return ResponseEntity.ok(service.reviewTechnique(sheetId, techniqueId, request, AuthenticatedUser.id()));
    }

    @PostMapping("/techniques/{techniqueId}/training")
    public ResponseEntity<SheetMartialResponse> train(@PathVariable UUID sheetId, @PathVariable UUID techniqueId,
                                                      @Valid @RequestBody PointsRequest request) {
        return ResponseEntity.ok(service.train(sheetId, techniqueId, request, AuthenticatedUser.id()));
    }

    @PatchMapping("/techniques/{techniqueId}/state")
    public ResponseEntity<SheetMartialResponse> setState(@PathVariable UUID sheetId, @PathVariable UUID techniqueId,
                                                         @Valid @RequestBody TechniqueStateRequest request) {
        return ResponseEntity.ok(service.setState(sheetId, techniqueId, request, AuthenticatedUser.id()));
    }

    @PostMapping("/techniques/{techniqueId}/mastery-points")
    public ResponseEntity<SheetMartialResponse> masteryPoints(@PathVariable UUID sheetId, @PathVariable UUID techniqueId,
                                                              @Valid @RequestBody PointsRequest request) {
        return ResponseEntity.ok(service.addMasteryPoints(sheetId, techniqueId, request, AuthenticatedUser.id()));
    }

    @PostMapping("/techniques/{techniqueId}/level-up")
    public ResponseEntity<SheetMartialResponse> levelUp(@PathVariable UUID sheetId, @PathVariable UUID techniqueId,
                                                        @Valid @RequestBody LevelUpRequest request) {
        return ResponseEntity.ok(service.levelUp(sheetId, techniqueId, request, AuthenticatedUser.id()));
    }

    @PatchMapping("/techniques/{techniqueId}/mastery")
    public ResponseEntity<SheetMartialResponse> setMastery(@PathVariable UUID sheetId, @PathVariable UUID techniqueId,
                                                           @Valid @RequestBody MasteryRequest request) {
        return ResponseEntity.ok(service.setMastery(sheetId, techniqueId, request, AuthenticatedUser.id()));
    }

    @DeleteMapping("/techniques/{techniqueId}")
    public ResponseEntity<SheetMartialResponse> removeTechnique(@PathVariable UUID sheetId, @PathVariable UUID techniqueId) {
        return ResponseEntity.ok(service.removeTechnique(sheetId, techniqueId, AuthenticatedUser.id()));
    }
}
