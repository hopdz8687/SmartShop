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

const CROP_WIDTH = 480
const CROP_HEIGHT = 120
const PREVIEW_WIDTH = 320
const PREVIEW_HEIGHT = 80
const EXPORT_WIDTH = 1600
const EXPORT_HEIGHT = 400
const MIN_ZOOM = 1
const MAX_ZOOM = 3

function clampOffset(img, zoom, rawX, rawY) {
  if (!img) return { x: 0, y: 0 }
  const baseScale = Math.max(
    CROP_WIDTH / img.naturalWidth,
    CROP_HEIGHT / img.naturalHeight,
  )
  const totalScale = baseScale * zoom
  const rw = img.naturalWidth * totalScale
  const rh = img.naturalHeight * totalScale
  const maxX = Math.max(0, (rw - CROP_WIDTH) / 2)
  const maxY = Math.max(0, (rh - CROP_HEIGHT) / 2)
  return {
    x: Math.min(maxX, Math.max(-maxX, rawX)),
    y: Math.min(maxY, Math.max(-maxY, rawY)),
  }
}

function drawCoverToCanvas(
  canvas,
  img,
  zoom,
  offsetX,
  offsetY,
  outWidth,
  outHeight,
  withGuideOverlay = false,
) {
  if (!canvas || !img) return
  const ctx = canvas.getContext('2d')
  if (!ctx) return

  const baseScale = Math.max(
    CROP_WIDTH / img.naturalWidth,
    CROP_HEIGHT / img.naturalHeight,
  )
  const totalScale = baseScale * zoom
  const rw = img.naturalWidth * totalScale
  const rh = img.naturalHeight * totalScale
  const clamped = clampOffset(img, zoom, offsetX, offsetY)
  const factorX = outWidth / CROP_WIDTH
  const factorY = outHeight / CROP_HEIGHT

  ctx.clearRect(0, 0, outWidth, outHeight)
  ctx.fillStyle = '#060B18'
  ctx.fillRect(0, 0, outWidth, outHeight)

  const drawX = outWidth / 2 + clamped.x * factorX - (rw * factorX) / 2
  const drawY = outHeight / 2 + clamped.y * factorY - (rh * factorY) / 2
  ctx.drawImage(img, drawX, drawY, rw * factorX, rh * factorY)

  if (withGuideOverlay) {
    ctx.save()
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.85)'
    ctx.lineWidth = 2
    ctx.strokeRect(1, 1, outWidth - 2, outHeight - 2)

    ctx.strokeStyle = 'rgba(255, 255, 255, 0.25)'
    ctx.lineWidth = 1
    const thirdW = outWidth / 3
    const thirdH = outHeight / 3
    ctx.beginPath()
    ctx.moveTo(thirdW, 0)
    ctx.lineTo(thirdW, outHeight)
    ctx.moveTo(thirdW * 2, 0)
    ctx.lineTo(thirdW * 2, outHeight)
    ctx.moveTo(0, thirdH)
    ctx.lineTo(outWidth, thirdH)
    ctx.moveTo(0, thirdH * 2)
    ctx.lineTo(outWidth, thirdH * 2)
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

function StoreCoverCropDialogBody({ file, onSuccess, onClose }) {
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
    drawCoverToCanvas(
      cropCanvasRef.current,
      img,
      z,
      off.x,
      off.y,
      CROP_WIDTH,
      CROP_HEIGHT,
      true,
    )
    drawCoverToCanvas(
      previewCanvasRef.current,
      img,
      z,
      off.x,
      off.y,
      PREVIEW_WIDTH,
      PREVIEW_HEIGHT,
      false,
    )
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
    const rect = e.currentTarget.getBoundingClientRect()
    dragStartRef.current = {
      pointerX: e.clientX,
      pointerY: e.clientY,
      scaleX: rect.width > 0 ? CROP_WIDTH / rect.width : 1,
      scaleY: rect.height > 0 ? CROP_HEIGHT / rect.height : 1,
      startOffsetX: offset.x,
      startOffsetY: offset.y,
    }
  }

  const handlePointerMove = (e) => {
    if (!dragStartRef.current || !imageRef.current || isSaving) return
    const dx = (e.clientX - dragStartRef.current.pointerX) * dragStartRef.current.scaleX
    const dy = (e.clientY - dragStartRef.current.pointerY) * dragStartRef.current.scaleY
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
        exportCanvas.width = EXPORT_WIDTH
        exportCanvas.height = EXPORT_HEIGHT
        drawCoverToCanvas(
          exportCanvas,
          imageRef.current,
          zoom,
          offset.x,
          offset.y,
          EXPORT_WIDTH,
          EXPORT_HEIGHT,
          false,
        )

        const { blob, mimeType, ext } = await exportCanvasBlob(exportCanvas)
        if (!blob) {
          throw { message: 'Không thể tạo tệp ảnh bìa sau khi cắt.' }
        }

        const croppedFile = new File([blob], `store-cover.${ext}`, { type: mimeType })
        const check = validateMediaFile(croppedFile, 'STORE_COVER')
        if (!check.valid) {
          throw { message: check.message }
        }

        setUploadProgress(0)
        const uploadRes = await mediaApi.uploadMedia(croppedFile, 'STORE_COVER', {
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
          throw { message: 'Máy chủ không trả về mã ảnh bìa hợp lệ.' }
        }
        setUploadedMediaId(mediaIdToAttach)
      }

      const updateRes = await storeApi.updateMyStoreCover(mediaIdToAttach)
      if (!updateRes?.data) {
        throw { message: 'Không thể cập nhật ảnh bìa cửa hàng.' }
      }
      onSuccess?.(updateRes.data)
    } catch (err) {
      setSaveError(
        err?.errorCode
          ? mapMediaUploadErrorMessage(err)
          : err?.message || 'Cập nhật ảnh bìa thất bại. Vui lòng thử lại.',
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
      aria-labelledby="store-cover-crop-title"
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-xs"
      onClick={() => !isSaving && onClose?.()}
    >
      <div
        className="relative max-h-[92dvh] w-full max-w-xl overflow-y-auto rounded-2xl border border-border bg-card p-5 text-card-foreground shadow-2xl sm:p-6"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="mb-4 flex items-center justify-between gap-2">
          <div>
            <h2 id="store-cover-crop-title" className="text-lg font-bold tracking-tight">
              Chỉnh sửa ảnh bìa cửa hàng
            </h2>
            <p className="text-xs text-muted-foreground">
              Kéo để chọn vùng hiển thị và phóng to/thu nhỏ theo tỷ lệ khung banner 4:1
            </p>
          </div>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            aria-label="Đóng hộp thoại cắt ảnh bìa"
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
            {/* Interactive 4:1 Crop Area */}
            <div className="space-y-1.5">
              <div className="relative w-full overflow-hidden rounded-xl border border-border bg-slate-950 shadow-inner">
                <canvas
                  ref={cropCanvasRef}
                  width={CROP_WIDTH}
                  height={CROP_HEIGHT}
                  onPointerDown={handlePointerDown}
                  onPointerMove={handlePointerMove}
                  onPointerUp={handlePointerUp}
                  onPointerCancel={handlePointerUp}
                  className="block aspect-[4/1] w-full cursor-grab touch-none active:cursor-grabbing"
                />
              </div>
              <div className="flex items-center justify-between text-[11px] text-muted-foreground">
                <span className="inline-flex items-center gap-1">
                  <Move className="size-3" aria-hidden="true" />
                  Kéo ảnh để căn chỉnh vùng hiển thị
                </span>
                <span>Tỷ lệ 4:1</span>
              </div>
            </div>

            {/* Live Preview */}
            <div className="space-y-1.5 rounded-xl border border-border bg-muted/30 p-3">
              <span className="block text-xs font-semibold text-foreground">
                Xem trước trên đầu trang Shop
              </span>
              <canvas
                ref={previewCanvasRef}
                width={PREVIEW_WIDTH}
                height={PREVIEW_HEIGHT}
                className="block aspect-[4/1] w-full max-w-[320px] rounded-lg border border-border bg-slate-950 shadow-xs"
              />
            </div>

            {/* Zoom Control */}
            <div className="space-y-1.5 rounded-xl border border-border bg-muted/40 px-3.5 py-2.5">
              <div className="flex items-center justify-between text-xs">
                <label htmlFor="store-cover-zoom-slider" className="font-medium text-foreground">
                  Thu phóng
                </label>
                <span className="font-semibold text-primary tabular-nums">
                  {zoom.toFixed(1)}x
                </span>
              </div>
              <div className="flex items-center gap-2.5">
                <ZoomOut className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
                <input
                  id="store-cover-zoom-slider"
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

            {/* Upload Progress */}
            {isSaving && uploadProgress !== null && (
              <div className="rounded-xl border border-border bg-muted/30 p-3">
                <div className="mb-1 flex items-center justify-between text-xs">
                  <span className="font-medium text-foreground">
                    {uploadProgress < 100
                      ? 'Đang tải ảnh bìa lên...'
                      : 'Đang lưu ảnh bìa cửa hàng...'}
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
                  {saveError ? 'Thử lại' : 'Xác nhận'}
                </>
              )}
            </Button>
          )}
        </div>
      </div>
    </div>
  )
}

export function StoreCoverCropDialog({ open, file, onSuccess, onClose }) {
  if (!open || !file) return null
  const fileKey = `${file.name}-${file.size}-${file.lastModified}`
  return (
    <StoreCoverCropDialogBody
      key={fileKey}
      file={file}
      onSuccess={onSuccess}
      onClose={onClose}
    />
  )
}
