# Exportar e importar fichas de NPC

## Intenção
Baixar a ficha de um NPC em arquivo e importar depois como NPC (guardar, levar para outra conta, mesa ou servidor).

## Abordagens
- **Escolhida:** mesmo `.tatakai.json`, com um bloco opcional `npc` (dados do cadastro no Mongo). Reaproveita toda a parte da ficha.
- Descartada: formato próprio de NPC (duplica o export/import da ficha).

## Desenho aprovado
- Bloco `npc`: descrição, interações, conhecimentos, specs, didática, temperamento e arte/graduação marcial da ficha simples, se houver.
- Exportar: mesmo botão e rota; passa a valer também para ficha leve (`combatReady=false`), que volta leve. Só o dono do NPC (outros 404).
- Importar: botão "Importar NPC" na aba NPCs, só Mestre. Cria NPC novo no acervo do Mestre e associa à campanha atual **oculto**.
  Importar duas vezes cria dois NPCs; nada é sobrescrito.
- Item, traço, clã, arte ou instinto ausente no catálogo de destino gera aviso, sem bloquear.
- Arquivo com bloco `npc` é recusado (400) no "Importar ficha" do jogador; arquivo sem ele é recusado no "Importar NPC".
- Mesmas validações do import atual (`.json`, ≤ 1 MB, `schemaVersion`); os textos do bloco `npc` passam pelas mesmas regras de
  `CreateNpcRequest` (tamanho, sem `<>`), porque o arquivo é entrada não confiável.
- Arquivos antigos (sem bloco `npc`) continuam importando como ficha de jogador.

## Fora do escopo
Imagem, visibilidade por seção, afinidades, agendamentos, logs.
