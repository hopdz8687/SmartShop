import {
  getMediaStatusMeta,
  getMediaTypeMeta,
  getMediaVisibilityMeta,
  getOutboxStatusMeta,
} from '@/features/admin/utils/adminMediaFormatters';

export function MediaStatusBadge({ status }) {
  const meta = getMediaStatusMeta(status);
  return <span className={meta.badgeClass}>{meta.label}</span>;
}

export function MediaTypeBadge({ mediaType }) {
  const meta = getMediaTypeMeta(mediaType);
  return <span className={meta.badgeClass}>{meta.label}</span>;
}

export function MediaVisibilityBadge({ visibility }) {
  const meta = getMediaVisibilityMeta(visibility);
  return <span className={meta.badgeClass}>{meta.label}</span>;
}

export function OutboxStatusBadge({ status }) {
  const meta = getOutboxStatusMeta(status);
  return <span className={meta.badgeClass}>{meta.label}</span>;
}

export function SnapshotProtectedBadge({ protectedFlag }) {
  if (protectedFlag) {
    return (
      <span className="inline-flex items-center rounded-full border border-violet-200 bg-violet-50 px-2.5 py-0.5 text-xs font-medium text-violet-700">
        Được bảo vệ
      </span>
    );
  }
  return (
    <span className="inline-flex items-center rounded-full border border-slate-200 bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-600">
      Không
    </span>
  );
}
