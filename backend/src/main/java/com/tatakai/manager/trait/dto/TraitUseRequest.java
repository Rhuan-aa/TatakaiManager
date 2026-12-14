package com.tatakai.manager.trait.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record TraitUseRequest(@NotBlank @Size(max = 120) @Pattern(regexp = "^[A-Z0-9_/]+$") String action,
                              @Size(max = 60) @Pattern(regexp = "^[A-Za-z0-9_.-]*$") String option,
                              @Min(0) @Max(99) Integer quantity) {}
