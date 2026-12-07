import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ChevronRight, Store } from 'lucide-react'
import { StoreStatusBadge } from '@/features/store/components/StoreStatusBadge'

function StoreLogo({ url, name }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const trimmed = url?.trim()
  const showImage = Boolean(trimmed) && failedUrl !== trimmed

  if (showImage) {
    return (
      <img
        src={trimmed}
        alt={name || 'Logo cửa hàng'}
        onError={() => setFailedUrl(trimmed)}
        className="size-12 shrink-0 rounded-xl border border-slate-200 bg-white object-cover sm:size-14"
      />
    )
  }

  return (
    <span className="flex size-12 shrink-0 items-center justify-center rounded-xl border border-blue-100 bg-blue-50 text-blue-600 sm:size-14">
      <Store className="size-5 sm:size-6" aria-hidden="true" />
    </span>
  )
}

export function StoreProfileCard({ store, stores }) {
  const rawList = Array.isArray(stores) ? stores : store ? [store] : []
  const activeStores = rawList.filter(
    (item) => item?.storeId != null && (!item.status || item.status === 'ACTIVE'),
  )

  if (activeStores.length === 0) {
    return null
  }

  return (
    <div className="space-y-3">
      {activeStores.map((item) => (
        <Link
          key={item.storeId}
          to={`/stores/${item.storeId}`}
          aria-label={`Xem cửa hàng ${item.storeName}`}
          className="group flex items-center justify-between gap-3 rounded-2xl border border-slate-200/80 bg-white p-3.5 shadow-xs transition-all hover:border-blue-200 hover:bg-blue-50/20 hover:shadow-sm focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500 sm:gap-4 sm:p-4"
        >
          <div className="flex min-w-0 flex-1 items-center gap-3 sm:gap-3.5">
            <StoreLogo url={item.logoUrl} name={item.storeName} />

            <div className="min-w-0 flex-1 space-y-1">
              <div className="flex flex-wrap items-center gap-2">
                <span className="truncate text-sm font-bold text-slate-900 transition-colors group-hover:text-blue-600 sm:text-base">
                  {item.storeName}
                </span>
                {item.status && <StoreStatusBadge status={item.status} />}
              </div>

              {item.description && (
                <p className="line-clamp-1 break-words text-xs text-slate-500 sm:line-clamp-2 sm:text-sm">
                  {item.description}
                </p>
              )}
            </div>
          </div>

          <span className="hidden shrink-0 items-center gap-1 rounded-xl border border-blue-200 bg-blue-50/80 px-3 py-1.5 text-xs font-semibold text-blue-700 transition-colors group-hover:border-blue-600 group-hover:bg-blue-600 group-hover:text-white sm:inline-flex">
            <span>Xem cửa hàng</span>
            <ChevronRight className="size-3.5" aria-hidden="true" />
          </span>
          <ChevronRight
            className="size-4 shrink-0 text-slate-400 transition-colors group-hover:text-blue-600 sm:hidden"
            aria-hidden="true"
          />
        </Link>
      ))}
    </div>
  )
}
