export const MEDIA_MAX_IMAGE_BYTES = 5 * 1024 * 1024
export const MEDIA_MAX_VIDEO_BYTES = 50 * 1024 * 1024

export const MEDIA_PURPOSES = [
  'USER_AVATAR',
  'STORE_LOGO',
  'STORE_COVER',
  'PRODUCT_IMAGE',
  'PRODUCT_REVIEW',
  'STORE_REVIEW',
  'RETURN_EVIDENCE',
  'VIDEO_SHOPPING',
  'VIDEO_COMMENT',
  'CHAT_MEDIA',
  'SOCIAL_POST',
  'SOCIAL_COMMENT',
]

const IMAGE_ONLY_PURPOSES = new Set([
  'USER_AVATAR',
  'STORE_LOGO',
  'STORE_COVER',
  'PRODUCT_IMAGE',
])

const VIDEO_ONLY_PURPOSES = new Set(['VIDEO_SHOPPING'])

const VIDEO_SUPPORTED_PURPOSES = new Set([
  'PRODUCT_REVIEW',
  'STORE_REVIEW',
  'RETURN_EVIDENCE',
  'VIDEO_SHOPPING',
  'VIDEO_COMMENT',
  'CHAT_MEDIA',
  'SOCIAL_POST',
  'SOCIAL_COMMENT',
])

const IMAGE_MIME_TYPES = new Set(['image/jpeg', 'image/jpg', 'image/png', 'image/webp'])
const VIDEO_MIME_TYPES = new Set(['video/mp4', 'video/webm'])
const IMAGE_EXTENSIONS = new Set(['jpg', 'jpeg', 'png', 'webp'])
const VIDEO_EXTENSIONS = new Set(['mp4', 'webm'])

export function isValidMediaPurpose(purpose) {
  return MEDIA_PURPOSES.includes(purpose)
}

export function purposeSupportsVideo(purpose) {
  return VIDEO_SUPPORTED_PURPOSES.has(purpose)
}

export function getDefaultAcceptForPurpose(purpose) {
  if (VIDEO_ONLY_PURPOSES.has(purpose)) {
    return 'video/mp4,video/webm,.mp4,.webm'
  }
  if (purposeSupportsVideo(purpose)) {
    return 'image/jpeg,image/png,image/webp,video/mp4,video/webm,.jpg,.jpeg,.png,.webp,.mp4,.webm'
  }
  return 'image/jpeg,image/png,image/webp,.jpg,.jpeg,.png,.webp'
}

export function formatMediaFileSize(bytes) {
  if (typeof bytes !== 'number' || Number.isNaN(bytes) || bytes < 0) return '—'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

function getFileExtension(filename) {
  if (!filename || typeof filename !== 'string') return ''
  const idx = filename.lastIndexOf('.')
  if (idx < 0 || idx === filename.length - 1) return ''
  return filename.slice(idx + 1).toLowerCase()
}

function detectClientMediaType(file) {
  const mime = (file?.type || '').trim().toLowerCase()
  const ext = getFileExtension(file?.name)

  if (mime && mime !== 'application/octet-stream') {
    if (IMAGE_MIME_TYPES.has(mime)) {
      if (ext && VIDEO_EXTENSIONS.has(ext)) return null
      return 'IMAGE'
    }
    if (VIDEO_MIME_TYPES.has(mime)) {
      if (ext && IMAGE_EXTENSIONS.has(ext)) return null
      return 'VIDEO'
    }
    return null
  }

  if (IMAGE_EXTENSIONS.has(ext)) return 'IMAGE'
  if (VIDEO_EXTENSIONS.has(ext)) return 'VIDEO'
  return null
}

export function validateMediaFile(file, purpose) {
  if (!isValidMediaPurpose(purpose)) {
    return {
      valid: false,
      errorCode: 'MEDIA_INVALID_PURPOSE',
      message: 'Mục đích tải tệp lên không hợp lệ.',
    }
  }

  if (!file || typeof file.size !== 'number' || file.size <= 0) {
    return {
      valid: false,
      errorCode: 'MEDIA_EMPTY_FILE',
      message: 'Tệp rỗng hoặc không hợp lệ.',
    }
  }

  const mediaType = detectClientMediaType(file)
  if (!mediaType) {
    return {
      valid: false,
      errorCode: 'MEDIA_UNSUPPORTED_FORMAT',
      message: VIDEO_ONLY_PURPOSES.has(purpose)
        ? 'Định dạng không được hỗ trợ. Chỉ chấp nhận video MP4 hoặc WebM.'
        : purposeSupportsVideo(purpose)
          ? 'Định dạng không được hỗ trợ. Chỉ chấp nhận ảnh JPG, PNG, WebP hoặc video MP4, WebM.'
          : 'Định dạng không được hỗ trợ. Chỉ chấp nhận ảnh JPG, PNG, WebP.',
    }
  }

  if (mediaType === 'VIDEO' && IMAGE_ONLY_PURPOSES.has(purpose)) {
    return {
      valid: false,
      errorCode: 'MEDIA_PURPOSE_TYPE_MISMATCH',
      message: 'Mục đích này chỉ hỗ trợ tải lên hình ảnh (JPG, PNG, WebP).',
    }
  }

  if (mediaType !== 'VIDEO' && VIDEO_ONLY_PURPOSES.has(purpose)) {
    return {
      valid: false,
      errorCode: 'MEDIA_PURPOSE_TYPE_MISMATCH',
      message: 'Video Shopping chỉ hỗ trợ tệp video MP4 hoặc WebM.',
    }
  }

  const maxBytes = mediaType === 'IMAGE' ? MEDIA_MAX_IMAGE_BYTES : MEDIA_MAX_VIDEO_BYTES
  if (file.size > maxBytes) {
    return {
      valid: false,
      errorCode: 'MEDIA_FILE_TOO_LARGE',
      message:
        mediaType === 'IMAGE'
          ? 'Dung lượng ảnh vượt quá giới hạn tối đa 5 MB.'
          : 'Dung lượng video vượt quá giới hạn tối đa 50 MB.',
    }
  }

  return { valid: true, mediaType }
}

const MEDIA_ERROR_MESSAGES = {
  MEDIA_EMPTY_FILE: 'Tệp tải lên không được rỗng.',
  MEDIA_UNSUPPORTED_FORMAT: 'Định dạng tệp không được hỗ trợ.',
  MEDIA_MIME_MISMATCH: 'Nội dung tệp không khớp với định dạng khai báo.',
  MEDIA_PURPOSE_TYPE_MISMATCH: 'Loại tệp không phù hợp với mục đích sử dụng.',
  MEDIA_FILE_TOO_LARGE: 'Dung lượng tệp vượt quá giới hạn cho phép (5 MB cho ảnh, 50 MB cho video).',
  MEDIA_QUOTA_EXCEEDED: 'Bạn đã đạt giới hạn tệp tạm (tối đa 20 tệp hoặc 150 MB).',
  MEDIA_UPLOAD_LEASE_EXPIRED: 'Phiên tải lên đã hết hạn. Vui lòng thử lại.',
  MEDIA_STORAGE_UPLOAD_FAILED: 'Không thể lưu tệp lên hệ thống lưu trữ. Vui lòng thử lại.',
  MEDIA_STORAGE_NOT_CONFIGURED: 'Hệ thống lưu trữ Media hiện chưa được cấu hình.',
  UNAUTHORIZED: 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
  NETWORK_ERROR: 'Không thể kết nối tới máy chủ. Vui lòng kiểm tra kết nối mạng.',
}

export function mapMediaUploadErrorMessage(error, fallback = 'Tải tệp lên thất bại. Vui lòng thử lại.') {
  const code = error?.errorCode || error?.response?.data?.errorCode
  if (code && MEDIA_ERROR_MESSAGES[code]) {
    return MEDIA_ERROR_MESSAGES[code]
  }
  const status = error?.status || error?.response?.status
  if (status === 401) return MEDIA_ERROR_MESSAGES.UNAUTHORIZED
  if (status === 413) return MEDIA_ERROR_MESSAGES.MEDIA_FILE_TOO_LARGE
  if (status >= 500) return 'Máy chủ đang gặp sự cố khi xử lý tệp. Vui lòng thử lại sau.'
  return error?.message || error?.response?.data?.message || fallback
}
