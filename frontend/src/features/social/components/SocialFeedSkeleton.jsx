import { Skeleton } from '@/components/ui/skeleton'

export function SocialFeedSkeleton({ count = 3 }) {
  return (
    <div className="space-y-2 md:space-y-4">
      {Array.from({ length: count }).map((_, idx) => (
        <div
          key={idx}
          className="border-y border-border/80 bg-card p-3.5 md:rounded-2xl md:border md:p-5 md:shadow-xs"
        >
          <div className="flex items-center gap-3">
            <Skeleton className="size-10 shrink-0 rounded-full" />
            <div className="flex-1 space-y-2">
              <Skeleton className="h-4 w-36" />
              <Skeleton className="h-3 w-24" />
            </div>
          </div>
          <div className="mt-4 space-y-2">
            <Skeleton className="h-4 w-full" />
            <Skeleton className="h-4 w-5/6" />
          </div>
          <Skeleton className="mt-4 h-52 w-full rounded-xl" />
          <div className="mt-4 flex items-center justify-between border-t border-border pt-3">
            <Skeleton className="h-8 w-24 rounded-lg" />
            <Skeleton className="h-8 w-24 rounded-lg" />
            <Skeleton className="h-8 w-24 rounded-lg" />
          </div>
        </div>
      ))}
    </div>
  )
}
