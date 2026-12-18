package com.tatakai.manager.progression;

import com.tatakai.manager.catalog.service.KnowledgeCatalog;
import com.tatakai.manager.npc.entity.Didactics;
import com.tatakai.manager.npc.entity.Npc;
import com.tatakai.manager.npc.repository.NpcRepository;
import com.tatakai.manager.progression.service.KnowledgeStudyService;
import com.tatakai.manager.roll.service.RollService;
import com.tatakai.manager.sheet.entity.CharacterKnowledge;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.timeskip.entity.Booking;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Estudo de Conhecimento: fontes somadas por sessão")
class KnowledgeStudyServiceTest {

    private final NpcRepository npcs = mock(NpcRepository.class);
    private final CharacterSheetRepository sheets = mock(CharacterSheetRepository.class);
    private final KnowledgeStudyService service =
            new KnowledgeStudyService(new KnowledgeCatalog(), npcs, sheets, mock(RollService.class));

    private CharacterSheet student() {
        return CharacterSheet.builder().id(UUID.randomUUID()).intl(10).knowledge(new ArrayList<>()).build();
    }

    @Test
    @DisplayName("Sábio (3) + material do nível (1) = 4 pontos; com 1 já acumulado sobe ao Básico")
    void teacherPlusMaterial() {
        UUID npcId = UUID.randomUUID();
        when(npcs.findById(npcId)).thenReturn(Optional.of(Npc.builder().id(npcId).didactics(Didactics.SAGE).build()));
        var npcSheet = CharacterSheet.builder().id(UUID.randomUUID()).knowledge(new ArrayList<>()).build();
        npcSheet.getKnowledge().add(CharacterKnowledge.builder().knowledgeKey("MEDICINA").name("Medicina").level(2).build());
        when(sheets.findByNpcId(npcId)).thenReturn(Optional.of(npcSheet));
        var s = student();
        s.getKnowledge().add(CharacterKnowledge.builder().knowledgeKey("MEDICINA").name("Medicina").level(0).points(1).build());
        var b = Booking.builder().npcId(npcId).npcName("Kuro").knowledgeKey("MEDICINA").materialLevel((short) 1).build();

        var r = service.study(s, b);

        assertThat(r.ok()).isTrue();
        assertThat(r.points()).isEqualTo(4);
        assertThat(s.getKnowledge().get(0).getLevel()).isEqualTo(1);
        assertThat(s.getKnowledge().get(0).getPoints()).isZero();
    }

    @Test
    @DisplayName("Professor sem o nível a alcançar não rende; material abaixo do nível não rende")
    void sourcesBelowLevelGiveNothing() {
        UUID npcId = UUID.randomUUID();
        when(npcs.findById(npcId)).thenReturn(Optional.of(Npc.builder().id(npcId).didactics(Didactics.SAGE).build()));
        when(sheets.findByNpcId(npcId)).thenReturn(Optional.empty());
        var s = student();
        s.getKnowledge().add(CharacterKnowledge.builder().knowledgeKey("MEDICINA").name("Medicina").level(1).build());
        var b = Booking.builder().npcId(npcId).npcName("Kuro").knowledgeKey("MEDICINA").materialLevel((short) 1).build();

        assertThat(service.study(s, b).points()).isZero();
    }

    @Test
    @DisplayName("Conhecimento livre (texto) é estudável; chave desconhecida é recusada")
    void freeKnowledge() {
        var s = student();
        var ok = service.study(s, Booking.builder().knowledgeKey("livre:heráldica").materialLevel((short) 1).build());
        assertThat(ok.ok()).isTrue();
        assertThat(s.getKnowledge()).singleElement().satisfies(k -> assertThat(k.getName()).isEqualTo("heráldica"));
        assertThat(service.study(s, Booking.builder().knowledgeKey("XYZ").build()).ok()).isFalse();
    }
}
