import { useState } from 'react';
import { HardDrive, Inbox, Layers } from 'lucide-react';
import { AppShell } from '@/components/layout/AppShell';
import { AdminMediaDetailDialog } from '@/features/admin/components/media/AdminMediaDetailDialog';
import { AdminMediaListSection } from '@/features/admin/components/media/AdminMediaListSection';
import { AdminMediaOutboxSection } from '@/features/admin/components/media/AdminMediaOutboxSection';
import { AdminMediaStatsDashboard } from '@/features/admin/components/media/AdminMediaStatsDashboard';

const TABS = [
  {
    id: 'media',
    label: 'Tổng quan & Danh sách Media',
    Icon: Layers,
  },
  {
    id: 'outbox',
    label: 'Hàng đợi xóa (Delete Outbox)',
    Icon: Inbox,
  },
];

export function AdminMediaStoragePage() {
  const [activeTab, setActiveTab] = useState('media');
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
              Theo dõi thống kê dung lượng metadata, tra cứu tập tin media, kiểm tra liên kết thực thể và xử lý hàng đợi xóa Outbox.
            </p>
          </div>
        </div>

        <div
          role="tablist"
          aria-label="Khu vực quản lý Media Storage"
          className="inline-flex w-full flex-wrap gap-1 rounded-xl border border-border/70 bg-muted/40 p-1 sm:w-auto"
        >
          {TABS.map(({ id, label, Icon }) => {
            const isActive = activeTab === id;
            return (
              <button
                key={id}
                type="button"
                role="tab"
                id={`media-tab-${id}`}
                aria-selected={isActive}
                aria-controls={`media-tabpanel-${id}`}
                onClick={() => setActiveTab(id)}
                className={`inline-flex flex-1 items-center justify-center gap-2 rounded-lg px-3.5 py-2 text-sm font-medium transition-colors sm:flex-initial ${
                  isActive
                    ? 'bg-background text-foreground shadow-xs'
                    : 'text-muted-foreground hover:text-foreground'
                }`}
              >
                <Icon className="size-4" aria-hidden="true" />
                <span>{label}</span>
              </button>
            );
          })}
        </div>

        {activeTab === 'media' ? (
          <div
            role="tabpanel"
            id="media-tabpanel-media"
            aria-labelledby="media-tab-media"
            className="space-y-6"
          >
            <AdminMediaStatsDashboard />

            <AdminMediaListSection
              onSelectMedia={(item) => {
                if (item?.id) {
                  setSelectedMediaId(item.id);
                }
              }}
            />
          </div>
        ) : (
          <div
            role="tabpanel"
            id="media-tabpanel-outbox"
            aria-labelledby="media-tab-outbox"
          >
            <AdminMediaOutboxSection
              onSelectMediaId={(mediaId) => {
                if (mediaId) {
                  setSelectedMediaId(mediaId);
                }
              }}
            />
          </div>
        )}

        <AdminMediaDetailDialog
          open={Boolean(selectedMediaId)}
          mediaId={selectedMediaId}
          onClose={() => setSelectedMediaId(null)}
        />
      </div>
    </AppShell>
  );
}
