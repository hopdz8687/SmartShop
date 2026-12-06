import { Skeleton } from '@/components/ui/skeleton'

export function VideoFeedSkeleton() {
  return (
    <div className="flex h-full w-full overflow-hidden md:mx-auto md:max-w-[1080px] md:items-center md:justify-center md:gap-3 md:px-4 md:py-3 lg:gap-4">
      <div className="relative h-full w-full overflow-hidden bg-slate-900 md:max-h-[760px] md:min-w-[340px] md:max-w-[540px] md:flex-1 md:rounded-2xl md:shadow-2xl">
        <Skeleton className="h-full w-full bg-slate-800/80" />

        <div className="absolute right-3 bottom-24 flex flex-col items-center gap-4 md:hidden">
          <Skeleton className="size-9 rounded-full bg-slate-700/80" />
          <Skeleton className="size-9 rounded-full bg-slate-700/80" />
          <Skeleton className="size-9 rounded-full bg-slate-700/80" />
        </div>

        <div className="absolute right-14 bottom-5 left-3 space-y-2.5 md:right-3">
          <div className="flex items-center gap-2">
            <Skeleton className="size-8 rounded-full bg-slate-700/80" />
            <Skeleton className="h-4 w-32 bg-slate-700/80" />
          </div>
          <Skeleton className="h-3.5 w-3/4 bg-slate-700/80" />
          <Skeleton className="h-12 w-full rounded-xl bg-slate-700/80" />
        </div>
      </div>

      <div className="hidden h-full max-h-[760px] w-[320px] shrink-0 flex-col rounded-2xl border border-border bg-card p-5 shadow-xs md:flex lg:w-[370px] xl:w-[390px]">
        <Skeleton className="mb-4 h-6 w-40" />
        <div className="flex-1 space-y-4">
          {Array.from({ length: 5 }).map((_, idx) => (
            <div key={idx} className="flex gap-3">
              <Skeleton className="size-8 shrink-0 rounded-full" />
              <div className="flex-1 space-y-2">
                <Skeleton className="h-3.5 w-28" />
                <Skeleton className="h-4 w-full" />
              </div>
            </div>
          ))}
        </div>
        <Skeleton className="mt-4 h-9 w-full rounded-full" />
      </div>
    </div>
  )
}
