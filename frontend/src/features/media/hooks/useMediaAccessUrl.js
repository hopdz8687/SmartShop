import { useQuery } from '@tanstack/react-query'
import { mediaApi } from '@/features/media/api/mediaApi'

const SIGNED_URL_STALE_TIME_MS = 8 * 60 * 1000
const SIGNED_URL_GC_TIME_MS = 9 * 60 * 1000

export function useMediaAccessUrlQuery(mediaId, enabled = true) {
  return useQuery({
    queryKey: ['media', 'access-url', mediaId],
    queryFn: async () => {
      const res = await mediaApi.getMediaAccessUrl(mediaId)
      return res?.data
    },
    enabled: Boolean(mediaId) && enabled,
    staleTime: SIGNED_URL_STALE_TIME_MS,
    gcTime: SIGNED_URL_GC_TIME_MS,
    retry: 1,
    refetchOnWindowFocus: false,
  })
}
