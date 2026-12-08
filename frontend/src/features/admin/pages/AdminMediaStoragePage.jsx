import { useState } from 'react';
import { HardDrive } from 'lucide-react';
import { AppShell } from '@/components/layout/AppShell';
import { AdminMediaDetailDialog } from '@/features/admin/components/media/AdminMediaDetailDialog';
import { AdminMediaListSection } from '@/features/admin/components/media/AdminMediaListSection';
import { AdminMediaStatsDashboard } from '@/features/admin/components/media/AdminMediaStatsDashboard';

export function AdminMediaStoragePage() {
  const [selectedMediaId, setSelectedMediaId] = useState(null);

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <div className="flex items-center gap-2">
              <HardDrive className="size-6 text-primary" aria-hidden="true" />
              <h1 className="text-2xl font-bold tracking-tight text-foreground">
                Quản lý lưu trữ Media
              </h1>
            </div>
            <p className="mt-1 text-sm text-muted-foreground">
              Theo dõi thống kê dung lượng metadata, tra cứu tập tin media và kiểm tra liên kết thực thể.
            </p>
          </div>
        </div>

        <AdminMediaStatsDashboard />

        <AdminMediaListSection
          onSelectMedia={(item) => {
            if (item?.id) {
              setSelectedMediaId(item.id);
            }
          }}
        />

        <AdminMediaDetailDialog
          open={Boolean(selectedMediaId)}
          mediaId={selectedMediaId}
          onClose={() => setSelectedMediaId(null)}
        />
      </div>
    </AppShell>
  );
}
