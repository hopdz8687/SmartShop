import { useCallback, useEffect, useRef, useState } from 'react'

/**
 * Syncs mobile comments bottom-sheet open state with browser history so
 * pressing the browser/device Back button closes comments instead of
 * leaving the Video Feed or Video Detail page.
 */
export function useMobileCommentsBackHandler() {
  const [mobileCommentsOpen, setMobileCommentsOpen] = useState(false)
  const openRef = useRef(false)

  useEffect(() => {
    openRef.current = mobileCommentsOpen
  }, [mobileCommentsOpen])

  useEffect(() => {
    const handlePopState = () => {
      if (openRef.current) {
        openRef.current = false
        setMobileCommentsOpen(false)
      }
    }

    window.addEventListener('popstate', handlePopState)
    return () => {
      window.removeEventListener('popstate', handlePopState)
    }
  }, [])

  const openMobileComments = useCallback(() => {
    if (openRef.current) return
    openRef.current = true
    setMobileCommentsOpen(true)

    try {
      window.history.pushState(
        { ...(window.history.state || {}), videoCommentsOpen: true },
        '',
      )
    } catch {
      // Ignore if history.pushState is restricted
    }
  }, [])

  const closeMobileComments = useCallback(() => {
    if (!openRef.current) return
    openRef.current = false
    setMobileCommentsOpen(false)

    try {
      if (window.history.state?.videoCommentsOpen) {
        window.history.back()
      }
    } catch {
      // Ignore if history.back is restricted
    }
  }, [])

  return {
    mobileCommentsOpen,
    openMobileComments,
    closeMobileComments,
  }
}
