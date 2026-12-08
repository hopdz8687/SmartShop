import { AlertCircle, ShieldAlert } from 'lucide-react';
import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame';
import {
  MediaStatusBadge,
  MediaTypeBadge,
  MediaVisibilityBadge,
  OutboxStatusBadge,
  SnapshotProtectedBadge,
} from '@/features/admin/components/media/AdminMediaBadges';
import { useAdminMediaDetailQuery } from '@/features/admin/hooks/useAdminMedia';
import {
  formatMediaBytes,
  formatMediaDateTime,
  getMediaPurposeLabel,
  getMediaStatusMeta,
} from '@/features/admin/utils/adminMediaFormatters';

function DetailSkeleton() {
  return (
    <div className="space-y-4">
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <Skeleton className="h-10 w-full" />
        <Skeleton className="h-10 w-full" />
        <Skeleton className="h-10 w-full" />
        <Skeleton className="h-10 w-full" />
      </div>
      <Skeleton className="h-24 w-full" />
      <Skeleton className="h-20 w-full" />
    </div>
  );
}

export function AdminMediaDetailDialog({ open, mediaId, onClose }) {
  const detailQuery = useAdminMediaDetailQuery(mediaId, open);
  const rawDetail = detailQuery.data;
  const detail = rawDetail && rawDetail.id === Number(mediaId) ? rawDetail : null;
  const statusMeta = detail ? getMediaStatusMeta(detail.status) : null;

  return (
    <AdminUserModalFrame
      open={open}
      title={detail ? `Chi tiết Media #${detail.id}` : 'Chi tiết Media'}
      description="Thông tin metadata, liên kết thực thể và trạng thái hàng đợi xóa (chỉ đọc)."
      maxWidthClass="max-w-3xl"
      onClose={onClose}
    >
      <div className="mt-4 space-y-5">
        {detailQuery.isLoading || (detailQuery.isFetching && !detail) ? (
          <DetailSkeleton />
        ) : detailQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertDescription>
              {detailQuery.error?.message || 'Không thể tải chi tiết Media.'}
            </AlertDescription>
          </Alert>
        ) : detail ? (
          <>
            <section aria-label="Thông tin chung" className="space-y-2.5">
              <h3 className="text-sm font-semibold text-foreground">Thông tin chung</h3>
              <dl className="grid grid-cols-1 gap-3 rounded-xl border border-border/70 bg-muted/20 p-4 text-sm sm:grid-cols-2">
                <div>
                  <dt className="text-xs font-medium text-muted-foreground">ID</dt>
                  <dd className="mt-0.5 font-mono font-medium text-foreground">#{detail.id}</dd>
                </div>

                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Trạng thái vòng đời</dt>
                  <dd className="mt-1 space-y-1">
                    <div>
                      <MediaStatusBadge status={detail.status} />
                    </div>
                    {statusMeta?.description && (
                      <p className="text-xs text-muted-foreground">{statusMeta.description}</p>
                    )}
                  </dd>
                </div>

                <div className="sm:col-span-2">
                  <dt className="text-xs font-medium text-muted-foreground">Tên file gốc</dt>
                  <dd className="mt-0.5 break-all font-medium text-foreground">
                    {detail.originalFilename || '—'}
                  </dd>
                </div>

                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Loại Media</dt>
                  <dd className="mt-1">
                    <MediaTypeBadge mediaType={detail.mediaType} />
                  </dd>
                </div>

                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Hiển thị</dt>
                  <dd className="mt-1 flex flex-wrap items-center gap-2">
                    <MediaVisibilityBadge visibility={detail.visibility} />
                    {detail.visibility === 'PRIVATE' && (
                      <span className="inline-flex items-center gap-1 text-xs text-rose-700">
                        <ShieldAlert className="size-3.5" aria-hidden="true" />
                        Không xem trước tệp riêng tư
                      </span>
                    )}
                  </dd>
                </div>

                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Mục đích sử dụng</dt>
                  <dd className="mt-0.5 text-foreground">
                    {getMediaPurposeLabel(detail.purpose)}
                  </dd>
                </div>

                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Bảo vệ Snapshot</dt>
                  <dd className="mt-1">
                    <SnapshotProtectedBadge protectedFlag={Boolean(detail.snapshotProtected)} />
                  </dd>
                </div>

                <div>
                  <dt className="text-xs font-medium text-muted-foreground">MIME Type</dt>
                  <dd className="mt-0.5 font-mono text-xs text-foreground">
                    {detail.mimeType || '—'}
                  </dd>
                </div>

                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Dung lượng</dt>
                  <dd className="mt-0.5 font-medium text-foreground">
                    {formatMediaBytes(detail.sizeBytes)}
                  </dd>
                </div>

                <div className="sm:col-span-2">
                  <dt className="text-xs font-medium text-muted-foreground">Checksum SHA-256</dt>
                  <dd className="mt-0.5 break-all font-mono text-xs text-foreground">
                    {detail.checksumSha256 || '—'}
                  </dd>
                </div>

                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Ngày tạo</dt>
                  <dd className="mt-0.5 text-foreground">{formatMediaDateTime(detail.createdAt)}</dd>
                </div>

                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Cập nhật gần nhất</dt>
                  <dd className="mt-0.5 text-foreground">{formatMediaDateTime(detail.updatedAt)}</dd>
                </div>

                {detail.expiresAt && (
                  <div>
                    <dt className="text-xs font-medium text-muted-foreground">Thời điểm hết hạn</dt>
                    <dd className="mt-0.5 text-foreground">
                      {formatMediaDateTime(detail.expiresAt)}
                    </dd>
                  </div>
                )}

                {detail.deletedAt && (
                  <div>
                    <dt className="text-xs font-medium text-destructive">Thời điểm đã xóa</dt>
                    <dd className="mt-0.5 text-destructive">
                      {formatMediaDateTime(detail.deletedAt)}
                    </dd>
                  </div>
                )}
              </dl>
            </section>

            <section aria-label="Chủ sở hữu" className="space-y-2.5">
              <h3 className="text-sm font-semibold text-foreground">Chủ sở hữu</h3>
              {detail.owner ? (
                <dl className="grid grid-cols-1 gap-3 rounded-xl border border-border/70 bg-muted/20 p-4 text-sm sm:grid-cols-3">
                  <div>
                    <dt className="text-xs font-medium text-muted-foreground">User ID</dt>
                    <dd className="mt-0.5 font-mono text-foreground">#{detail.owner.userId}</dd>
                  </div>
                  <div>
                    <dt className="text-xs font-medium text-muted-foreground">Họ tên</dt>
                    <dd className="mt-0.5 text-foreground">{detail.owner.fullName || '—'}</dd>
                  </div>
                  <div>
                    <dt className="text-xs font-medium text-muted-foreground">Email</dt>
                    <dd className="mt-0.5 break-all text-foreground">{detail.owner.email || '—'}</dd>
                  </div>
                </dl>
              ) : (
                <p className="rounded-xl border border-dashed border-border/70 px-4 py-3 text-sm text-muted-foreground">
                  Không có thông tin chủ sở hữu (tài nguyên hệ thống hoặc đã ẩn danh).
                </p>
              )}
            </section>

            <section aria-label="Liên kết thực thể" className="space-y-2.5">
              <h3 className="text-sm font-semibold text-foreground">
                Liên kết thực thể ({detail.links?.length ?? 0})
              </h3>
              {detail.links && detail.links.length > 0 ? (
                <div className="overflow-x-auto rounded-xl border border-border/70">
                  <table className="w-full border-collapse text-left text-xs sm:text-sm">
                    <thead className="border-b border-border/70 bg-muted/40 text-xs font-semibold text-muted-foreground">
                      <tr>
                        <th className="px-3 py-2">Link ID</th>
                        <th className="px-3 py-2">Loại thực thể</th>
                        <th className="px-3 py-2">Entity ID</th>
                        <th className="px-3 py-2">Thứ tự</th>
                        <th className="px-3 py-2">Ngày gắn</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-border/60">
                      {detail.links.map((link) => (
                        <tr key={link.id}>
                          <td className="px-3 py-2 font-mono">#{link.id}</td>
                          <td className="px-3 py-2 font-medium">{link.entityType}</td>
                          <td className="px-3 py-2 font-mono">#{link.entityId}</td>
                          <td className="px-3 py-2">{link.displayOrder ?? '—'}</td>
                          <td className="px-3 py-2 text-muted-foreground">
                            {formatMediaDateTime(link.createdAt)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              ) : (
                <p className="rounded-xl border border-dashed border-border/70 px-4 py-3 text-sm text-muted-foreground">
                  Chưa có liên kết thực thể nào.
                </p>
              )}
            </section>

            <section aria-label="Hàng đợi xóa Outbox" className="space-y-2.5">
              <h3 className="text-sm font-semibold text-foreground">Hàng đợi xóa (Outbox)</h3>
              {detail.outbox ? (
                <dl className="grid grid-cols-1 gap-3 rounded-xl border border-border/70 bg-muted/20 p-4 text-sm sm:grid-cols-3">
                  <div>
                    <dt className="text-xs font-medium text-muted-foreground">Outbox ID</dt>
                    <dd className="mt-0.5 font-mono text-foreground">#{detail.outbox.id}</dd>
                  </div>
                  <div>
                    <dt className="text-xs font-medium text-muted-foreground">Trạng thái</dt>
                    <dd className="mt-1">
                      <OutboxStatusBadge status={detail.outbox.status} />
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs font-medium text-muted-foreground">Số lần thử lại</dt>
                    <dd className="mt-0.5 text-foreground">{detail.outbox.retryCount ?? 0}</dd>
                  </div>
                  <div>
                    <dt className="text-xs font-medium text-muted-foreground">Thử lại tiếp theo</dt>
                    <dd className="mt-0.5 text-foreground">
                      {formatMediaDateTime(detail.outbox.nextRetryAt)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs font-medium text-muted-foreground">Khóa xử lý đến</dt>
                    <dd className="mt-0.5 text-foreground">
                      {formatMediaDateTime(detail.outbox.lockedUntil)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs font-medium text-muted-foreground">Cập nhật outbox</dt>
                    <dd className="mt-0.5 text-foreground">
                      {formatMediaDateTime(detail.outbox.updatedAt)}
                    </dd>
                  </div>
                </dl>
              ) : (
                <p className="rounded-xl border border-dashed border-border/70 px-4 py-3 text-sm text-muted-foreground">
                  Không có bản ghi hàng đợi xóa (outbox).
                </p>
              )}
            </section>

            <section aria-label="Thông tin kỹ thuật nội bộ" className="space-y-2">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                Thông tin kỹ thuật nội bộ (chỉ đọc)
              </h3>
              <dl className="space-y-2 rounded-xl border border-border/60 bg-muted/10 p-3.5 text-xs">
                <div>
                  <dt className="font-medium text-muted-foreground">Storage Key</dt>
                  <dd className="mt-0.5 break-all font-mono text-muted-foreground">
                    {detail.storageKey || '—'}
                  </dd>
                </div>
                {detail.outbox?.lockedBy && (
                  <div>
                    <dt className="font-medium text-muted-foreground">Worker Lock Owner</dt>
                    <dd className="mt-0.5 break-all font-mono text-muted-foreground">
                      {detail.outbox.lockedBy}
                    </dd>
                  </div>
                )}
                {detail.outbox?.lastError && (
                  <div>
                    <dt className="font-medium text-destructive">Lỗi xử lý gần nhất</dt>
                    <dd className="mt-0.5 break-all font-mono text-destructive">
                      {detail.outbox.lastError}
                    </dd>
                  </div>
                )}
              </dl>
            </section>
          </>
        ) : null}

        <div className="flex justify-end border-t border-border/60 pt-3.5">
          <Button type="button" variant="outline" className="min-h-10" onClick={onClose}>
            Đóng
          </Button>
        </div>
      </div>
    </AdminUserModalFrame>
  );
}
