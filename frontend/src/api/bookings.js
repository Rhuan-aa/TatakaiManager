import client from './client';

export async function listBookings(campaignId, timeSkipId) {
  const { data } = await client.get(`/campaigns/${campaignId}/timeskips/${timeSkipId}/bookings`);
  return data;
}

// Corpo repassado inteiro (treino: trainingTarget, techniqueId, characterArtId, characterTraitId, targetLabel; Repouso: restQuality)
export async function createBooking(campaignId, timeSkipId, body) {
  const { data } = await client.post(`/campaigns/${campaignId}/timeskips/${timeSkipId}/bookings`, body);
  return data;
}

export async function cancelBooking(bookingId) {
  await client.delete(`/bookings/${bookingId}`);
}
