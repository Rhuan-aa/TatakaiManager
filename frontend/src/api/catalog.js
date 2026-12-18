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
export const listWeapons = async () => (await client.get('/catalog/weapons')).data;
export const listEquipment = async () => (await client.get('/catalog/equipment')).data;
export const listConsumables = async () => (await client.get('/catalog/consumables')).data;

export async function listSpecs() {
  const { data } = await client.get('/catalog/specs');
  return data;
}

export async function listKnowledge() {
  const { data } = await client.get('/catalog/knowledge');
  return data;
}
