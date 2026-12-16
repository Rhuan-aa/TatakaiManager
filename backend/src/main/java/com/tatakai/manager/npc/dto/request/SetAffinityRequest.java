package com.tatakai.manager.npc.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record SetAffinityRequest(@Min(0) @Max(10) int level) {}
