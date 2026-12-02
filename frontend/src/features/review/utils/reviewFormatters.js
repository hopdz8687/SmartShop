export const REVIEW_MEDIA_FILTERS = [
  { value: 'ALL', label: 'Tất cả' },
  { value: 'IMAGE', label: 'Có hình ảnh' },
  { value: 'VIDEO', label: 'Có video' },
  { value: 'IMAGE_AND_VIDEO', label: 'Ảnh & Video' },
]

export function formatReviewDate(isoString) {
  if (!isoString) return ''
  try {
    const date = new Date(isoString)
    if (Number.isNaN(date.getTime())) return ''
    return new Intl.DateTimeFormat('vi-VN', {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    }).format(date)
  } catch {
    return ''
  }
}

export function getAuthorInitials(name) {
  if (!name || typeof name !== 'string') return 'KH'
  const parts = name.trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) return 'KH'
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase()
}

export function formatAverageRating(value) {
  if (typeof value !== 'number' || Number.isNaN(value)) return '0.0'
  return value.toFixed(1)
}
