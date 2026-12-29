import client from './client';

export async function createSheet(campaignId, body) {
  const { data } = await client.post(`/campaigns/${campaignId}/character-sheets`, body);
  return data;
}

// O que já foi visto aparece na hora e é revalidado em seguida. Só em memória; o logout recarrega a página.
const lists = new Map();
const sheetsById = new Map();
const images = new Map(); // "sheetId|kind" -> { tag, url }

export const peekSheets = (campaignId) => lists.get(campaignId);
export const peekSheet = (sheetId) => sheetsById.get(sheetId);
export const dropSheet = (sheetId) => sheetsById.delete(sheetId);
export const peekSheetImage = (sheetId, kind) => images.get(`${sheetId}|${kind}`)?.url ?? null;

export async function listSheets(campaignId) {
  const { data } = await client.get(`/campaigns/${campaignId}/character-sheets`);
  lists.set(campaignId, data);
  return data;
}

export async function getSheet(sheetId) {
  const { data } = await client.get(`/character-sheets/${sheetId}`);
  // ficha em construção não vai para o cache: velha, ela reabriria o assistente
  if (data.buildStatus === 'IN_BUILD') sheetsById.delete(sheetId);
  else sheetsById.set(sheetId, data);
  return data;
}

export async function updateSheet(sheetId, body) {
  const { data } = await client.put(`/character-sheets/${sheetId}`, body);
  return data;
}

export async function submitSheet(sheetId) {
  const { data } = await client.post(`/character-sheets/${sheetId}/submit`);
  return data;
}

export async function approveSheet(sheetId, { approved, reason }) {
  const { data } = await client.post(`/character-sheets/${sheetId}/approve`, { approved, reason });
  return data;
}

export async function updateResources(sheetId, body) {
  const { data } = await client.patch(`/character-sheets/${sheetId}/resources`, body);
  return data;
}

export async function gmAdjust(sheetId, body) {
  const { data } = await client.post(`/character-sheets/${sheetId}/gm-adjustments`, body);
  return data;
}

export async function rollDice(sheetId, { expression, purpose, channel, campaignId, customChannelId, advantage, separate }) {
  const { data } = await client.post(`/character-sheets/${sheetId}/rolls`, { expression, purpose, channel, campaignId, customChannelId, advantage, separate });
  return data;
}

export async function getSheetActivityLog(sheetId) {
  const { data } = await client.get(`/character-sheets/${sheetId}/activity-log`);
  return data;
}

export async function getCampaignActivityLog(campaignId, { sheetId, category, from, to } = {}) {
  const params = Object.fromEntries(
    Object.entries({ sheetId, category, from, to }).filter(([, v]) => v !== undefined && v !== null && v !== ''),
  );
  const { data } = await client.get(`/campaigns/${campaignId}/activity-log`, { params });
  return data;
}

// Ficha aleatória configurável do Mestre (§51.9)
export async function createRandomGmSheet(campaignId, body) {
  const { data } = await client.post(`/campaigns/${campaignId}/gm-sheets/random`, body);
  return data;
}

// Ficha instantânea do Mestre (§26.11): vira um NPC só com ficha, fora da Agenda.
export async function createGmSheet(campaignId, sheet, visible) {
  const { data } = await client.post(`/campaigns/${campaignId}/gm-sheets`, { sheet, visible });
  return data;
}

export async function createNpcSheet(npcId, body) {
  const { data } = await client.post(`/npcs/${npcId}/sheet`, body);
  return data;
}

export async function getNpcSheet(npcId) {
  const { data } = await client.get(`/npcs/${npcId}/sheet`);
  return data;
}

export async function getCampaignNpcSheet(campaignId, npcId) {
  const { data } = await client.get(`/campaigns/${campaignId}/npcs/${npcId}/sheet`);
  return data;
}

export async function getNpcSheetVisibility(campaignId, npcId) {
  const { data } = await client.get(`/campaigns/${campaignId}/npcs/${npcId}/sheet/visibility`);
  return data;
}

export async function setNpcSheetVisibility(campaignId, npcId, { section, visible }) {
  const { data } = await client.patch(`/campaigns/${campaignId}/npcs/${npcId}/sheet/visibility`, { section, visible });
  return data;
}

export async function updateNpcSheetVisibility(campaignId, npcId, sections) {
  const { data } = await client.put(`/campaigns/${campaignId}/npcs/${npcId}/sheet/visibility`, { sections });
  return data;
}

export async function getNpcSheetMartial(campaignId, npcId) {
  const { data } = await client.get(`/campaigns/${campaignId}/npcs/${npcId}/sheet/martial`);
  return data;
}

export async function exportSheet(sheetId, fallbackName = 'ficha') {
  const res = await client.get(`/character-sheets/${sheetId}/export`, { responseType: 'blob' });
  const cd = res.headers['content-disposition'] ?? '';
  // filename* (RFC 5987) primeiro: o filename= simples pode vir codificado em RFC 2047
  const m = /filename\*=UTF-8''([^;]+)/i.exec(cd) ?? /filename="?([^";]+)"?/i.exec(cd);
  const name = m ? decodeURIComponent(m[1]) : `${fallbackName}.tatakai.json`;
  const url = URL.createObjectURL(res.data);
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  a.click();
  URL.revokeObjectURL(url);
}

export async function importSheet(campaignId, file) {
  const form = new FormData();
  form.append('file', file);
  const { data } = await client.post(`/campaigns/${campaignId}/character-sheets/import`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });
  return data;
}

export async function importNpc(campaignId, file) {
  const form = new FormData();
  form.append('file', file);
  const { data } = await client.post(`/campaigns/${campaignId}/npcs/import`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });
  return data;
}

export async function importIntoNpc(npcId, file) {
  const form = new FormData();
  form.append('file', file);
  const { data } = await client.post(`/npcs/${npcId}/sheet/import`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });
  return data;
}

// Visibilidade das seções da ficha de um jogador para os outros jogadores (Mestre e dono sempre veem).
export async function getSheetVisibility(campaignId, userId) {
  const { data } = await client.get(`/campaigns/${campaignId}/members/${userId}/sheet/visibility`);
  return data;
}

export async function setSheetVisibility(campaignId, userId, section, hidden) {
  const { data } = await client.patch(`/campaigns/${campaignId}/members/${userId}/sheet/visibility`, { section, hidden });
  return data;
}

/**
 * kind: 'PORTRAIT' | 'FULL_BODY'. Object URL compartilhado entre as telas: quem usa não revoga.
 * O navegador guarda os bytes e revalida por ETag, então imagem igual não é baixada de novo.
 */
export async function getSheetImageUrl(sheetId, kind) {
  const res = await client.get(`/character-sheets/${sheetId}/images/${kind}`, { responseType: 'blob' });
  const key = `${sheetId}|${kind}`;
  const tag = res.headers.etag;
  const hit = images.get(key);
  if (hit && tag && hit.tag === tag) return hit.url;
  // ponytail: a URL antiga não é revogada (outra tela pode estar usando); vaza só quando a imagem muda
  const url = URL.createObjectURL(res.data);
  images.set(key, { tag, url });
  return url;
}

export async function uploadSheetImage(sheetId, kind, file) {
  const form = new FormData();
  form.append('file', file);
  await client.post(`/character-sheets/${sheetId}/images/${kind}`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });
}

export async function deleteSheetImage(sheetId, kind) {
  await client.delete(`/character-sheets/${sheetId}/images/${kind}`);
  images.delete(`${sheetId}|${kind}`);
}

/** Liga/desliga Cansaço e PS na ficha de NPC (só o dono do NPC). */
export async function setNpcTracking(npcId, enabled) {
  const { data } = await client.patch(`/npcs/${npcId}/sheet/tracking`, { enabled });
  return data;
}

/** Ferimento desenhado no boneco (§53.3). body: { part, type, geometry, severity, injury? } */
export async function addWound(sheetId, body) {
  const { data } = await client.post(`/character-sheets/${sheetId}/wounds`, body);
  return data;
}

export async function removeWound(sheetId, woundId) {
  const { data } = await client.delete(`/character-sheets/${sheetId}/wounds/${woundId}`);
  return data;
}

/** Usa um consumível fora de combate (§54). `option` só no Kit de Cutman: 'HP' | 'WOUNDS'. */
export async function consumeItem(sheetId, itemId, option) {
  const { data } = await client.post(`/character-sheets/${sheetId}/inventory/${itemId}/use`, option ? { option } : {});
  return data;
}

export async function deleteSheet(sheetId) {
  await client.delete(`/character-sheets/${sheetId}`);
}

export async function listChangeRequests(sheetId) {
  const { data } = await client.get(`/character-sheets/${sheetId}/change-requests`);
  return data;
}

export async function proposeChanges(sheetId, changes) {
  const { data } = await client.post(`/character-sheets/${sheetId}/change-requests`, { changes });
  return data;
}

export async function reviewChanges(sheetId, requestId, { approved, note }) {
  const { data } = await client.post(`/character-sheets/${sheetId}/change-requests/${requestId}/review`, { approved, note });
  return data;
}

export async function cancelChanges(sheetId, requestId) {
  await client.delete(`/character-sheets/${sheetId}/change-requests/${requestId}`);
}

export async function moveItem(sheetId, itemId, { location, containerId = null, swapWithId = null }) {
  const { data } = await client.patch(`/character-sheets/${sheetId}/inventory/${itemId}/location`, { location, containerId, swapWithId });
  return data;
}

export async function runTraitAction(sheetId, characterTraitId, body) {
  const { data } = await client.post(`/character-sheets/${sheetId}/traits/${characterTraitId}/use`, body);
  return data;
}
