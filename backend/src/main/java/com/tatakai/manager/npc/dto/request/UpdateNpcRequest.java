package com.tatakai.manager.npc.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdateNpcRequest(

        @NotBlank(message = "nome é obrigatório")
        @Size(max = 100)
        @Pattern(regexp = "^[^<>]*$", message = "nome contém caracteres inválidos")
        String name,

        @Size(max = 2000)
        @Pattern(regexp = "^[^<>]*$", message = "descrição contém caracteres inválidos")
        String description,

        @Valid
        List<NpcDetailDto> knowledge,

        @Valid
        List<NpcDetailDto> specs,

        @Valid
        List<NpcInteractionDto> interactions,

        com.tatakai.manager.npc.entity.Didactics didactics,

        @Size(max = 500)
        @Pattern(regexp = "^[^<>]*$", message = "temperamento contém caracteres inválidos")
        String temperament

) {
    /** Construtor sem didática/temperamento (NPC comum). */
    public UpdateNpcRequest(String name, String description, List<NpcDetailDto> knowledge, List<NpcDetailDto> specs,
            List<NpcInteractionDto> interactions) {
        this(name, description, knowledge, specs, interactions, null, null);
    }
}
