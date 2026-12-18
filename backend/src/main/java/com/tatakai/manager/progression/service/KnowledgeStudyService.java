package com.tatakai.manager.progression.service;

import com.tatakai.manager.catalog.service.KnowledgeCatalog;
import com.tatakai.manager.npc.repository.NpcRepository;
import com.tatakai.manager.progression.service.rules.KnowledgeRules;
import com.tatakai.manager.roll.service.RollService;
import com.tatakai.manager.sheet.entity.ActorRole;
import com.tatakai.manager.sheet.entity.CharacterKnowledge;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.repository.CharacterSheetRepository;
import com.tatakai.manager.timeskip.entity.Booking;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Estudo de Conhecimento (capítulo Conhecimento): uma sessão soma os pontos de um professor (NPC da interação) e de um
 * material, um de cada tipo, e sobe o nível ao juntar os pontos e ter a Inteligência mínima. O bônus do professor vale
 * por sessão (não por semana, como a didática dos treinos de atributo e traço).
 */
@Service
public class KnowledgeStudyService {

    private final KnowledgeCatalog catalog;
    private final NpcRepository npcs;
    private final CharacterSheetRepository sheets;
    private final RollService rolls;

    public KnowledgeStudyService(KnowledgeCatalog catalog, NpcRepository npcs, CharacterSheetRepository sheets, RollService rolls) {
        this.catalog = catalog;
        this.npcs = npcs;
        this.sheets = sheets;
        this.rolls = rolls;
    }

    /** `points` somados na sessão e a nota para o livro; `ok` falso = conhecimento indisponível (sessão perdida). */
    public record Result(boolean ok, int points, String note) {}

    public Result study(CharacterSheet sheet, Booking b) {
        String key = b.getKnowledgeKey();
        if (key == null || key.isBlank()) return new Result(false, 0, "Conhecimento não informado");
        var def = catalog.find(key).orElse(null);
        boolean free = def == null;
        if (free && !key.startsWith("livre:")) return new Result(false, 0, "Conhecimento desconhecido");
        String name = free ? key.substring("livre:".length()) : def.name();
        boolean restricted = !free && def.restricted();
        if (sheet.getKnowledge() == null) sheet.setKnowledge(new ArrayList<>());
        CharacterKnowledge k = sheet.getKnowledge().stream().filter(x -> key.equals(x.getKnowledgeKey())).findFirst().orElse(null);
        if (k == null) {
            k = CharacterKnowledge.builder().sheet(sheet).knowledgeKey(key).name(name).restricted(restricted).build();
            sheet.getKnowledge().add(k);
        }
        int target = k.getLevel() + 1;
        if (target > KnowledgeRules.MAX_LEVEL) return new Result(false, 0, name + ": já é Especialista");

        int teacher = 0;
        boolean teacherOk = false;
        StringBuilder note = new StringBuilder(name).append(": ");
        if (b.getNpcId() != null) {
            var npc = npcs.findById(b.getNpcId()).orElse(null);
            int theirLevel = sheets.findByNpcId(b.getNpcId()).map(ns -> ns.getKnowledge() == null ? 0 : ns.getKnowledge().stream()
                    .filter(x -> key.equals(x.getKnowledgeKey())).mapToInt(CharacterKnowledge::getLevel).max().orElse(0)).orElse(0);
            if (!KnowledgeRules.teacherCanTeach(theirLevel, target)) {
                note.append(b.getNpcName()).append(" só leva até o próprio nível; ");
            } else {
                var didactics = npc == null ? null : npc.getDidactics();
                int d100 = 0;
                if (didactics == null || didactics == com.tatakai.manager.npc.entity.Didactics.NONE) {
                    d100 = rolls.rollInternal(sheet, "1d100", "Didática de " + b.getNpcName(), null, ActorRole.SYSTEM).getTotal();
                }
                teacher = KnowledgeRules.teacherPoints(didactics, d100);
                teacherOk = true;
                note.append("professor ").append(b.getNpcName()).append(" +").append(teacher).append("; ");
            }
        }
        int material = b.getMaterialLevel() == null ? 0 : KnowledgeRules.materialPoints(b.getMaterialLevel(), target);
        if (material == 0 && b.getMaterialLevel() != null) note.append("material abaixo do nível; ");
        if (restricted && !teacherOk) {
            note.append("Restrito exige um Guardião; ");
            teacher = 0;
            material = 0;
        }
        int gained = teacher + material;
        var r = KnowledgeRules.apply(k.getLevel(), k.getPoints(), restricted, gained, sheet.getIntl());
        k.setLevel(r.level());
        k.setPoints(r.points());
        note.append("+").append(gained).append(" pt de estudo");
        if (r.leveled()) note.append(" → nível ").append(r.level());
        else if (r.blockedByInt()) note.append(" (pontos prontos, falta Inteligência ").append(KnowledgeRules.minInt(target)).append(")");
        else note.append(" (").append(r.points()).append("/").append(KnowledgeRules.cost(target, restricted)).append(")");
        return new Result(true, gained, note.toString());
    }
}
