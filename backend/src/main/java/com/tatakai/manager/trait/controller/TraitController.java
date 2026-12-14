package com.tatakai.manager.trait.controller;

import com.tatakai.manager.shared.security.AuthenticatedUser;
import com.tatakai.manager.sheet.dto.response.CharacterSheetResponse;
import com.tatakai.manager.trait.dto.TraitUseRequest;
import com.tatakai.manager.trait.service.TraitUseService;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class TraitController {

    private final TraitUseService service;

    public TraitController(TraitUseService service) {
        this.service = service;
    }

    @PostMapping("/character-sheets/{sheetId}/traits/{characterTraitId}/use")
    public CharacterSheetResponse use(@PathVariable UUID sheetId, @PathVariable UUID characterTraitId,
                                      @Valid @RequestBody TraitUseRequest request) {
        return service.use(sheetId, characterTraitId, request, AuthenticatedUser.id());
    }
}
