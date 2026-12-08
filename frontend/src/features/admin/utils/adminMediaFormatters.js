const BYTE_UNITS = ['B', 'KB', 'MB', 'GB', 'TB'];

const DEFAULT_BADGE_CLASS =
  'inline-flex items-center rounded-full border border-slate-200 bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700';

export const TRACKED_BYTES_DISCLAIMER =
  'Dung lượng hiển thị được tính từ metadata media đã theo dõi trong cơ sở dữ liệu (totalTrackedBytes / activeTrackedBytes), không phải dung lượng thực tế trực tiếp trên Cloudflare R2.';

export function formatMediaBytes(bytes) {
  if (bytes === null || bytes === undefined || bytes === '') {
    return '—';
  }
  const numeric = Number(bytes);
  if (!Number.isFinite(numeric) || numeric < 0) {
    return '—';
  }
  if (numeric === 0) {
    return '0 B';
  }

  const unitIndex = Math.min(
    Math.floor(Math.log(numeric) / Math.log(1024)),
    BYTE_UNITS.length - 1,
  );
  const value = numeric / 1024 ** unitIndex;
  const formatted = unitIndex === 0 ? String(Math.round(value)) : value.toFixed(value >= 100 ? 0 : value >= 10 ? 1 : 2);
  return `${formatted} ${BYTE_UNITS[unitIndex]}`;
}

export function formatMediaDateTime(value) {
  if (!value) {
    return '—';
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return '—';
  }
  return new Intl.DateTimeFormat('vi-VN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  }).format(date);
}

export const MEDIA_STATUS_META = {
  UPLOADING: {
    label: 'Đang tải lên',
    description: 'Đã cấp quyền tải lên, đang chờ hoàn tất tải lên R2.',
    badgeClass:
      'inline-flex items-center rounded-full border border-sky-200 bg-sky-50 px-2.5 py-0.5 text-xs font-medium text-sky-700',
  },
  PENDING_ATTACH: {
    label: 'Chờ gắn kết',
    description: 'Đã tải lên thành công nhưng chưa gắn vào thực thể nghiệp vụ.',
    badgeClass:
      'inline-flex items-center rounded-full border border-amber-200 bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-700',
  },
  ATTACHED: {
    label: 'Đang sử dụng',
    description: 'Đang được liên kết và sử dụng bởi thực thể nghiệp vụ.',
    badgeClass:
      'inline-flex items-center rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-0.5 text-xs font-medium text-emerald-700',
  },
  RETAINED: {
    label: 'Giữ lại (Snapshot)',
    description: 'Đã tách khỏi thực thể chính nhưng vẫn được bảo vệ bởi snapshot lịch sử, không bị xóa.',
    badgeClass:
      'inline-flex items-center rounded-full border border-violet-200 bg-violet-50 px-2.5 py-0.5 text-xs font-medium text-violet-700',
  },
  PENDING_DELETE: {
    label: 'Chờ xóa',
    description: 'Không còn tham chiếu hoạt động, đang chờ worker xóa trên R2 qua outbox.',
    badgeClass:
      'inline-flex items-center rounded-full border border-orange-200 bg-orange-50 px-2.5 py-0.5 text-xs font-medium text-orange-700',
  },
  DELETED: {
    label: 'Đã xóa',
    description: 'Đã xử lý xóa hoàn tất.',
    badgeClass:
      'inline-flex items-center rounded-full border border-slate-200 bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-600',
  },
};

export const MEDIA_TYPE_META = {
  IMAGE: {
    label: 'Hình ảnh',
    badgeClass:
      'inline-flex items-center rounded-full border border-indigo-200 bg-indigo-50 px-2.5 py-0.5 text-xs font-medium text-indigo-700',
  },
  VIDEO: {
    label: 'Video',
    badgeClass:
      'inline-flex items-center rounded-full border border-fuchsia-200 bg-fuchsia-50 px-2.5 py-0.5 text-xs font-medium text-fuchsia-700',
  },
};

export const MEDIA_VISIBILITY_META = {
  PUBLIC: {
    label: 'Công khai',
    badgeClass:
      'inline-flex items-center rounded-full border border-teal-200 bg-teal-50 px-2.5 py-0.5 text-xs font-medium text-teal-700',
  },
  PRIVATE: {
    label: 'Riêng tư',
    badgeClass:
      'inline-flex items-center rounded-full border border-rose-200 bg-rose-50 px-2.5 py-0.5 text-xs font-medium text-rose-700',
  },
};

export const MEDIA_PURPOSE_META = {
  USER_AVATAR: { label: 'Ảnh đại diện người dùng' },
  STORE_LOGO: { label: 'Logo cửa hàng' },
  STORE_COVER: { label: 'Ảnh bìa cửa hàng' },
  PRODUCT_IMAGE: { label: 'Ảnh sản phẩm' },
  PRODUCT_REVIEW: { label: 'Media đánh giá sản phẩm' },
  STORE_REVIEW: { label: 'Media đánh giá cửa hàng' },
  RETURN_EVIDENCE: { label: 'Bằng chứng trả hàng' },
  VIDEO_SHOPPING: { label: 'Video mua sắm' },
  CHAT_MEDIA: { label: 'Media tin nhắn' },
  SOCIAL_POST: { label: 'Media bài viết cộng đồng' },
  SOCIAL_COMMENT: { label: 'Media bình luận bài viết' },
  VIDEO_COMMENT: { label: 'Media bình luận video' },
};

export const MEDIA_DELETE_OUTBOX_STATUS_META = {
  PENDING: {
    label: 'Chờ xử lý',
    description: 'Đang chờ worker nhận và thực thi xóa.',
    badgeClass:
      'inline-flex items-center rounded-full border border-amber-200 bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-700',
  },
  PROCESSING: {
    label: 'Đang xử lý',
    description: 'Worker đang giữ lease và thực thi xóa trên R2.',
    badgeClass:
      'inline-flex items-center rounded-full border border-sky-200 bg-sky-50 px-2.5 py-0.5 text-xs font-medium text-sky-700',
  },
  DONE: {
    label: 'Hoàn tất',
    description: 'Đã xóa thành công trên R2 hoặc đã hoàn tất đối soát.',
    badgeClass:
      'inline-flex items-center rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-0.5 text-xs font-medium text-emerald-700',
  },
  FAILED: {
    label: 'Thất bại',
    description: 'Đã vượt quá số lần thử tự động, cần Admin kiểm tra và retry thủ công.',
    badgeClass:
      'inline-flex items-center rounded-full border border-red-200 bg-red-50 px-2.5 py-0.5 text-xs font-medium text-red-700',
  },
};

export function getMediaStatusMeta(status) {
  return (
    MEDIA_STATUS_META[status] || {
      label: status || 'Không xác định',
      description: '',
      badgeClass: DEFAULT_BADGE_CLASS,
    }
  );
}

export function getMediaTypeMeta(mediaType) {
  return (
    MEDIA_TYPE_META[mediaType] || {
      label: mediaType || 'Không xác định',
      badgeClass: DEFAULT_BADGE_CLASS,
    }
  );
}

export function getMediaVisibilityMeta(visibility) {
  return (
    MEDIA_VISIBILITY_META[visibility] || {
      label: visibility || 'Không xác định',
      badgeClass: DEFAULT_BADGE_CLASS,
    }
  );
}

export function getMediaPurposeLabel(purpose) {
  return MEDIA_PURPOSE_META[purpose]?.label || purpose || 'Không xác định';
}

export function getOutboxStatusMeta(status) {
  return (
    MEDIA_DELETE_OUTBOX_STATUS_META[status] || {
      label: status || 'Không xác định',
      description: '',
      badgeClass: DEFAULT_BADGE_CLASS,
    }
  );
}
