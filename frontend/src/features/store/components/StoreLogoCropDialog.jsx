import { useCallback, useEffect, useRef, useState } from 'react'
import {
  AlertCircle,
  Check,
  Loader2,
  Move,
  X,
  ZoomIn,
  ZoomOut,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { mediaApi } from '@/features/media/api/mediaApi'
import {
  mapMediaUploadErrorMessage,
  validateMediaFile,
} from '@/features/media/utils/mediaValidation'
import { storeApi } from '@/features/store/api/storeApi'

const CROP_SIZE = 240
const PREVIEW_SIZE = 72
const EXPORT_SIZE = 512
const MIN_ZOOM = 1
const MAX_ZOOM = 3

function clampOffset(img, zoom, rawX, rawY) {
  if (!img) return { x: 0, y: 0 }
  const baseScale = Math.max(CROP_SIZE / img.naturalWidth, CROP_SIZE / img.naturalHeight)
  const totalScale = baseScale * zoom
  const rw = img.naturalWidth * totalScale
  const rh = img.naturalHeight * totalScale
  const maxX = Math.max(0, (rw - CROP_SIZE) / 2)
  const maxY = Math.max(0, (rh - CROP_SIZE) / 2)
  return {
    x: Math.min(maxX, Math.max(-maxX, rawX)),
    y: Math.min(maxY, Math.max(-maxY, rawY)),
  }
}

function drawCroppedToCanvas(canvas, img, zoom, offsetX, offsetY, outputSize, withGuideOverlay = false) {
  if (!canvas || !img) return
  const ctx = canvas.getContext('2d')
  if (!ctx) return

  const baseScale = Math.max(CROP_SIZE / img.naturalWidth, CROP_SIZE / img.naturalHeight)
  const totalScale = baseScale * zoom
  const rw = img.naturalWidth * totalScale
  const rh = img.naturalHeight * totalScale
  const clamped = clampOffset(img, zoom, offsetX, offsetY)
  const factor = outputSize / CROP_SIZE

  ctx.clearRect(0, 0, outputSize, outputSize)
  ctx.fillStyle = '#ffffff'
  ctx.fillRect(0, 0, outputSize, outputSize)

  const drawX = outputSize / 2 + clamped.x * factor - (rw * factor) / 2
  const drawY = outputSize / 2 + clamped.y * factor - (rh * factor) / 2
  ctx.drawImage(img, drawX, drawY, rw * factor, rh * factor)

  if (withGuideOverlay) {
    ctx.save()
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.85)'
    ctx.lineWidth = 2
    ctx.strokeRect(1, 1, outputSize - 2, outputSize - 2)

    // Subtle 3x3 rule-of-thirds guide
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.28)'
    ctx.lineWidth = 1
    const third = outputSize / 3
    ctx.beginPath()
    ctx.moveTo(third, 0)
    ctx.lineTo(third, outputSize)
    ctx.moveTo(third * 2, 0)
    ctx.lineTo(third * 2, outputSize)
    ctx.moveTo(0, third)
    ctx.lineTo(outputSize, third)
    ctx.moveTo(0, third * 2)
    ctx.lineTo(outputSize, third * 2)
    ctx.stroke()
    ctx.restore()
  }
}

function exportCanvasBlob(canvas) {
  return new Promise((resolve) => {
    canvas.toBlob(
      (webpBlob) => {
        if (webpBlob && webpBlob.type === 'image/webp') {
          resolve({ blob: webpBlob, mimeType: 'image/webp', ext: 'webp' })
          return
        }
        canvas.toBlob(
          (jpegBlob) => {
            resolve({ blob: jpegBlob, mimeType: 'image/jpeg', ext: 'jpg' })
          },
          'image/jpeg',
          0.92,
        )
      },
      'image/webp',
      0.92,
    )
  })
}

function StoreLogoCropDialogBody({ file, onSuccess, onClose }) {
  const cropCanvasRef = useRef(null)
  const previewCanvasRef = useRef(null)
  const imageRef = useRef(null)
  const dragStartRef = useRef(null)
  const inFlightRef = useRef(false)

  const [imageReady, setImageReady] = useState(false)
  const [loadError, setLoadError] = useState(null)
  const [zoom, setZoom] = useState(1)
  const [offset, setOffset] = useState({ x: 0, y: 0 })

  const [isSaving, setIsSaving] = useState(false)
  const [uploadProgress, setUploadProgress] = useState(null)
  const [saveError, setSaveError] = useState(null)
  const [uploadedMediaId, setUploadedMediaId] = useState(null)

  const renderCanvases = useCallback((img, z, off) => {
    drawCroppedToCanvas(cropCanvasRef.current, img, z, off.x, off.y, CROP_SIZE, true)
    drawCroppedToCanvas(previewCanvasRef.current, img, z, off.x, off.y, PREVIEW_SIZE, false)
  }, [])

  useEffect(() => {
    let active = true
    const objectUrl = URL.createObjectURL(file)
    const img = new Image()
    img.onload = () => {
      if (!active) return
      imageRef.current = img
      setImageReady(true)
      renderCanvases(img, 1, { x: 0, y: 0 })
    }
    img.onerror = () => {
      if (!active) return
      setLoadError('Không thể đọc tệp ảnh đã chọn. Vui lòng thử ảnh khác.')
    }
    img.src = objectUrl

    return () => {
      active = false
      URL.revokeObjectURL(objectUrl)
    }
  }, [file, renderCanvases])

  useEffect(() => {
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isSaving) {
        onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [isSaving, onClose])

  const handlePointerDown = (e) => {
    if (!imageReady || isSaving) return
    e.currentTarget.setPointerCapture(e.pointerId)
    dragStartRef.current = {
      pointerX: e.clientX,
      pointerY: e.clientY,
      startOffsetX: offset.x,
      startOffsetY: offset.y,
    }
  }

  const handlePointerMove = (e) => {
    if (!dragStartRef.current || !imageRef.current || isSaving) return
    const dx = e.clientX - dragStartRef.current.pointerX
    const dy = e.clientY - dragStartRef.current.pointerY
    const next = clampOffset(
      imageRef.current,
      zoom,
      dragStartRef.current.startOffsetX + dx,
      dragStartRef.current.startOffsetY + dy,
    )
    setOffset(next)
    setUploadedMediaId(null)
    renderCanvases(imageRef.current, zoom, next)
  }

  const handlePointerUp = () => {
    dragStartRef.current = null
  }

  const handleZoomChange = (nextZoom) => {
    const clampedZoom = Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, nextZoom))
    const nextOffset = clampOffset(imageRef.current, clampedZoom, offset.x, offset.y)
    setZoom(clampedZoom)
    setOffset(nextOffset)
    setUploadedMediaId(null)
    renderCanvases(imageRef.current, clampedZoom, nextOffset)
  }

  const handleConfirmSave = async () => {
    if (!imageRef.current || inFlightRef.current || isSaving) return
    inFlightRef.current = true
    setIsSaving(true)
    setSaveError(null)

    try {
      let mediaIdToAttach = uploadedMediaId

      if (!mediaIdToAttach) {
        const exportCanvas = document.createElement('canvas')
        exportCanvas.width = EXPORT_SIZE
        exportCanvas.height = EXPORT_SIZE
        drawCroppedToCanvas(
          exportCanvas,
          imageRef.current,
          zoom,
          offset.x,
          offset.y,
          EXPORT_SIZE,
          false,
        )

        const { blob, mimeType, ext } = await exportCanvasBlob(exportCanvas)
        if (!blob) {
          throw { message: 'Không thể tạo tệp ảnh sau khi cắt.' }
        }

        const croppedFile = new File([blob], `store-logo.${ext}`, { type: mimeType })
        const check = validateMediaFile(croppedFile, 'STORE_LOGO')
        if (!check.valid) {
          throw { message: check.message }
        }

        setUploadProgress(0)
        const uploadRes = await mediaApi.uploadMedia(croppedFile, 'STORE_LOGO', {
          onUploadProgress: (progressEvent) => {
            if (!progressEvent?.total) return
            const pct = Math.min(
              100,
              Math.max(0, Math.round((progressEvent.loaded * 100) / progressEvent.total)),
            )
            setUploadProgress(pct)
          },
        })
        mediaIdToAttach = uploadRes?.data?.mediaId
        if (!mediaIdToAttach) {
          throw { message: 'Máy chủ không trả về mã ảnh hợp lệ.' }
        }
        setUploadedMediaId(mediaIdToAttach)
      }

      const updateRes = await storeApi.updateMyStoreLogo(mediaIdToAttach)
      if (!updateRes?.data) {
        throw { message: 'Không thể cập nhật logo cửa hàng.' }
      }
      onSuccess?.(updateRes.data)
    } catch (err) {
      setSaveError(
        err?.errorCode
          ? mapMediaUploadErrorMessage(err)
          : err?.message || 'Cập nhật logo cửa hàng thất bại. Vui lòng thử lại.',
      )
    } finally {
      setIsSaving(false)
      inFlightRef.current = false
    }
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="store-logo-crop-title"
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-xs"
      onClick={() => !isSaving && onClose?.()}
    >
      <div
        className="relative max-h-[92dvh] w-full max-w-md overflow-y-auto rounded-2xl border border-border bg-card p-5 text-card-foreground shadow-2xl sm:p-6"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="mb-4 flex items-center justify-between gap-2">
          <div>
            <h2 id="store-logo-crop-title" className="text-lg font-bold tracking-tight">
              Chỉnh sửa logo cửa hàng
            </h2>
            <p className="text-xs text-muted-foreground">
              Kéo để căn chỉnh và phóng to/thu nhỏ theo tỷ lệ 1:1
            </p>
          </div>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            aria-label="Đóng hộp thoại cắt logo"
            disabled={isSaving}
            onClick={onClose}
            className="size-9 cursor-pointer rounded-full"
          >
            <X className="size-4" aria-hidden="true" />
          </Button>
        </div>

        {loadError ? (
          <Alert variant="destructive" className="mb-4">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertDescription>{loadError}</AlertDescription>
          </Alert>
        ) : (
          <div className="space-y-4">
            <div className="flex flex-col items-center gap-4 sm:flex-row sm:items-start sm:justify-center">
              {/* Interactive 1:1 Crop Area */}
              <div className="flex flex-col items-center gap-2">
                <div className="relative overflow-hidden rounded-xl border border-border bg-muted shadow-inner">
                  <canvas
                    ref={cropCanvasRef}
                    width={CROP_SIZE}
                    height={CROP_SIZE}
                    onPointerDown={handlePointerDown}
                    onPointerMove={handlePointerMove}
                    onPointerUp={handlePointerUp}
                    onPointerCancel={handlePointerUp}
                    className="block size-[240px] cursor-grab touch-none active:cursor-grabbing"
                  />
                </div>
                <span className="inline-flex items-center gap-1 text-[11px] text-muted-foreground">
                  <Move className="size-3" aria-hidden="true" />
                  Kéo ảnh để di chuyển
                </span>
              </div>

              {/* Live 1:1 Square Preview */}
              <div className="flex flex-col items-center gap-2">
                <span className="text-xs font-semibold text-foreground">Xem trước</span>
                <canvas
                  ref={previewCanvasRef}
                  width={PREVIEW_SIZE}
                  height={PREVIEW_SIZE}
                  className="size-[72px] rounded-xl border border-border bg-muted shadow-xs"
                />
                <span className="text-[11px] text-muted-foreground">Tỷ lệ 1:1</span>
              </div>
            </div>

            {/* Zoom Control */}
            <div className="space-y-1.5 rounded-xl border border-border bg-muted/40 px-3.5 py-2.5">
              <div className="flex items-center justify-between text-xs">
                <label htmlFor="store-logo-zoom-slider" className="font-medium text-foreground">
                  Thu phóng
                </label>
                <span className="font-semibold text-primary tabular-nums">
                  {zoom.toFixed(1)}x
                </span>
              </div>
              <div className="flex items-center gap-2.5">
                <ZoomOut className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
                <input
                  id="store-logo-zoom-slider"
                  type="range"
                  min={MIN_ZOOM}
                  max={MAX_ZOOM}
                  step={0.05}
                  disabled={!imageReady || isSaving}
                  value={zoom}
                  onChange={(e) => handleZoomChange(Number(e.target.value))}
                  className="h-2 w-full cursor-pointer accent-primary"
                />
                <ZoomIn className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
              </div>
            </div>

            {/* Real Upload Progress */}
            {isSaving && uploadProgress !== null && (
              <div className="rounded-xl border border-border bg-muted/30 p-3">
                <div className="mb-1 flex items-center justify-between text-xs">
                  <span className="font-medium text-foreground">
                    {uploadProgress < 100
                      ? 'Đang tải logo lên...'
                      : 'Đang lưu logo cửa hàng...'}
                  </span>
                  <span className="font-semibold text-primary tabular-nums">
                    {uploadProgress}%
                  </span>
                </div>
                <div className="h-2 w-full overflow-hidden rounded-full bg-muted">
                  <div
                    className="h-full bg-primary transition-all duration-150"
                    style={{ width: `${uploadProgress}%` }}
                  />
                </div>
              </div>
            )}

            {saveError && (
              <Alert variant="destructive">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertDescription>{saveError}</AlertDescription>
              </Alert>
            )}
          </div>
        )}

        <div className="mt-5 flex flex-col-reverse gap-2 border-t border-border pt-4 sm:flex-row sm:justify-end">
          <Button
            type="button"
            variant="outline"
            disabled={isSaving}
            onClick={onClose}
            className="cursor-pointer"
          >
            Hủy
          </Button>
          {!loadError && (
            <Button
              type="button"
              disabled={!imageReady || isSaving}
              onClick={handleConfirmSave}
              className="cursor-pointer"
            >
              {isSaving ? (
                <>
                  <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  Đang lưu...
                </>
              ) : (
                <>
                  <Check className="size-4" aria-hidden="true" />
                  {saveError ? 'Thử lại' : 'Xác nhận & Lưu'}
                </>
              )}
            </Button>
          )}
        </div>
      </div>
    </div>
  )
}

export function StoreLogoCropDialog({ open, file, onSuccess, onClose }) {
  if (!open || !file) return null
  const fileKey = `${file.name}-${file.size}-${file.lastModified}`
  return (
    <StoreLogoCropDialogBody
      key={fileKey}
      file={file}
      onSuccess={onSuccess}
      onClose={onClose}
    />
  )
}
