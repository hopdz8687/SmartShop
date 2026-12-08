import { AlertCircle, Database, HardDrive, Info, RefreshCw, ShieldCheck } from 'lucide-react';
import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Skeleton } from '@/components/ui/skeleton';
import {
  MediaStatusBadge,
  MediaTypeBadge,
  OutboxStatusBadge,
} from '@/features/admin/components/media/AdminMediaBadges';
import { useAdminMediaStatsQuery } from '@/features/admin/hooks/useAdminMedia';
import {
  formatMediaBytes,
  getMediaPurposeLabel,
  MEDIA_DELETE_OUTBOX_STATUS_META,
  MEDIA_PURPOSE_META,
  MEDIA_STATUS_META,
  MEDIA_TYPE_META,
  TRACKED_BYTES_DISCLAIMER,
} from '@/features/admin/utils/adminMediaFormatters';

function StatsSkeleton() {
  return (
    <div className="space-y-4">
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {Array.from({ length: 4 }).map((_, idx) => (
          <Card key={idx}>
            <CardContent className="space-y-2.5 pt-5">
              <Skeleton className="h-4 w-32" />
              <Skeleton className="h-8 w-24" />
              <Skeleton className="h-3 w-40" />
            </CardContent>
          </Card>
        ))}
      </div>
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        {Array.from({ length: 3 }).map((_, idx) => (
          <Card key={idx}>
            <CardHeader>
              <Skeleton className="h-5 w-40" />
            </CardHeader>
            <CardContent className="space-y-2">
              <Skeleton className="h-6 w-full" />
              <Skeleton className="h-6 w-full" />
              <Skeleton className="h-6 w-3/4" />
            </CardContent>
          </Card>
        ))}
      </div>
    </div>
  );
}

export function AdminMediaStatsDashboard() {
  const statsQuery = useAdminMediaStatsQuery();

  if (statsQuery.isLoading) {
    return <StatsSkeleton />;
  }

  if (statsQuery.isError) {
    return (
      <Alert variant="destructive">
        <AlertCircle className="size-4" aria-hidden="true" />
        <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
          <span>
            {statsQuery.error?.message || 'Không thể tải thống kê lưu trữ Media.'}
          </span>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => statsQuery.refetch()}
          >
            <RefreshCw className="mr-1.5 size-3.5" aria-hidden="true" />
            Thử lại
          </Button>
        </AlertDescription>
      </Alert>
    );
  }

  const stats = statsQuery.data || {};
  const countsByStatus = stats.countsByStatus || {};
  const bytesByStatus = stats.bytesByStatus || {};
  const countsByMediaType = stats.countsByMediaType || {};
  const bytesByMediaType = stats.bytesByMediaType || {};
  const countsByPurpose = stats.countsByPurpose || {};
  const outboxCountsByStatus = stats.outboxCountsByStatus || {};

  const statusKeys = Object.keys(MEDIA_STATUS_META);
  const mediaTypeKeys = Object.keys(MEDIA_TYPE_META);
  const outboxKeys = Object.keys(MEDIA_DELETE_OUTBOX_STATUS_META);
  const purposeKeys = Object.keys(MEDIA_PURPOSE_META);

  return (
    <section aria-label="Thống kê lưu trữ Media" className="space-y-4">
      <Alert className="border-sky-200 bg-sky-50/70 text-sky-900">
        <Info className="size-4 text-sky-700" aria-hidden="true" />
        <AlertDescription className="text-xs leading-relaxed text-sky-900 sm:text-sm">
          {TRACKED_BYTES_DISCLAIMER}
        </AlertDescription>
      </Alert>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Card>
          <CardContent className="pt-5">
            <div className="flex items-center justify-between text-xs font-medium text-muted-foreground">
              <span>Tổng số Media</span>
              <Database className="size-4 text-muted-foreground" aria-hidden="true" />
            </div>
            <p className="mt-2 text-2xl font-bold tracking-tight text-foreground">
              {(stats.totalFiles ?? 0).toLocaleString('vi-VN')}
            </p>
            <p className="mt-1 text-xs text-muted-foreground">
              Tổng bản ghi trong media_files
            </p>
          </CardContent>
        </Card>

        <Card>
          <CardContent className="pt-5">
            <div className="flex items-center justify-between text-xs font-medium text-muted-foreground">
              <span>Tổng dung lượng theo dõi (DB)</span>
              <HardDrive className="size-4 text-muted-foreground" aria-hidden="true" />
            </div>
            <p className="mt-2 text-2xl font-bold tracking-tight text-foreground">
              {formatMediaBytes(stats.totalTrackedBytes ?? 0)}
            </p>
            <p className="mt-1 text-xs text-muted-foreground">
              Theo metadata đã ghi nhận
            </p>
          </CardContent>
        </Card>

        <Card>
          <CardContent className="pt-5">
            <div className="flex items-center justify-between text-xs font-medium text-muted-foreground">
              <span>Dung lượng đang hoạt động (DB)</span>
              <HardDrive className="size-4 text-emerald-600" aria-hidden="true" />
            </div>
            <p className="mt-2 text-2xl font-bold tracking-tight text-foreground">
              {formatMediaBytes(stats.activeTrackedBytes ?? 0)}
            </p>
            <p className="mt-1 text-xs text-muted-foreground">
              Chưa bị đánh dấu DELETED
            </p>
          </CardContent>
        </Card>

        <Card>
          <CardContent className="pt-5">
            <div className="flex items-center justify-between text-xs font-medium text-muted-foreground">
              <span>Media bảo vệ Snapshot</span>
              <ShieldCheck className="size-4 text-violet-600" aria-hidden="true" />
            </div>
            <p className="mt-2 text-2xl font-bold tracking-tight text-foreground">
              {(stats.snapshotProtectedCount ?? 0).toLocaleString('vi-VN')}
            </p>
            <p className="mt-1 text-xs text-muted-foreground">
              Không tự động xóa bởi cleanup
            </p>
          </CardContent>
        </Card>
      </div>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card className="lg:col-span-1">
          <CardHeader className="pb-3">
            <CardTitle className="text-base font-semibold">Theo trạng thái Media</CardTitle>
          </CardHeader>
          <CardContent className="space-y-2.5">
            {statusKeys.map((status) => {
              const count = countsByStatus[status] ?? 0;
              const bytes = bytesByStatus[status] ?? 0;
              return (
                <div
                  key={status}
                  className="flex items-center justify-between gap-2 rounded-lg border border-border/60 bg-muted/20 px-3 py-2 text-sm"
                >
                  <MediaStatusBadge status={status} />
                  <div className="text-right">
                    <span className="font-semibold text-foreground">
                      {count.toLocaleString('vi-VN')}
                    </span>
                    <span className="ml-2 text-xs text-muted-foreground">
                      ({formatMediaBytes(bytes)})
                    </span>
                  </div>
                </div>
              );
            })}
          </CardContent>
        </Card>

        <Card className="lg:col-span-1">
          <CardHeader className="pb-3">
            <CardTitle className="text-base font-semibold">
              Loại Media & Hàng đợi xóa (Outbox)
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="space-y-2">
              <p className="text-xs font-medium uppercase tracking-wider text-muted-foreground">
                Theo loại Media
              </p>
              {mediaTypeKeys.map((type) => {
                const count = countsByMediaType[type] ?? 0;
                const bytes = bytesByMediaType[type] ?? 0;
                return (
                  <div
                    key={type}
                    className="flex items-center justify-between gap-2 rounded-lg border border-border/60 bg-muted/20 px-3 py-2 text-sm"
                  >
                    <MediaTypeBadge mediaType={type} />
                    <div className="text-right">
                      <span className="font-semibold text-foreground">
                        {count.toLocaleString('vi-VN')}
                      </span>
                      <span className="ml-2 text-xs text-muted-foreground">
                        ({formatMediaBytes(bytes)})
                      </span>
                    </div>
                  </div>
                );
              })}
            </div>

            <div className="space-y-2 border-t border-border/60 pt-3">
              <p className="text-xs font-medium uppercase tracking-wider text-muted-foreground">
                Outbox theo trạng thái
              </p>
              {outboxKeys.map((status) => {
                const count = outboxCountsByStatus[status] ?? 0;
                return (
                  <div
                    key={status}
                    className="flex items-center justify-between gap-2 rounded-lg border border-border/60 bg-muted/20 px-3 py-2 text-sm"
                  >
                    <OutboxStatusBadge status={status} />
                    <span className="font-semibold text-foreground">
                      {count.toLocaleString('vi-VN')}
                    </span>
                  </div>
                );
              })}
            </div>
          </CardContent>
        </Card>

        <Card className="lg:col-span-1">
          <CardHeader className="pb-3">
            <CardTitle className="text-base font-semibold">Theo mục đích sử dụng</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-1">
              {purposeKeys.map((purpose) => {
                const count = countsByPurpose[purpose] ?? 0;
                return (
                  <div
                    key={purpose}
                    className="flex items-center justify-between gap-2 rounded-lg border border-border/60 bg-muted/20 px-3 py-1.5 text-sm"
                  >
                    <span className="truncate text-foreground">
                      {getMediaPurposeLabel(purpose)}
                    </span>
                    <span className="shrink-0 font-semibold text-foreground">
                      {count.toLocaleString('vi-VN')}
                    </span>
                  </div>
                );
              })}
            </div>
          </CardContent>
        </Card>
      </div>
    </section>
  );
}
