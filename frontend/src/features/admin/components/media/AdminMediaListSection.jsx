import { useEffect, useState } from 'react';
import {
  AlertCircle,
  ChevronLeft,
  ChevronRight,
  Eye,
  FileSearch,
  RefreshCw,
  RotateCcw,
  Search,
} from 'lucide-react';
import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Skeleton } from '@/components/ui/skeleton';
import {
  MediaStatusBadge,
  MediaTypeBadge,
  MediaVisibilityBadge,
  SnapshotProtectedBadge,
} from '@/features/admin/components/media/AdminMediaBadges';
import { useAdminMediaListQuery } from '@/features/admin/hooks/useAdminMedia';
import {
  formatMediaBytes,
  formatMediaDateTime,
  getMediaPurposeLabel,
  MEDIA_PURPOSE_META,
  MEDIA_STATUS_META,
  MEDIA_TYPE_META,
  MEDIA_VISIBILITY_META,
} from '@/features/admin/utils/adminMediaFormatters';

const PAGE_SIZE = 20;

const SELECT_CLASS =
  'h-9 w-full rounded-md border border-input bg-background px-3 text-sm text-foreground shadow-xs outline-none transition-colors focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50';

function parsePositiveOwnerId(rawValue) {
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

function TableSkeletonRows() {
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

export function AdminMediaListSection({ onSelectMedia }) {
  const [keywordInput, setKeywordInput] = useState('');
  const [debouncedKeyword, setDebouncedKeyword] = useState('');
  const [ownerUserIdInput, setOwnerUserIdInput] = useState('');
  const [debouncedOwnerIdInput, setDebouncedOwnerIdInput] = useState('');

  const [statusFilter, setStatusFilter] = useState('');
  const [purposeFilter, setPurposeFilter] = useState('');
  const [mediaTypeFilter, setMediaTypeFilter] = useState('');
  const [visibilityFilter, setVisibilityFilter] = useState('');
  const [snapshotProtectedFilter, setSnapshotProtectedFilter] = useState('');
  const [page, setPage] = useState(0);

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedKeyword(keywordInput.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [keywordInput]);

  useEffect(() => {
    const trimmed = ownerUserIdInput.trim();
    const timer = setTimeout(() => {
      setDebouncedOwnerIdInput((prev) => {
        if (prev !== trimmed) {
          setPage(0);
        }
        return trimmed;
      });
    }, 300);
    return () => clearTimeout(timer);
  }, [ownerUserIdInput]);

  const liveOwnerIdCheck = parsePositiveOwnerId(ownerUserIdInput);
  const debouncedOwnerIdCheck = parsePositiveOwnerId(debouncedOwnerIdInput);
  const isOwnerIdValid = liveOwnerIdCheck.valid && debouncedOwnerIdCheck.valid;
  const isOwnerIdPendingDebounce =
    liveOwnerIdCheck.valid && ownerUserIdInput.trim() !== debouncedOwnerIdInput;

  const snapshotProtectedValue =
    snapshotProtectedFilter === 'true'
      ? true
      : snapshotProtectedFilter === 'false'
        ? false
        : undefined;

  const listQuery = useAdminMediaListQuery(
    {
      page,
      size: PAGE_SIZE,
      keyword: debouncedKeyword || undefined,
      status: statusFilter || undefined,
      purpose: purposeFilter || undefined,
      mediaType: mediaTypeFilter || undefined,
      visibility: visibilityFilter || undefined,
      snapshotProtected: snapshotProtectedValue,
      ownerUserId: debouncedOwnerIdCheck.value,
    },
    {
      enabled: isOwnerIdValid,
    },
  );

  const pageData = listQuery.data;
  const items = pageData?.content || [];
  const totalElements = pageData?.totalElements ?? 0;
  const totalPages = pageData?.totalPages ?? 0;
  const currentPage = pageData?.number ?? page;

  const hasActiveFilters = Boolean(
    keywordInput.trim() ||
      ownerUserIdInput.trim() ||
      statusFilter ||
      purposeFilter ||
      mediaTypeFilter ||
      visibilityFilter ||
      snapshotProtectedFilter,
  );

  const handleClearFilters = () => {
    setKeywordInput('');
    setDebouncedKeyword('');
    setOwnerUserIdInput('');
    setDebouncedOwnerIdInput('');
    setStatusFilter('');
    setPurposeFilter('');
    setMediaTypeFilter('');
    setVisibilityFilter('');
    setSnapshotProtectedFilter('');
    setPage(0);
  };

  return (
    <Card>
      <CardHeader className="flex flex-col gap-3 border-b border-border/60 pb-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <CardTitle className="text-lg font-semibold">Danh sách Media</CardTitle>
          <p className="mt-0.5 text-sm text-muted-foreground">
            Tra cứu tập tin media theo trạng thái, mục đích sử dụng, quyền hiển thị và bảo vệ snapshot.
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
            disabled={listQuery.isFetching || !isOwnerIdValid}
            onClick={() => listQuery.refetch()}
          >
            <RefreshCw
              className={`size-3.5 ${listQuery.isFetching ? 'animate-spin' : ''}`}
              aria-hidden="true"
            />
            Làm mới
          </Button>
        </div>
      </CardHeader>

      <CardContent className="space-y-4 pt-5">
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <div className="relative sm:col-span-2">
            <Search
              className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
              aria-hidden="true"
            />
            <Input
              value={keywordInput}
              onChange={(e) => setKeywordInput(e.target.value)}
              placeholder="Tìm theo tên file, MIME type hoặc email chủ sở hữu..."
              aria-label="Tìm kiếm media theo từ khóa"
              className="pl-9"
            />
          </div>

          <div>
            <select
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value);
                setPage(0);
              }}
              aria-label="Lọc theo trạng thái Media"
              className={SELECT_CLASS}
            >
              <option value="">Tất cả trạng thái</option>
              {Object.entries(MEDIA_STATUS_META).map(([key, meta]) => (
                <option key={key} value={key}>
                  {meta.label}
                </option>
              ))}
            </select>
          </div>

          <div>
            <select
              value={purposeFilter}
              onChange={(e) => {
                setPurposeFilter(e.target.value);
                setPage(0);
              }}
              aria-label="Lọc theo mục đích sử dụng"
              className={SELECT_CLASS}
            >
              <option value="">Tất cả mục đích</option>
              {Object.entries(MEDIA_PURPOSE_META).map(([key, meta]) => (
                <option key={key} value={key}>
                  {meta.label}
                </option>
              ))}
            </select>
          </div>

          <div>
            <select
              value={mediaTypeFilter}
              onChange={(e) => {
                setMediaTypeFilter(e.target.value);
                setPage(0);
              }}
              aria-label="Lọc theo loại Media"
              className={SELECT_CLASS}
            >
              <option value="">Tất cả loại Media</option>
              {Object.entries(MEDIA_TYPE_META).map(([key, meta]) => (
                <option key={key} value={key}>
                  {meta.label}
                </option>
              ))}
            </select>
          </div>

          <div>
            <select
              value={visibilityFilter}
              onChange={(e) => {
                setVisibilityFilter(e.target.value);
                setPage(0);
              }}
              aria-label="Lọc theo quyền hiển thị"
              className={SELECT_CLASS}
            >
              <option value="">Tất cả hiển thị</option>
              {Object.entries(MEDIA_VISIBILITY_META).map(([key, meta]) => (
                <option key={key} value={key}>
                  {meta.label}
                </option>
              ))}
            </select>
          </div>

          <div>
            <select
              value={snapshotProtectedFilter}
              onChange={(e) => {
                setSnapshotProtectedFilter(e.target.value);
                setPage(0);
              }}
              aria-label="Lọc theo bảo vệ snapshot"
              className={SELECT_CLASS}
            >
              <option value="">Snapshot: Tất cả</option>
              <option value="true">Được bảo vệ Snapshot</option>
              <option value="false">Không bảo vệ Snapshot</option>
            </select>
          </div>

          <div>
            <Input
              value={ownerUserIdInput}
              onChange={(e) => setOwnerUserIdInput(e.target.value)}
              inputMode="numeric"
              placeholder="Owner User ID (vd: 12)"
              aria-label="Lọc theo Owner User ID"
              aria-invalid={!liveOwnerIdCheck.valid}
              className={!liveOwnerIdCheck.valid ? 'border-destructive focus-visible:ring-destructive/30' : ''}
            />
            {!liveOwnerIdCheck.valid && (
              <p className="mt-1 text-xs text-destructive">
                Owner User ID phải là số nguyên dương.
              </p>
            )}
          </div>
        </div>

        {!liveOwnerIdCheck.valid ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
              <span>
                Bộ lọc Owner User ID không hợp lệ. Vui lòng nhập số nguyên dương (ví dụ: 12) hoặc
                xóa trống để tiếp tục tra cứu danh sách Media.
              </span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => {
                  setOwnerUserIdInput('');
                  setDebouncedOwnerIdInput('');
                  setPage(0);
                }}
              >
                Xóa Owner ID
              </Button>
            </AlertDescription>
          </Alert>
        ) : isOwnerIdPendingDebounce || listQuery.isLoading ? (
          <div className="rounded-xl border border-border/70">
            {isOwnerIdPendingDebounce && (
              <p className="border-b border-border/60 bg-muted/30 px-4 py-2 text-xs text-muted-foreground">
                Đang áp dụng bộ lọc Owner User ID...
              </p>
            )}
            <TableSkeletonRows />
          </div>
        ) : listQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
              <span>
                {listQuery.error?.message || 'Không thể tải danh sách Media.'}
              </span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => listQuery.refetch()}
              >
                <RefreshCw className="mr-1.5 size-3.5" aria-hidden="true" />
                Thử lại
              </Button>
            </AlertDescription>
          </Alert>
        ) : items.length === 0 ? (
          <div className="flex flex-col items-center justify-center rounded-xl border border-dashed border-border py-12 text-center">
            <FileSearch className="size-9 text-muted-foreground/60" aria-hidden="true" />
            <p className="mt-3 text-sm font-medium text-foreground">
              Không tìm thấy bản ghi Media nào phù hợp
            </p>
            <p className="mt-1 text-xs text-muted-foreground">
              {hasActiveFilters
                ? 'Hãy thử điều chỉnh hoặc xóa bộ lọc hiện tại.'
                : 'Hệ thống chưa ghi nhận tập tin media nào.'}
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
              <table className="w-full min-w-[960px] border-collapse text-left text-sm">
                <thead className="border-b border-border/70 bg-muted/40 text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                  <tr>
                    <th className="px-3.5 py-3">ID</th>
                    <th className="px-3.5 py-3">Tên file</th>
                    <th className="px-3.5 py-3">Loại</th>
                    <th className="px-3.5 py-3">Mục đích</th>
                    <th className="px-3.5 py-3">Hiển thị</th>
                    <th className="px-3.5 py-3">Dung lượng</th>
                    <th className="px-3.5 py-3">Trạng thái</th>
                    <th className="px-3.5 py-3">Snapshot</th>
                    <th className="px-3.5 py-3">Ngày tạo</th>
                    <th className="px-3.5 py-3 text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border/60 bg-card">
                  {items.map((item) => (
                    <tr key={item.id} className="transition-colors hover:bg-muted/30">
                      <td className="px-3.5 py-3 font-mono text-xs font-medium text-foreground">
                        #{item.id}
                      </td>
                      <td className="max-w-[240px] px-3.5 py-3">
                        <p
                          className="truncate font-medium text-foreground"
                          title={item.originalFilename || '—'}
                        >
                          {item.originalFilename || '—'}
                        </p>
                        <p className="truncate text-xs text-muted-foreground">
                          {item.mimeType || '—'}
                        </p>
                      </td>
                      <td className="px-3.5 py-3">
                        <MediaTypeBadge mediaType={item.mediaType} />
                      </td>
                      <td className="px-3.5 py-3 text-xs text-foreground">
                        {getMediaPurposeLabel(item.purpose)}
                      </td>
                      <td className="px-3.5 py-3">
                        <MediaVisibilityBadge visibility={item.visibility} />
                      </td>
                      <td className="whitespace-nowrap px-3.5 py-3 text-xs font-medium text-foreground">
                        {formatMediaBytes(item.sizeBytes)}
                      </td>
                      <td className="px-3.5 py-3">
                        <MediaStatusBadge status={item.status} />
                      </td>
                      <td className="px-3.5 py-3">
                        <SnapshotProtectedBadge protectedFlag={Boolean(item.snapshotProtected)} />
                      </td>
                      <td className="whitespace-nowrap px-3.5 py-3 text-xs text-muted-foreground">
                        {formatMediaDateTime(item.createdAt)}
                      </td>
                      <td className="px-3.5 py-3 text-right">
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          className="h-8 gap-1 px-2.5 text-xs"
                          onClick={() => onSelectMedia?.(item)}
                        >
                          <Eye className="size-3.5" aria-hidden="true" />
                          Chi tiết
                        </Button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="space-y-3 md:hidden">
              {items.map((item) => (
                <div
                  key={item.id}
                  className="space-y-2.5 rounded-xl border border-border/70 bg-card p-3.5 text-sm"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <span className="font-mono text-xs font-medium text-muted-foreground">
                        #{item.id}
                      </span>
                      <p className="truncate font-medium text-foreground">
                        {item.originalFilename || '—'}
                      </p>
                      <p className="truncate text-xs text-muted-foreground">
                        {item.mimeType || '—'}
                      </p>
                    </div>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      className="h-8 shrink-0 gap-1 px-2.5 text-xs"
                      onClick={() => onSelectMedia?.(item)}
                    >
                      <Eye className="size-3.5" aria-hidden="true" />
                      Chi tiết
                    </Button>
                  </div>

                  <div className="flex flex-wrap items-center gap-1.5">
                    <MediaStatusBadge status={item.status} />
                    <MediaTypeBadge mediaType={item.mediaType} />
                    <MediaVisibilityBadge visibility={item.visibility} />
                    <SnapshotProtectedBadge protectedFlag={Boolean(item.snapshotProtected)} />
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/60 pt-2 text-xs text-muted-foreground">
                    <span>{getMediaPurposeLabel(item.purpose)}</span>
                    <span>{formatMediaBytes(item.sizeBytes)}</span>
                    <span>{formatMediaDateTime(item.createdAt)}</span>
                  </div>
                </div>
              ))}
            </div>

            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border/60 pt-4 text-sm">
              <p className="text-xs text-muted-foreground sm:text-sm">
                Trang <span className="font-medium text-foreground">{currentPage + 1}</span> /{' '}
                <span className="font-medium text-foreground">{Math.max(totalPages, 1)}</span> ·
                Tổng{' '}
                <span className="font-medium text-foreground">
                  {totalElements.toLocaleString('vi-VN')}
                </span>{' '}
                media
                {listQuery.isFetching && !listQuery.isLoading ? ' (đang cập nhật...)' : ''}
              </p>

              <div className="flex items-center gap-2">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={currentPage <= 0 || listQuery.isFetching}
                  onClick={() => setPage((prev) => Math.max(0, prev - 1))}
                >
                  <ChevronLeft className="mr-1 size-4" aria-hidden="true" />
                  Trước
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={currentPage + 1 >= totalPages || listQuery.isFetching}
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
  );
}
