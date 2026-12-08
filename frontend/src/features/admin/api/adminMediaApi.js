import { apiClient } from '@/services/apiClient';

function cleanParams(params = {}) {
  const cleaned = {};
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') {
      cleaned[key] = value;
    }
  }
  return cleaned;
}

function assertValidPositiveId(value, fieldName) {
  const parsed = Number(value);
  if (!Number.isInteger(parsed) || parsed <= 0) {
    throw new Error(`Invalid ${fieldName}: expected a positive integer.`);
  }
  return parsed;
}

export const adminMediaApi = {
  getStats: async () => {
    const { data } = await apiClient.get('/admin/media/stats');
    return data;
  },

  getMediaList: async (params = {}) => {
    const {
      page = 0,
      size = 20,
      sort,
      status,
      purpose,
      mediaType,
      visibility,
      snapshotProtected,
      ownerUserId,
      keyword,
    } = params;

    const queryParams = cleanParams({
      page,
      size,
      sort,
      status,
      purpose,
      mediaType,
      visibility,
      snapshotProtected,
      ownerUserId,
      keyword,
    });

    const { data } = await apiClient.get('/admin/media', { params: queryParams });
    return data;
  },

  getMediaDetail: async (mediaId) => {
    const validId = assertValidPositiveId(mediaId, 'mediaId');
    const { data } = await apiClient.get(`/admin/media/${validId}`);
    return data;
  },

  getOutboxList: async (params = {}) => {
    const {
      page = 0,
      size = 20,
      sort,
      status,
      mediaId,
      outboxId,
    } = params;

    const queryParams = cleanParams({
      page,
      size,
      sort,
      status,
      mediaId,
      outboxId,
    });

    const { data } = await apiClient.get('/admin/media/outbox', { params: queryParams });
    return data;
  },

  retryOutbox: async (outboxId) => {
    const validId = assertValidPositiveId(outboxId, 'outboxId');
    const { data } = await apiClient.post(`/admin/media/outbox/${validId}/retry`);
    return data;
  },
};
