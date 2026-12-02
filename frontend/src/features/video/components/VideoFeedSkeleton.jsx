import { Skeleton } from '@/components/ui/skeleton'

export function VideoFeedSkeleton() {
  return (
    <div className="flex w-full items-center justify-center gap-6">
      <div className="relative aspect-[9/16] h-[calc(100dvh-10rem)] max-h-[760px] w-full max-w-[420px] overflow-hidden rounded-2xl border border-border/60 bg-slate-900 shadow-xl">
        <Skeleton className="h-full w-full bg-slate-800/80" />

        <div className="absolute right-3 bottom-24 flex flex-col items-center gap-4">
          <Skeleton className="size-11 rounded-full bg-slate-700/80" />
          <Skeleton className="size-11 rounded-full bg-slate-700/80" />
          <Skeleton className="size-11 rounded-full bg-slate-700/80" />
        </div>

        <div className="absolute right-16 bottom-5 left-4 space-y-2.5">
          <div className="flex items-center gap-2">
            <Skeleton className="size-9 rounded-full bg-slate-700/80" />
            <Skeleton className="h-4 w-32 bg-slate-700/80" />
          </div>
          <Skeleton className="h-3.5 w-3/4 bg-slate-700/80" />
          <Skeleton className="h-14 w-full rounded-xl bg-slate-700/80" />
        </div>
      </div>

      <div className="hidden h-[calc(100dvh-10rem)] max-h-[760px] w-[380px] flex-col rounded-2xl border border-border bg-card p-5 shadow-sm lg:flex">
        <Skeleton className="mb-4 h-6 w-40" />
        <div className="flex-1 space-y-4">
          {Array.from({ length: 4 }).map((_, idx) => (
            <div key={idx} className="flex gap-3">
              <Skeleton className="size-9 shrink-0 rounded-full" />
              <div className="flex-1 space-y-2">
                <Skeleton className="h-3.5 w-28" />
                <Skeleton className="h-4 w-full" />
              </div>
            </div>
          ))}
        </div>
        <Skeleton className="mt-4 h-10 w-full rounded-xl" />
      </div>
    </div>
  )
}
