import client from './client';

const base = (campaignId) => (campaignId ? `/campaigns/${campaignId}/catalog` : '/catalog');
const q = (campaignId) => (campaignId ? { params: { campaignId } } : undefined);

export async function getCatalogPermissions() {
  const { data } = await client.get('/catalog/permissions');
  return data;
}

export async function listTraits(campaignId) {
  const { data } = await client.get('/catalog/traits', q(campaignId));
  return data;
}

export async function createTrait(campaignId, body) {
  const { data } = await client.post(`${base(campaignId)}/traits`, body);
  return data;
}

export async function updateTrait(id, body) {
  const { data } = await client.put(`/catalog/traits/${id}`, body);
  return data;
}

export async function deleteTrait(id) {
  const { data } = await client.delete(`/catalog/traits/${id}`);
  return data;
}

export async function listClans(campaignId) {
  const { data } = await client.get('/catalog/clans', q(campaignId));
  return data;
}

export async function createClan(campaignId, body) {
  const { data } = await client.post(`${base(campaignId)}/clans`, body);
  return data;
}

export async function updateClan(id, body) {
  const { data } = await client.put(`/catalog/clans/${id}`, body);
  return data;
}

export async function deleteClan(id) {
  const { data } = await client.delete(`/catalog/clans/${id}`);
  return data;
}

export async function importCatalog(campaignId, body) {
  const { data } = await client.post(`${base(campaignId)}/import`, body);
  return data;
}

export async function listArts(campaignId) {
  const { data } = await client.get('/catalog/arts', q(campaignId));
  return data;
}

export async function getArt(id) {
  const { data } = await client.get(`/catalog/arts/${id}`);
  return data;
}

export async function deleteArt(id) {
  const { data } = await client.delete(`/catalog/arts/${id}`);
  return data;
}

export async function createArt(campaignId, body) {
  const { data } = await client.post(`${base(campaignId)}/arts`, body);
  return data;
}

export async function updateArt(id, body) {
  const { data } = await client.put(`/catalog/arts/${id}`, body);
  return data;
}

export async function submitArt(id) {
  const { data } = await client.post(`/catalog/arts/${id}/submit`);
  return data;
}

export async function reviewArt(id, { approved, reason }) {
  const { data } = await client.post(`/catalog/arts/${id}/review`, { approved, reason });
  return data;
}

export async function listModules() {
  const { data } = await client.get('/catalog/modules');
  return data;
}

export async function checkAssembly(body) {
  const { data } = await client.post('/catalog/assembly/check', body);
  return data;
}
// Catálogos estáticos de combate (§42–§44)
// Com campaignId a lista inclui os itens criados pelo Mestre naquela campanha.
const withCampaign = (campaignId) => ({ params: campaignId ? { campaignId } : {} });
export const listWeapons = async (campaignId) => (await client.get('/catalog/weapons', withCampaign(campaignId))).data;
export const listEquipment = async (campaignId) => (await client.get('/catalog/equipment', withCampaign(campaignId))).data;
export const listConsumables = async (campaignId) => (await client.get('/catalog/consumables', withCampaign(campaignId))).data;

const customBase = (cid) => `/campaigns/${cid}/catalog/custom-items`;
export const listCustomItems = async (cid) => (await client.get(customBase(cid))).data;
export const createCustomItem = async (cid, kind, def) => (await client.post(customBase(cid), { kind, def })).data;
export const updateCustomItem = async (cid, id, kind, def) => (await client.put(`${customBase(cid)}/${id}`, { kind, def })).data;
export const deleteCustomItem = async (cid, id) => { await client.delete(`${customBase(cid)}/${id}`); };

/** Specs do livro e, com a campanha, as criadas pelo Mestre. */
export async function listSpecs(campaignId) {
  const [{ data: book }, mine] = await Promise.all([client.get('/catalog/specs'), campaignId ? listCustomItems(campaignId) : []]);
  const data = [...book, ...mine.filter((i) => i.kind === 'SPEC').map((i) => ({ ...i.def, id: i.id, custom: true }))];
  return data;
}

export async function listKnowledge() {
  const { data } = await client.get('/catalog/knowledge');
  return data;
}
