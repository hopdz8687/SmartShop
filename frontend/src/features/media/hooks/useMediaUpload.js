import { useCallback, useEffect, useRef, useState } from 'react'
import { mediaApi } from '@/features/media/api/mediaApi'
import {
  mapMediaUploadErrorMessage,
  validateMediaFile,
} from '@/features/media/utils/mediaValidation'

function createUploadItemId() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `media-${Date.now()}-${Math.random().toString(36).slice(2, 9)}`
}

export function useMediaUpload({
  purpose,
  maxFiles = 1,
  onUploadSuccess,
  onUploadError,
} = {}) {
  const [items, setItems] = useState([])
  const [validationError, setValidationError] = useState(null)

  const itemsRef = useRef([])
  const inFlightIdsRef = useRef(new Set())
  const callbacksRef = useRef({ onUploadSuccess, onUploadError })

  useEffect(() => {
    callbacksRef.current = { onUploadSuccess, onUploadError }
  }, [onUploadSuccess, onUploadError])

  const updateItems = useCallback((updater) => {
    setItems((prev) => {
      const next = typeof updater === 'function' ? updater(prev) : updater
      itemsRef.current = next
      return next
    })
  }, [])

  const executeUploadForItem = useCallback(
    async (itemId, file) => {
      if (inFlightIdsRef.current.has(itemId)) {
        return null
      }
      inFlightIdsRef.current.add(itemId)

      updateItems((prev) =>
        prev.map((entry) =>
          entry.id === itemId
            ? { ...entry, status: 'uploading', progress: 0, error: null }
            : entry,
        ),
      )

      try {
        const res = await mediaApi.uploadMedia(file, purpose, {
          onUploadProgress: (event) => {
            if (!event?.total) return
            const percent = Math.min(100, Math.max(0, Math.round((event.loaded * 100) / event.total)))
            updateItems((prev) =>
              prev.map((entry) =>
                entry.id === itemId && entry.status === 'uploading'
                  ? { ...entry, progress: percent }
                  : entry,
              ),
            )
          },
        })

        const payload = res?.data
        if (!payload?.mediaId) {
          throw {
            status: 500,
            errorCode: 'INVALID_UPLOAD_RESPONSE',
            message: 'Phản hồi từ máy chủ không chứa thông tin media hợp lệ.',
          }
        }

        updateItems((prev) =>
          prev.map((entry) =>
            entry.id === itemId
              ? {
                  ...entry,
                  status: 'success',
                  progress: 100,
                  error: null,
                  result: payload,
                }
              : entry,
          ),
        )

        callbacksRef.current.onUploadSuccess?.(payload)
        return payload
      } catch (err) {
        const friendlyMessage = mapMediaUploadErrorMessage(err)
        const normalizedError = {
          status: err?.status || 0,
          errorCode: err?.errorCode || 'UPLOAD_FAILED',
          message: friendlyMessage,
        }

        updateItems((prev) =>
          prev.map((entry) =>
            entry.id === itemId
              ? {
                  ...entry,
                  status: 'error',
                  progress: 0,
                  error: friendlyMessage,
                }
              : entry,
          ),
        )

        callbacksRef.current.onUploadError?.(normalizedError, file)
        return null
      } finally {
        inFlightIdsRef.current.delete(itemId)
      }
    },
    [purpose, updateItems],
  )

  const uploadFiles = useCallback(
    async (fileList) => {
      const files = Array.from(fileList || []).filter(Boolean)
      if (files.length === 0) return []

      setValidationError(null)
      const effectiveMaxFiles = Math.max(1, Number(maxFiles) || 1)
      const activeCount = itemsRef.current.filter(
        (entry) => entry.status === 'success' || entry.status === 'uploading',
      ).length
      const remainingSlots = Math.max(0, effectiveMaxFiles - activeCount)

      if (remainingSlots <= 0) {
        const limitErr = {
          status: 400,
          errorCode: 'MEDIA_MAX_FILES_EXCEEDED',
          message: `Chỉ được phép tải lên tối đa ${effectiveMaxFiles} tệp.`,
        }
        setValidationError(limitErr.message)
        callbacksRef.current.onUploadError?.(limitErr, files[0])
        return []
      }

      const filesToProcess = files.slice(0, remainingSlots)
      if (files.length > remainingSlots) {
        setValidationError(
          `Chỉ chọn tối đa ${effectiveMaxFiles} tệp. Đã bỏ qua ${files.length - remainingSlots} tệp vượt giới hạn.`,
        )
      }

      const queuedItems = []
      const validationMessages = []

      for (const file of filesToProcess) {
        const check = validateMediaFile(file, purpose)
        if (!check.valid) {
          validationMessages.push(`${file.name}: ${check.message}`)
          callbacksRef.current.onUploadError?.(
            { status: 400, errorCode: check.errorCode, message: check.message },
            file,
          )
          continue
        }
        queuedItems.push({
          id: createUploadItemId(),
          file,
          filename: file.name || 'file',
          sizeBytes: file.size || 0,
          mediaType: check.mediaType,
          status: 'uploading',
          progress: 0,
          error: null,
          result: null,
        })
      }

      if (validationMessages.length > 0) {
        setValidationError(validationMessages.join(' '))
      }

      if (queuedItems.length === 0) {
        return []
      }

      updateItems((prev) => [...prev, ...queuedItems])

      const results = []
      for (const item of queuedItems) {
        const uploaded = await executeUploadForItem(item.id, item.file)
        if (uploaded) {
          results.push(uploaded)
        }
      }
      return results
    },
    [executeUploadForItem, maxFiles, purpose, updateItems],
  )

  const retryItem = useCallback(
    async (itemId) => {
      if (inFlightIdsRef.current.has(itemId)) {
        return null
      }
      const target = itemsRef.current.find((entry) => entry.id === itemId)
      if (!target || target.status !== 'error' || !target.file) {
        return null
      }
      setValidationError(null)
      return executeUploadForItem(itemId, target.file)
    },
    [executeUploadForItem],
  )

  const removeItem = useCallback(
    (itemId) => {
      if (inFlightIdsRef.current.has(itemId)) {
        return
      }
      updateItems((prev) => prev.filter((entry) => entry.id !== itemId))
    },
    [updateItems],
  )

  const reset = useCallback(() => {
    if (inFlightIdsRef.current.size > 0) {
      return
    }
    setValidationError(null)
    updateItems([])
  }, [updateItems])

  const isUploading = items.some((entry) => entry.status === 'uploading')
  const uploadedMedia = items
    .filter((entry) => entry.status === 'success' && entry.result)
    .map((entry) => entry.result)

  return {
    items,
    uploadedMedia,
    isUploading,
    validationError,
    uploadFiles,
    retryItem,
    removeItem,
    reset,
    clearValidationError: () => setValidationError(null),
  }
}
