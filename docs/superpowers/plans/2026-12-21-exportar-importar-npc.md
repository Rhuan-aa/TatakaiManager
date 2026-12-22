# Plano — Exportar e importar fichas de NPC

Desenho: `docs/superpowers/specs/2026-12-21-exportar-importar-npc-design.md`. Reaproveita `SheetExportService` (F7, AGENTS §20).

## Backend (TDD em `SheetExportServiceTest`)

1. `SheetExportFile` (continua `schemaVersion` 1, tudo opcional para arquivos antigos):
   - novo bloco `NpcData npc` = `{description, knowledge[NpcDetailDto], specs[NpcDetailDto], interactions[NpcInteractionDto],
     didactics, temperament, combatReady}` (reusa os DTOs de request do NPC).
   - `List<KnowledgeData> knowledge` = `{key, name, restricted, level, points}` (Conhecimentos da ficha; antes não saíam).
   - `TraitData.kind` (`TRAIT|SPEC`; antes a Spec voltava como traço).
2. Exportar: sem `requireCombatReady` (ficha leve exporta e volta leve). Ficha de NPC leva o bloco `npc` lido do Mongo.
   `knowledge` some com a seção KNOWLEDGE oculta pelo Mestre (jogador).
3. Importar ficha (jogador): arquivo com `npc` → 400. Corpo atual extraído em `fill(sheet, file, warnings)` +
   `saveChildren(saved, file, warnings)` para o NPC reusar. `kind` desconhecido vira `TRAIT`; Spec não consulta o catálogo de traços.
   Conhecimento inválido (chave/nome vazio ou longo demais) é ignorado com aviso; nível 0..4, pontos ≥ 0.
4. `importNpc(campaignId, bytes, filename, requesterId)`: só Mestre (403); `parse`; sem `npc` → 400; monta `CreateNpcRequest`
   (nome = nome da ficha) e valida com `jakarta.validation.Validator` (violação → 400) **antes** de gravar algo;
   `npcService.create` → pega a ficha do NPC → `fill` + `combatReady` do arquivo (ausente = true) → `saveChildren` →
   `npcService.associate` + `setVisibility(false)` (entra oculto) → log `BUILD/IMPORT` → `NpcImportResponse {npcId, sheetId, warnings}`.
5. Rota `POST /campaigns/{cid}/npcs/import` (multipart `file`, 201) em `SheetExportController`.

## Frontend
- `api/characterSheets.js`: `importNpc(campaignId, file)`.
- `NpcSection`: botão "Importar NPC" (Mestre) ao lado de "Associar do acervo"; recarrega a lista (`listCampaignNpcs`) e mostra avisos.
- `NpcSheetPanel` (ficha leve): botão "Exportar JSON" para o dono (a ficha pronta já tem o botão no `CharacterSheetView`).

## Verificação
`./mvnw test`, `npm run build`, `npm run lint`; AGENTS §20 atualizado.
