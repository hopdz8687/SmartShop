import { useEffect, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Eye,
  Inbox,
  Loader2,
  RefreshCw,
  RotateCcw,
} from 'lucide-react';
import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Skeleton } from '@/components/ui/skeleton';
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame';
import {
  MediaVisibilityBadge,
  OutboxStatusBadge,
} from '@/features/admin/components/media/AdminMediaBadges';
import {
  useAdminMediaOutboxQuery,
  useRetryAdminMediaOutboxMutation,
} from '@/features/admin/hooks/useAdminMedia';
import {
  formatMediaDateTime,
  getMediaPurposeLabel,
  getOutboxStatusMeta,
  MEDIA_DELETE_OUTBOX_STATUS_META,
} from '@/features/admin/utils/adminMediaFormatters';

const PAGE_SIZE = 20;

const SELECT_CLASS =
  'h-9 w-full rounded-md border border-input bg-background px-3 text-sm text-foreground shadow-xs outline-none transition-colors focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50';

function parsePositiveIdInput(rawValue) {
  const trimmed = rawValue.trim();
  if (!trimmed) {
    return { valid: true, value: undefined };
  }
  if (!/^\d+$/.test(trimmed)) {
    return { valid: false, value: undefined };
  }
  const parsed = Number(trimmed);
  if (!Number.isInteger(parsed) || parsed <= 0) {
    return { valid: false, value: undefined };
  }
  return { valid: true, value: parsed };
}

function OutboxSkeletonRows() {
  return (
    <div className="space-y-3 p-4">
      {Array.from({ length: 6 }).map((_, idx) => (
        <div key={idx} className="grid grid-cols-12 items-center gap-3">
          <Skeleton className="col-span-1 h-5" />
          <Skeleton className="col-span-3 h-5" />
          <Skeleton className="col-span-2 h-5" />
          <Skeleton className="col-span-2 h-5" />
          <Skeleton className="col-span-2 h-5" />
          <Skeleton className="col-span-2 h-5" />
        </div>
      ))}
    </div>
  );
}

function ExpandableErrorText({ errorText }) {
  const [expanded, setExpanded] = useState(false);

  if (!errorText) {
    return <span className="text-xs text-muted-foreground">—</span>;
  }

  const isLong = errorText.length > 90;

  return (
    <div className="max-w-[260px] space-y-1">
      <p
        className={`break-words font-mono text-xs text-destructive ${
          !expanded && isLong ? 'line-clamp-2' : ''
        }`}
      >
        {errorText}
      </p>
      {isLong && (
        <button
          type="button"
          className="text-xs font-medium text-primary hover:underline"
          onClick={() => setExpanded((prev) => !prev)}
        >
          {expanded ? 'Thu gọn' : 'Xem thêm'}
        </button>
      )}
    </div>
  );
}

export function AdminMediaOutboxSection({ onSelectMediaId }) {
  const [statusFilter, setStatusFilter] = useState('');
  const [mediaIdInput, setMediaIdInput] = useState('');
  const [debouncedMediaIdInput, setDebouncedMediaIdInput] = useState('');
  const [outboxIdInput, setOutboxIdInput] = useState('');
  const [debouncedOutboxIdInput, setDebouncedOutboxIdInput] = useState('');
  const [page, setPage] = useState(0);

  const [feedback, setFeedback] = useState(null);
  const [retryTarget, setRetryTarget] = useState(null);
  const [retryDialogError, setRetryDialogError] = useState(null);

  useEffect(() => {
    const trimmed = mediaIdInput.trim();
    const timer = setTimeout(() => {
      setDebouncedMediaIdInput((prev) => {
        if (prev !== trimmed) {
          setPage(0);
        }
        return trimmed;
      });
    }, 300);
    return () => clearTimeout(timer);
  }, [mediaIdInput]);

  useEffect(() => {
    const trimmed = outboxIdInput.trim();
    const timer = setTimeout(() => {
      setDebouncedOutboxIdInput((prev) => {
        if (prev !== trimmed) {
          setPage(0);
        }
        return trimmed;
      });
    }, 300);
    return () => clearTimeout(timer);
  }, [outboxIdInput]);

  const liveMediaIdCheck = parsePositiveIdInput(mediaIdInput);
  const debouncedMediaIdCheck = parsePositiveIdInput(debouncedMediaIdInput);
  const liveOutboxIdCheck = parsePositiveIdInput(outboxIdInput);
  const debouncedOutboxIdCheck = parsePositiveIdInput(debouncedOutboxIdInput);

  const areIdFiltersValid =
    liveMediaIdCheck.valid &&
    debouncedMediaIdCheck.valid &&
    liveOutboxIdCheck.valid &&
    debouncedOutboxIdCheck.valid;

  const isIdFilterPendingDebounce =
    areIdFiltersValid &&
    (mediaIdInput.trim() !== debouncedMediaIdInput ||
      outboxIdInput.trim() !== debouncedOutboxIdInput);

  const outboxQuery = useAdminMediaOutboxQuery(
    {
      page,
      size: PAGE_SIZE,
      status: statusFilter || undefined,
      mediaId: debouncedMediaIdCheck.value,
      outboxId: debouncedOutboxIdCheck.value,
    },
    {
      enabled: areIdFiltersValid,
    },
  );

  const retryMutation = useRetryAdminMediaOutboxMutation();

  const pageData = outboxQuery.data;
  const items = pageData?.content || [];
  const totalElements = pageData?.totalElements ?? 0;
  const totalPages = pageData?.totalPages ?? 0;
  const currentPage = pageData?.number ?? page;

  const hasActiveFilters = Boolean(
    statusFilter || mediaIdInput.trim() || outboxIdInput.trim(),
  );

  const handleClearFilters = () => {
    setStatusFilter('');
    setMediaIdInput('');
    setDebouncedMediaIdInput('');
    setOutboxIdInput('');
    setDebouncedOutboxIdInput('');
    setPage(0);
  };

  const handleConfirmRetry = async () => {
    if (!retryTarget || retryMutation.isPending) {
      return;
    }
    setRetryDialogError(null);
    try {
      const result = await retryMutation.mutateAsync(retryTarget.id);
      const statusLabel = getOutboxStatusMeta(result?.newStatus).label;
      setRetryTarget(null);
      setFeedback({
        type: 'success',
        message: `Đã xử lý retry Outbox #${result?.outboxId ?? retryTarget.id} (Media #${result?.mediaId ?? retryTarget.mediaId}): ${statusLabel}${result?.resolutionNote ? ` — ${result.resolutionNote}` : ''}.`,
      });
    } catch (err) {
      setRetryDialogError(
        err?.message || 'Không thể thực hiện retry cho tác vụ Outbox này.',
      );
    }
  };

  return (
    <div className="space-y-4">
      {feedback && (
        <Alert variant={feedback.type === 'error' ? 'destructive' : 'default'}>
          {feedback.type === 'error' ? (
            <AlertCircle className="size-4" aria-hidden="true" />
          ) : (
            <CheckCircle2 className="size-4 text-emerald-600" aria-hidden="true" />
          )}
          <AlertDescription>{feedback.message}</AlertDescription>
        </Alert>
      )}

      <Card>
        <CardHeader className="flex flex-col gap-3 border-b border-border/60 pb-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <CardTitle className="text-lg font-semibold">
              Hàng đợi xóa Media (Delete Outbox)
            </CardTitle>
            <p className="mt-0.5 text-sm text-muted-foreground">
              Theo dõi tiến trình xóa tập tin trên Cloudflare R2, kiểm tra lỗi và kích hoạt retry thủ công cho tác vụ FAILED.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {hasActiveFilters && (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                className="gap-1.5"
                onClick={handleClearFilters}
              >
                <RotateCcw className="size-3.5" aria-hidden="true" />
                Xóa bộ lọc
              </Button>
            )}
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="gap-1.5"
              disabled={outboxQuery.isFetching || !areIdFiltersValid}
              onClick={() => outboxQuery.refetch()}
            >
              <RefreshCw
                className={`size-3.5 ${outboxQuery.isFetching ? 'animate-spin' : ''}`}
                aria-hidden="true"
              />
              Làm mới
            </Button>
          </div>
        </CardHeader>

        <CardContent className="space-y-4 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div>
              <select
                value={statusFilter}
                onChange={(e) => {
                  setStatusFilter(e.target.value);
                  setPage(0);
                }}
                aria-label="Lọc theo trạng thái Outbox"
                className={SELECT_CLASS}
              >
                <option value="">Tất cả trạng thái Outbox</option>
                {Object.entries(MEDIA_DELETE_OUTBOX_STATUS_META).map(([key, meta]) => (
                  <option key={key} value={key}>
                    {meta.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <Input
                value={mediaIdInput}
                onChange={(e) => setMediaIdInput(e.target.value)}
                inputMode="numeric"
                placeholder="Lọc theo Media ID (vd: 105)"
                aria-label="Lọc Outbox theo Media ID"
                aria-invalid={!liveMediaIdCheck.valid}
                className={
                  !liveMediaIdCheck.valid
                    ? 'border-destructive focus-visible:ring-destructive/30'
                    : ''
                }
              />
              {!liveMediaIdCheck.valid && (
                <p className="mt-1 text-xs text-destructive">
                  Media ID phải là số nguyên dương.
                </p>
              )}
            </div>

            <div>
              <Input
                value={outboxIdInput}
                onChange={(e) => setOutboxIdInput(e.target.value)}
                inputMode="numeric"
                placeholder="Lọc theo Outbox ID (vd: 42)"
                aria-label="Lọc theo Outbox ID"
                aria-invalid={!liveOutboxIdCheck.valid}
                className={
                  !liveOutboxIdCheck.valid
                    ? 'border-destructive focus-visible:ring-destructive/30'
                    : ''
                }
              />
              {!liveOutboxIdCheck.valid && (
                <p className="mt-1 text-xs text-destructive">
                  Outbox ID phải là số nguyên dương.
                </p>
              )}
            </div>
          </div>

          {!areIdFiltersValid ? (
            <Alert variant="destructive">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
                <span>
                  Bộ lọc Media ID hoặc Outbox ID không hợp lệ. Vui lòng nhập số nguyên dương hoặc
                  xóa trống để tiếp tục tra cứu Outbox.
                </span>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => {
                    setMediaIdInput('');
                    setDebouncedMediaIdInput('');
                    setOutboxIdInput('');
                    setDebouncedOutboxIdInput('');
                    setPage(0);
                  }}
                >
                  Xóa bộ lọc ID
                </Button>
              </AlertDescription>
            </Alert>
          ) : isIdFilterPendingDebounce || outboxQuery.isLoading ? (
            <div className="rounded-xl border border-border/70">
              {isIdFilterPendingDebounce && (
                <p className="border-b border-border/60 bg-muted/30 px-4 py-2 text-xs text-muted-foreground">
                  Đang áp dụng bộ lọc ID...
                </p>
              )}
              <OutboxSkeletonRows />
            </div>
          ) : outboxQuery.isError ? (
            <Alert variant="destructive">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
                <span>
                  {outboxQuery.error?.message || 'Không thể tải danh sách Delete Outbox.'}
                </span>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => outboxQuery.refetch()}
                >
                  <RefreshCw className="mr-1.5 size-3.5" aria-hidden="true" />
                  Thử lại
                </Button>
              </AlertDescription>
            </Alert>
          ) : items.length === 0 ? (
            <div className="flex flex-col items-center justify-center rounded-xl border border-dashed border-border py-12 text-center">
              <Inbox className="size-9 text-muted-foreground/60" aria-hidden="true" />
              <p className="mt-3 text-sm font-medium text-foreground">
                Chưa có bản ghi Delete Outbox nào phù hợp
              </p>
              <p className="mt-1 text-xs text-muted-foreground">
                {hasActiveFilters
                  ? 'Hãy thử điều chỉnh hoặc xóa bộ lọc hiện tại.'
                  : 'Hiện tại không có tác vụ xóa media nào trong hàng đợi.'}
              </p>
              {hasActiveFilters && (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  className="mt-4"
                  onClick={handleClearFilters}
                >
                  Xóa bộ lọc
                </Button>
              )}
            </div>
          ) : (
            <>
              <div className="hidden overflow-x-auto rounded-xl border border-border/70 md:block">
                <table className="w-full min-w-[980px] border-collapse text-left text-sm">
                  <thead className="border-b border-border/70 bg-muted/40 text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                    <tr>
                      <th className="px-3.5 py-3">Outbox ID</th>
                      <th className="px-3.5 py-3">Media liên quan</th>
                      <th className="px-3.5 py-3">Trạng thái</th>
                      <th className="px-3.5 py-3">Số lần thử</th>
                      <th className="px-3.5 py-3">Lỗi cuối cùng</th>
                      <th className="px-3.5 py-3">Tạo / Cập nhật</th>
                      <th className="px-3.5 py-3 text-right">Thao tác</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border/60 bg-card">
                    {items.map((item) => {
                      const isFailed = item.status === 'FAILED';
                      const isRetryingThis =
                        retryMutation.isPending && retryTarget?.id === item.id;

                      return (
                        <tr key={item.id} className="align-top transition-colors hover:bg-muted/30">
                          <td className="px-3.5 py-3 font-mono text-xs font-medium text-foreground">
                            #{item.id}
                          </td>

                          <td className="max-w-[240px] px-3.5 py-3">
                            <div className="flex flex-wrap items-center gap-1.5">
                              <span className="font-mono text-xs font-semibold text-foreground">
                                Media #{item.mediaId}
                              </span>
                              {item.visibility && (
                                <MediaVisibilityBadge visibility={item.visibility} />
                              )}
                            </div>
                            <p
                              className="mt-1 truncate text-xs font-medium text-foreground"
                              title={item.originalFilename || '—'}
                            >
                              {item.originalFilename || '—'}
                            </p>
                            {item.purpose && (
                              <p className="text-xs text-muted-foreground">
                                {getMediaPurposeLabel(item.purpose)}
                              </p>
                            )}
                          </td>

                          <td className="px-3.5 py-3">
                            <OutboxStatusBadge status={item.status} />
                            {item.status === 'PROCESSING' && item.lockedBy && (
                              <p className="mt-1 font-mono text-[11px] text-muted-foreground">
                                Lock: {item.lockedBy}
                              </p>
                            )}
                          </td>

                          <td className="px-3.5 py-3 text-xs text-foreground">
                            <p className="font-semibold">{item.retryCount ?? 0}</p>
                            {item.nextRetryAt && (
                              <p className="mt-0.5 text-[11px] text-muted-foreground">
                                Kế tiếp: {formatMediaDateTime(item.nextRetryAt)}
                              </p>
                            )}
                          </td>

                          <td className="px-3.5 py-3">
                            <ExpandableErrorText errorText={item.lastError} />
                          </td>

                          <td className="whitespace-nowrap px-3.5 py-3 text-xs text-muted-foreground">
                            <p>Tạo: {formatMediaDateTime(item.createdAt)}</p>
                            <p className="mt-0.5">Sửa: {formatMediaDateTime(item.updatedAt)}</p>
                          </td>

                          <td className="px-3.5 py-3 text-right">
                            <div className="flex flex-wrap justify-end gap-1.5">
                              {onSelectMediaId && item.mediaId && (
                                <Button
                                  type="button"
                                  variant="outline"
                                  size="sm"
                                  className="h-8 gap-1 px-2.5 text-xs"
                                  onClick={() => onSelectMediaId(item.mediaId)}
                                >
                                  <Eye className="size-3.5" aria-hidden="true" />
                                  Media
                                </Button>
                              )}

                              {isFailed && (
                                <Button
                                  type="button"
                                  variant="default"
                                  size="sm"
                                  className="h-8 gap-1 px-2.5 text-xs"
                                  disabled={retryMutation.isPending}
                                  onClick={() => {
                                    setRetryDialogError(null);
                                    setRetryTarget(item);
                                  }}
                                >
                                  {isRetryingThis ? (
                                    <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                                  ) : (
                                    <RotateCcw className="size-3.5" aria-hidden="true" />
                                  )}
                                  Retry
                                </Button>
                              )}
                            </div>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>

              <div className="space-y-3 md:hidden">
                {items.map((item) => {
                  const isFailed = item.status === 'FAILED';
                  const isRetryingThis =
                    retryMutation.isPending && retryTarget?.id === item.id;

                  return (
                    <div
                      key={item.id}
                      className="space-y-2.5 rounded-xl border border-border/70 bg-card p-3.5 text-sm"
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <div className="flex flex-wrap items-center gap-1.5">
                            <span className="font-mono text-xs font-semibold text-foreground">
                              Outbox #{item.id}
                            </span>
                            <span className="font-mono text-xs text-muted-foreground">
                              · Media #{item.mediaId}
                            </span>
                          </div>
                          <p className="mt-0.5 truncate font-medium text-foreground">
                            {item.originalFilename || '—'}
                          </p>
                        </div>
                        <OutboxStatusBadge status={item.status} />
                      </div>

                      <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                        {item.visibility && <MediaVisibilityBadge visibility={item.visibility} />}
                        {item.purpose && <span>{getMediaPurposeLabel(item.purpose)}</span>}
                        <span>· Thử lại: {item.retryCount ?? 0}</span>
                      </div>

                      {item.lastError && (
                        <div className="rounded-lg border border-destructive/20 bg-destructive/5 p-2.5">
                          <ExpandableErrorText errorText={item.lastError} />
                        </div>
                      )}

                      <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/60 pt-2 text-xs text-muted-foreground">
                        <div>
                          <p>Tạo: {formatMediaDateTime(item.createdAt)}</p>
                          <p>Sửa: {formatMediaDateTime(item.updatedAt)}</p>
                        </div>

                        <div className="flex items-center gap-1.5">
                          {onSelectMediaId && item.mediaId && (
                            <Button
                              type="button"
                              variant="outline"
                              size="sm"
                              className="h-8 gap-1 px-2.5 text-xs"
                              onClick={() => onSelectMediaId(item.mediaId)}
                            >
                              <Eye className="size-3.5" aria-hidden="true" />
                              Media
                            </Button>
                          )}

                          {isFailed && (
                            <Button
                              type="button"
                              variant="default"
                              size="sm"
                              className="h-8 gap-1 px-2.5 text-xs"
                              disabled={retryMutation.isPending}
                              onClick={() => {
                                setRetryDialogError(null);
                                setRetryTarget(item);
                              }}
                            >
                              {isRetryingThis ? (
                                <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                              ) : (
                                <RotateCcw className="size-3.5" aria-hidden="true" />
                              )}
                              Retry
                            </Button>
                          )}
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>

              <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border/60 pt-4 text-sm">
                <p className="text-xs text-muted-foreground sm:text-sm">
                  Trang <span className="font-medium text-foreground">{currentPage + 1}</span> /{' '}
                  <span className="font-medium text-foreground">{Math.max(totalPages, 1)}</span> ·
                  Tổng{' '}
                  <span className="font-medium text-foreground">
                    {totalElements.toLocaleString('vi-VN')}
                  </span>{' '}
                  tác vụ
                  {outboxQuery.isFetching && !outboxQuery.isLoading ? ' (đang cập nhật...)' : ''}
                </p>

                <div className="flex items-center gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={currentPage <= 0 || outboxQuery.isFetching}
                    onClick={() => setPage((prev) => Math.max(0, prev - 1))}
                  >
                    <ChevronLeft className="mr-1 size-4" aria-hidden="true" />
                    Trước
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={currentPage + 1 >= totalPages || outboxQuery.isFetching}
                    onClick={() => setPage((prev) => prev + 1)}
                  >
                    Sau
                    <ChevronRight className="ml-1 size-4" aria-hidden="true" />
                  </Button>
                </div>
              </div>
            </>
          )}
        </CardContent>
      </Card>

      <AdminUserModalFrame
        open={Boolean(retryTarget)}
        title={retryTarget ? `Xác nhận Retry Outbox #${retryTarget.id}` : 'Xác nhận Retry'}
        description={
          retryTarget
            ? `Media #${retryTarget.mediaId} — ${retryTarget.originalFilename || 'Không rõ tên file'}`
            : undefined
        }
        isBusy={retryMutation.isPending}
        onClose={() => {
          if (!retryMutation.isPending) {
            setRetryTarget(null);
            setRetryDialogError(null);
          }
        }}
      >
        <div className="mt-4 space-y-4">
          <Alert>
            <AlertTriangle className="size-4 text-amber-600" aria-hidden="true" />
            <AlertDescription className="text-xs leading-relaxed">
              Thao tác này chỉ áp dụng cho bản ghi <strong>FAILED</strong>. Backend sẽ kiểm tra lại
              Safety Gate trước khi đưa tác vụ về hàng đợi xóa hoặc hoàn tất đối soát.
            </AlertDescription>
          </Alert>

          {retryTarget?.lastError && (
            <div className="rounded-lg border border-border/70 bg-muted/20 p-3 text-xs">
              <p className="font-medium text-muted-foreground">Lỗi gần nhất:</p>
              <p className="mt-1 break-words font-mono text-destructive">{retryTarget.lastError}</p>
            </div>
          )}

          {retryDialogError && (
            <Alert variant="destructive">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertDescription className="text-xs">{retryDialogError}</AlertDescription>
            </Alert>
          )}

          <div className="flex flex-wrap items-center justify-end gap-2 border-t border-border/60 pt-3.5">
            <Button
              type="button"
              variant="outline"
              className="min-h-10"
              disabled={retryMutation.isPending}
              onClick={() => {
                setRetryTarget(null);
                setRetryDialogError(null);
              }}
            >
              Hủy
            </Button>
            <Button
              type="button"
              className="min-h-10 gap-1.5"
              disabled={retryMutation.isPending || !retryTarget || retryTarget.status !== 'FAILED'}
              onClick={handleConfirmRetry}
            >
              {retryMutation.isPending ? (
                <Loader2 className="size-4 animate-spin" aria-hidden="true" />
              ) : (
                <RotateCcw className="size-4" aria-hidden="true" />
              )}
              Xác nhận Retry
            </Button>
          </div>
        </div>
      </AdminUserModalFrame>
    </div>
  );
}
