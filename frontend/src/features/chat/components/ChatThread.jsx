import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { motion } from 'framer-motion'
import {
  AlertCircle,
  ArrowLeft,
  Ban,
  ChevronUp,
  ImagePlus,
  Loader2,
  MessageSquare,
  MoreVertical,
  RotateCcw,
  Send,
  Store,
  Trash2,
  User,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { chatApi } from '@/features/chat/api/chatApi'
import { ChatConfirmDialog } from '@/features/chat/components/ChatConfirmDialog'
import { ChatMediaPreviewStrip } from '@/features/chat/components/ChatMediaPreviewStrip'
import { ChatMessageMedia } from '@/features/chat/components/ChatMessageMedia'
import {
  useConversationMessagesQuery,
  useDeleteConversationMutation,
  useDeleteMessageForMeMutation,
  useMarkConversationAsReadMutation,
  useRecallMessageMutation,
  useSendMessageMutation,
} from '@/features/chat/hooks/useChat'
import {
  applyDeleteMessageForMeToList,
  applyRecalledMessageToList,
  canRecallMessage,
  getLatestOwnMessageId,
  getLatestUnreadIncomingMessageId,
} from '@/features/chat/utils/messageActions'
import { resolveParticipantDisplay } from '@/features/chat/utils/participantDisplay'
import {
  CHAT_MEDIA_MAX_FILES,
  filterChatMediaSelection,
} from '@/features/chat/utils/chatMediaSelection'
import { sendMessageSchema } from '@/features/chat/schemas/chatSchema'
import { useMediaUpload } from '@/features/media/hooks/useMediaUpload'
import { getDefaultAcceptForPurpose } from '@/features/media/utils/mediaValidation'

function formatMessageTime(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return new Intl.DateTimeFormat('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
  }).format(date)
}

function getDateKey(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return `${date.getFullYear()}-${date.getMonth()}-${date.getDate()}`
}

function formatDateDivider(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''

  const now = new Date()
  const todayKey = `${now.getFullYear()}-${now.getMonth()}-${now.getDate()}`
  const yesterday = new Date(now)
  yesterday.setDate(now.getDate() - 1)
  const yesterdayKey = `${yesterday.getFullYear()}-${yesterday.getMonth()}-${yesterday.getDate()}`

  const key = getDateKey(value)
  if (key === todayKey) return 'Hôm nay'
  if (key === yesterdayKey) return 'Hôm qua'
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  }).format(date)
}

function ParticipantAvatar({ url, alt, isStore, sizeClass = 'size-9', iconClass = 'size-4' }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const trimmed = url?.trim()
  const showImage = Boolean(trimmed) && failedUrl !== trimmed

  if (showImage) {
    return (
      <img
        src={trimmed}
        alt={alt || 'Ảnh đại diện'}
        onError={() => setFailedUrl(trimmed)}
        className={`${sizeClass} shrink-0 rounded-full border border-border bg-white object-cover`}
      />
    )
  }

  return (
    <span className={`flex ${sizeClass} shrink-0 items-center justify-center rounded-full bg-secondary text-primary`}>
      {isStore ? (
        <Store className={iconClass} aria-hidden="true" />
      ) : (
        <User className={iconClass} aria-hidden="true" />
      )}
    </span>
  )
}

export function ChatThread({
  conversation,
  currentUserId,
  onBackMobile,
  onConversationDeleted,
}) {
  const conversationId = conversation?.id
  const [draft, setDraft] = useState('')
  const [sendError, setSendError] = useState(null)
  const [localMediaError, setLocalMediaError] = useState(null)
  const [olderMessages, setOlderMessages] = useState([])
  const [nextOlderPage, setNextOlderPage] = useState(1)
  const [loadingOlder, setLoadingOlder] = useState(false)
  const [openMenuMessageId, setOpenMenuMessageId] = useState(null)
  const [confirmState, setConfirmState] = useState(null)
  const [confirmError, setConfirmError] = useState(null)

  const fileInputRef = useRef(null)
  const scrollContainerRef = useRef(null)
  const bottomAnchorRef = useRef(null)
  const shouldStickToBottomRef = useRef(true)
  const prevLastMessageIdRef = useRef(null)
  const markedMessageIdByConvRef = useRef({})
  const inFlightMessageIdByConvRef = useRef({})
  const [isTabVisible, setIsTabVisible] = useState(() =>
    typeof document === 'undefined' ? true : document.visibilityState === 'visible',
  )

  const messagesQuery = useConversationMessagesQuery(conversationId, { size: 30 })
  const sendMutation = useSendMessageMutation(conversationId)
  const { mutate: markAsReadMutate } = useMarkConversationAsReadMutation()
  const deleteMessageMutation = useDeleteMessageForMeMutation(conversationId)
  const recallMessageMutation = useRecallMessageMutation(conversationId)
  const deleteConversationMutation = useDeleteConversationMutation()
  const mediaUpload = useMediaUpload({
    purpose: 'CHAT_MEDIA',
    maxFiles: 5,
  })

  const pageZeroData = messagesQuery.data?.data
  const hasMoreOlder = pageZeroData
    ? nextOlderPage < (pageZeroData.totalPages ?? 0)
    : false

  const latestBatch = useMemo(() => {
    const items = pageZeroData?.content || []
    return [...items].reverse()
  }, [pageZeroData])

  const mergedMessages = useMemo(() => {
    const map = new Map()
    for (const msg of olderMessages) {
      map.set(msg.id, msg)
    }
    for (const msg of latestBatch) {
      map.set(msg.id, msg)
    }
    return Array.from(map.values()).sort((a, b) => a.id - b.id)
  }, [olderMessages, latestBatch])

  const lastMessageId =
    mergedMessages.length > 0 ? mergedMessages[mergedMessages.length - 1].id : null

  const latestUnreadIncomingId = useMemo(
    () => getLatestUnreadIncomingMessageId(mergedMessages, currentUserId),
    [mergedMessages, currentUserId],
  )

  const latestOwnMessageId = useMemo(
    () => getLatestOwnMessageId(mergedMessages, currentUserId),
    [mergedMessages, currentUserId],
  )

  useEffect(() => {
    if (typeof document === 'undefined') return undefined
    const handleVisibilityChange = () => {
      setIsTabVisible(document.visibilityState === 'visible')
    }
    document.addEventListener('visibilitychange', handleVisibilityChange)
    return () => {
      document.removeEventListener('visibilitychange', handleVisibilityChange)
    }
  }, [])

  useEffect(() => {
    if (!conversationId) return
    if (!isTabVisible) return
    if (messagesQuery.isLoading || messagesQuery.isError) return
    if (!latestUnreadIncomingId || latestUnreadIncomingId <= 0) return

    const convKey = String(conversationId)
    const alreadyMarkedId = markedMessageIdByConvRef.current[convKey] ?? 0
    const inFlightId = inFlightMessageIdByConvRef.current[convKey] ?? 0
    if (latestUnreadIncomingId <= alreadyMarkedId || latestUnreadIncomingId <= inFlightId) {
      return
    }

    inFlightMessageIdByConvRef.current[convKey] = latestUnreadIncomingId
    const targetConversationId = conversationId
    const targetMessageId = latestUnreadIncomingId

    markAsReadMutate(
      {
        conversationId: targetConversationId,
        lastReadMessageId: targetMessageId,
        currentUserId,
      },
      {
        onSuccess: () => {
          const prev = markedMessageIdByConvRef.current[convKey] ?? 0
          if (targetMessageId > prev) {
            markedMessageIdByConvRef.current[convKey] = targetMessageId
          }
        },
        onSettled: () => {
          if (inFlightMessageIdByConvRef.current[convKey] === targetMessageId) {
            delete inFlightMessageIdByConvRef.current[convKey]
          }
        },
      },
    )
  }, [
    conversationId,
    currentUserId,
    isTabVisible,
    latestUnreadIncomingId,
    markAsReadMutate,
    messagesQuery.isError,
    messagesQuery.isLoading,
  ])

  useEffect(() => {
    if (!lastMessageId) return
    if (shouldStickToBottomRef.current || prevLastMessageIdRef.current === null) {
      bottomAnchorRef.current?.scrollIntoView({ behavior: 'smooth' })
    }
    prevLastMessageIdRef.current = lastMessageId
  }, [lastMessageId])

  const handleScroll = useCallback(() => {
    const el = scrollContainerRef.current
    if (!el) return
    const distanceFromBottom = el.scrollHeight - el.scrollTop - el.clientHeight
    shouldStickToBottomRef.current = distanceFromBottom < 80
  }, [])

  const handleLoadOlder = async () => {
    if (!conversationId || loadingOlder || !hasMoreOlder) return
    const el = scrollContainerRef.current
    const prevScrollHeight = el ? el.scrollHeight : 0

    setLoadingOlder(true)
    try {
      const res = await chatApi.getConversationMessages(conversationId, {
        page: nextOlderPage,
        size: 30,
      })
      const pageData = res?.data
      const olderBatch = [...(pageData?.content || [])].reverse()
      setOlderMessages((prev) => [...olderBatch, ...prev])
      setNextOlderPage((p) => p + 1)

      requestAnimationFrame(() => {
        if (el) {
          el.scrollTop = el.scrollHeight - prevScrollHeight
        }
      })
    } catch (err) {
      setSendError(err?.message || 'Không thể tải tin nhắn cũ hơn.')
    } finally {
      setLoadingOlder(false)
    }
  }

  const handleFilesSelected = async (e) => {
    const selectedFiles = Array.from(e.target.files || []).filter(Boolean)
    e.target.value = ''
    if (selectedFiles.length === 0) return

    setSendError(null)
    setLocalMediaError(null)
    mediaUpload.clearValidationError()

    const { filesToQueue, errorMessage } = filterChatMediaSelection(
      selectedFiles,
      mediaUpload.items,
    )

    if (errorMessage) {
      setLocalMediaError(errorMessage)
    }

    if (filesToQueue.length > 0) {
      await mediaUpload.uploadFiles(filesToQueue)
    }
  }

  const hasFailedMedia = mediaUpload.items.some((entry) => entry.status === 'error')
  const readyMediaIds = mediaUpload.uploadedMedia.map((item) => item.mediaId)
  const occupiedSlotCount = mediaUpload.items.length

  const handleSend = () => {
    if (!conversationId || sendMutation.isPending) return
    if (conversation?.status !== 'OPEN') return
    if (mediaUpload.isUploading) {
      setSendError('Vui lòng đợi tải tệp lên hoàn tất trước khi gửi.')
      return
    }
    if (hasFailedMedia) {
      setSendError('Có tệp tải lên thất bại. Vui lòng thử lại hoặc xóa tệp lỗi trước khi gửi.')
      return
    }

    const parsed = sendMessageSchema.safeParse({
      content: draft,
      mediaIds: readyMediaIds,
    })
    if (!parsed.success) {
      setSendError(parsed.error.issues[0]?.message || 'Nội dung tin nhắn không hợp lệ.')
      return
    }

    setSendError(null)
    shouldStickToBottomRef.current = true
    sendMutation.mutate(
      {
        content: parsed.data.content || undefined,
        mediaIds: readyMediaIds,
      },
      {
        onSuccess: () => {
          setDraft('')
          setLocalMediaError(null)
          mediaUpload.reset()
        },
        onError: (err) => {
          setSendError(err?.message || 'Không thể gửi tin nhắn. Vui lòng thử lại.')
        },
      },
    )
  }

  useEffect(() => {
    if (openMenuMessageId === null) return undefined
    const handlePointerDown = () => {
      setOpenMenuMessageId(null)
    }
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setOpenMenuMessageId(null)
      }
    }
    document.addEventListener('click', handlePointerDown)
    window.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('click', handlePointerDown)
      window.removeEventListener('keydown', handleKeyDown)
    }
  }, [openMenuMessageId])

  const isActionPending =
    deleteMessageMutation.isPending ||
    recallMessageMutation.isPending ||
    deleteConversationMutation.isPending

  const openConfirmDialog = (type, message = null) => {
    setOpenMenuMessageId(null)
    setConfirmError(null)
    setConfirmState({ type, message })
  }

  const closeConfirmDialog = () => {
    if (isActionPending) return
    setConfirmState(null)
    setConfirmError(null)
  }

  const handleConfirmAction = () => {
    if (!confirmState || isActionPending || !conversationId) return
    setConfirmError(null)

    if (confirmState.type === 'delete-for-me' && confirmState.message) {
      const targetId = confirmState.message.id
      deleteMessageMutation.mutate(targetId, {
        onSuccess: () => {
          setOlderMessages((prev) => applyDeleteMessageForMeToList(prev, targetId))
          setConfirmState(null)
        },
        onError: (err) => {
          setConfirmError(err?.message || 'Không thể xóa tin nhắn. Vui lòng thử lại.')
        },
      })
      return
    }

    if (confirmState.type === 'recall' && confirmState.message) {
      const targetId = confirmState.message.id
      recallMessageMutation.mutate(targetId, {
        onSuccess: (res) => {
          const updated = res?.data
          if (updated?.id) {
            setOlderMessages((prev) => applyRecalledMessageToList(prev, updated))
          }
          setConfirmState(null)
        },
        onError: (err) => {
          setConfirmError(err?.message || 'Không thể thu hồi tin nhắn. Vui lòng thử lại.')
        },
      })
      return
    }

    if (confirmState.type === 'delete-conversation') {
      deleteConversationMutation.mutate(conversationId, {
        onSuccess: () => {
          setOlderMessages([])
          setConfirmState(null)
          onConversationDeleted?.(conversationId)
        },
        onError: (err) => {
          setConfirmError(err?.message || 'Không thể xóa cuộc trò chuyện. Vui lòng thử lại.')
        },
      })
    }
  }

  const handleKeyDown = (e) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault()
      handleSend()
    }
  }

  if (!conversation) {
    return (
      <div className="flex h-full flex-col items-center justify-center gap-3 bg-muted/15 p-8 text-center">
        <span className="flex size-16 items-center justify-center rounded-full bg-secondary text-primary shadow-xs">
          <MessageSquare className="size-8" aria-hidden="true" />
        </span>
        <div>
          <h2 className="text-lg font-semibold text-foreground">
            Chọn một cuộc hội thoại
          </h2>
          <p className="mt-1 max-w-sm text-sm text-muted-foreground">
            Chọn cuộc trò chuyện ở danh sách bên trái để xem lịch sử và trao đổi trực
            tiếp với cửa hàng hoặc khách hàng.
          </p>
        </div>
      </div>
    )
  }

  const {
    counterpartyName,
    counterpartyAvatarUrl,
    counterpartyIdentityLabel,
    counterpartyRoleLabel,
    counterpartyStoreId,
    isStoreCounterparty,
    myIdentityType,
    myIdentityLabel,
    myDisplayName,
  } = resolveParticipantDisplay(conversation, currentUserId)
  const isClosed = conversation.status !== 'OPEN'
  const canSend =
    !isClosed &&
    !sendMutation.isPending &&
    !mediaUpload.isUploading &&
    !hasFailedMedia &&
    (draft.trim().length > 0 || readyMediaIds.length > 0)

  return (
    <div className="flex h-full flex-col bg-background">
      {/* Header */}
      <div className="flex items-center justify-between gap-3 border-b border-border/70 bg-card px-4 py-3">
        <div className="flex min-w-0 flex-1 items-center gap-3">
          <Button
            type="button"
            variant="ghost"
            size="sm"
            onClick={onBackMobile}
            aria-label="Quay lại danh sách hội thoại"
            className="h-8 w-8 shrink-0 p-0 md:hidden"
          >
            <ArrowLeft className="size-4" aria-hidden="true" />
          </Button>

          <ParticipantAvatar
            url={counterpartyAvatarUrl}
            alt={counterpartyName}
            isStore={isStoreCounterparty}
          />

          <div className="min-w-0 flex-1 space-y-0.5">
            <div className="flex flex-wrap items-center gap-1.5">
              {isStoreCounterparty && counterpartyStoreId ? (
                <Link
                  to={`/stores/${counterpartyStoreId}`}
                  className="max-w-full truncate text-sm font-bold text-foreground hover:text-primary hover:underline"
                >
                  {counterpartyName}
                </Link>
              ) : (
                <h2 className="max-w-full truncate text-sm font-bold text-foreground">
                  {counterpartyName}
                </h2>
              )}
              {counterpartyIdentityLabel && (
                <span className="inline-flex shrink-0 items-center gap-0.5 rounded bg-muted px-1.5 py-0.5 text-[10px] font-medium text-foreground/80">
                  {isStoreCounterparty ? (
                    <Store className="size-2.5" aria-hidden="true" />
                  ) : (
                    <User className="size-2.5" aria-hidden="true" />
                  )}
                  {counterpartyIdentityLabel}
                </span>
              )}
              {counterpartyRoleLabel && (
                <span className="inline-flex shrink-0 items-center rounded border border-border/70 bg-background px-1.5 py-0.5 text-[10px] font-medium text-muted-foreground">
                  {counterpartyRoleLabel}
                </span>
              )}
              <span
                className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-semibold ${
                  isClosed
                    ? 'bg-slate-100 text-slate-600'
                    : 'bg-green-50 text-green-700'
                }`}
              >
                {isClosed ? 'Đã đóng' : 'Đang mở'}
              </span>
            </div>
            {myIdentityLabel && (
              <p className="truncate text-xs text-muted-foreground">
                Bạn đang nhắn với tư cách:{' '}
                <span className="font-semibold text-foreground">{myIdentityLabel}</span>
                {myIdentityType === 'STORE' && myDisplayName ? ` (${myDisplayName})` : ''}
              </p>
            )}
          </div>
        </div>

        <Button
          type="button"
          variant="ghost"
          size="sm"
          disabled={isActionPending}
          onClick={() => openConfirmDialog('delete-conversation')}
          aria-label="Xóa cuộc trò chuyện"
          title="Xóa cuộc trò chuyện ở phía bạn"
          className="h-8 shrink-0 cursor-pointer gap-1.5 px-2.5 text-xs text-muted-foreground hover:bg-red-50 hover:text-destructive"
        >
          <Trash2 className="size-3.5" aria-hidden="true" />
          <span className="hidden sm:inline">Xóa hội thoại</span>
        </Button>
      </div>

      {/* Message Viewport */}
      <div
        ref={scrollContainerRef}
        onScroll={handleScroll}
        className="flex-1 space-y-3 overflow-y-auto bg-muted/20 p-4"
      >
        {messagesQuery.isLoading ? (
          <div className="space-y-3">
            <div className="flex justify-start">
              <Skeleton className="h-12 w-56 rounded-2xl" />
            </div>
            <div className="flex justify-end">
              <Skeleton className="h-12 w-64 rounded-2xl" />
            </div>
            <div className="flex justify-start">
              <Skeleton className="h-10 w-44 rounded-2xl" />
            </div>
          </div>
        ) : messagesQuery.isError ? (
          <Alert
            variant="destructive"
            className="border-red-200 bg-red-50 text-red-800"
          >
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertDescription className="flex flex-wrap items-center justify-between gap-2 text-xs text-current/90">
              <span>
                {messagesQuery.error?.message || 'Không thể tải lịch sử tin nhắn.'}
              </span>
              <Button
                type="button"
                size="sm"
                variant="outline"
                onClick={() => messagesQuery.refetch()}
                className="h-7 cursor-pointer bg-white text-xs"
              >
                Thử lại
              </Button>
            </AlertDescription>
          </Alert>
        ) : (
          <>
            {hasMoreOlder && (
              <div className="flex justify-center pb-2">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={loadingOlder}
                  onClick={handleLoadOlder}
                  className="h-8 cursor-pointer rounded-full bg-card text-xs shadow-xs"
                >
                  {loadingOlder ? (
                    <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                  ) : (
                    <ChevronUp className="size-3.5" aria-hidden="true" />
                  )}
                  Tải tin nhắn cũ hơn
                </Button>
              </div>
            )}

            {mergedMessages.length === 0 ? (
              <div className="flex flex-col items-center justify-center gap-2 py-12 text-center">
                <p className="text-sm font-medium text-foreground">
                  Chưa có tin nhắn nào
                </p>
                <p className="max-w-xs text-xs text-muted-foreground">
                  Hãy gửi lời chào để bắt đầu trao đổi với {counterpartyName}.
                </p>
              </div>
            ) : (
              mergedMessages.map((msg, idx) => {
                const isOwn = msg.senderId === currentUserId
                const isRecalled = Boolean(msg.recalled)
                const allowRecall = canRecallMessage(msg, currentUserId, myIdentityType)
                const isMenuOpen = openMenuMessageId === msg.id
                const currentDateKey = getDateKey(msg.createdAt)
                const prevDateKey =
                  idx > 0 ? getDateKey(mergedMessages[idx - 1].createdAt) : null
                const showDateDivider = currentDateKey && currentDateKey !== prevDateKey

                return (
                  <div key={msg.id} className="min-w-0 space-y-2">
                    {showDateDivider && (
                      <div className="flex justify-center py-1">
                        <span className="rounded-full border border-border/70 bg-card px-3 py-0.5 text-[11px] font-medium text-muted-foreground shadow-2xs">
                          {formatDateDivider(msg.createdAt)}
                        </span>
                      </div>
                    )}

                    <motion.div
                      initial={{ opacity: 0, y: 6 }}
                      animate={{ opacity: 1, y: 0 }}
                      transition={{ duration: 0.16 }}
                      className={`group flex min-w-0 ${
                        isOwn ? 'flex-col items-end' : 'items-end gap-2'
                      }`}
                    >
                      {!isOwn && (
                        <ParticipantAvatar
                          url={
                            msg.senderIdentityAvatarUrl ||
                            (isStoreCounterparty
                              ? counterpartyAvatarUrl || msg.senderAvatarUrl
                              : msg.senderAvatarUrl || counterpartyAvatarUrl)
                          }
                          alt={
                            msg.senderDisplayName ||
                            (isStoreCounterparty ? counterpartyName : msg.senderName)
                          }
                          isStore={
                            msg.senderIdentityType
                              ? msg.senderIdentityType === 'STORE'
                              : isStoreCounterparty
                          }
                          sizeClass="size-7 mb-5"
                          iconClass="size-3.5"
                        />
                      )}
                      <div className={`flex min-w-0 max-w-[85%] flex-col sm:max-w-[72%] ${isOwn ? 'items-end' : 'items-start'}`}>
                        {!isOwn && (
                          <span className="mb-1 max-w-full truncate px-1 text-[11px] font-medium text-muted-foreground">
                            {msg.senderDisplayName ||
                              (isStoreCounterparty ? counterpartyName : msg.senderName)}
                          </span>
                        )}

                        <div
                          className={`flex min-w-0 max-w-full items-center gap-1.5 ${
                            isOwn ? 'flex-row-reverse' : 'flex-row'
                          }`}
                        >
                          {isRecalled ? (
                            <div
                              className={`min-w-0 max-w-[calc(100%-2.25rem)] rounded-2xl border px-3.5 py-2 text-xs italic shadow-2xs ${
                                isOwn
                                  ? 'rounded-br-sm border-border/70 bg-muted/60 text-muted-foreground'
                                  : 'rounded-bl-sm border-border/70 bg-muted/40 text-muted-foreground'
                              }`}
                            >
                              <span className="inline-flex items-center gap-1.5">
                                <Ban className="size-3.5 shrink-0" aria-hidden="true" />
                                Tin nhắn đã được thu hồi
                              </span>
                            </div>
                          ) : (
                            <div
                              className={`min-w-0 max-w-[calc(100%-2.25rem)] rounded-2xl px-3.5 py-2.5 text-sm leading-relaxed shadow-2xs ${
                                isOwn
                                  ? 'rounded-br-sm bg-primary text-primary-foreground'
                                  : 'rounded-bl-sm border border-border/80 bg-card text-foreground'
                              }`}
                            >
                              {Array.isArray(msg.media) && msg.media.length > 0 && (
                                <div className={`min-w-0 max-w-full ${msg.content ? 'mb-2' : ''}`}>
                                  <ChatMessageMedia media={msg.media} isOwn={isOwn} />
                                </div>
                              )}
                              {msg.content && (
                                <p className="whitespace-pre-wrap break-words [overflow-wrap:anywhere]">
                                  {msg.content}
                                </p>
                              )}
                            </div>
                          )}

                          <div
                            className="relative shrink-0"
                            onClick={(e) => e.stopPropagation()}
                          >
                            <button
                              type="button"
                              aria-label="Thao tác tin nhắn"
                              aria-expanded={isMenuOpen}
                              aria-haspopup="menu"
                              disabled={isActionPending}
                              onClick={() =>
                                setOpenMenuMessageId((prev) => (prev === msg.id ? null : msg.id))
                              }
                              className={`flex size-7 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-opacity hover:bg-muted hover:text-foreground focus-visible:opacity-100 ${
                                isMenuOpen
                                  ? 'bg-muted text-foreground opacity-100'
                                  : 'opacity-100 md:opacity-0 md:group-hover:opacity-100'
                              }`}
                            >
                              <MoreVertical className="size-3.5" aria-hidden="true" />
                            </button>

                            {isMenuOpen && (
                              <div
                                role="menu"
                                className={`absolute bottom-full z-30 mb-1 min-w-[156px] rounded-xl border border-border bg-card p-1 shadow-lg ${
                                  isOwn ? 'right-0' : 'left-0'
                                }`}
                              >
                                <button
                                  type="button"
                                  role="menuitem"
                                  onClick={() => openConfirmDialog('delete-for-me', msg)}
                                  className="flex w-full cursor-pointer items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-xs font-medium text-foreground transition-colors hover:bg-muted"
                                >
                                  <Trash2 className="size-3.5 text-muted-foreground" aria-hidden="true" />
                                  Xóa ở phía tôi
                                </button>
                                {allowRecall && (
                                  <button
                                    type="button"
                                    role="menuitem"
                                    onClick={() => openConfirmDialog('recall', msg)}
                                    className="flex w-full cursor-pointer items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-xs font-medium text-destructive transition-colors hover:bg-red-50"
                                  >
                                    <RotateCcw className="size-3.5" aria-hidden="true" />
                                    Thu hồi
                                  </button>
                                )}
                              </div>
                            )}
                          </div>
                        </div>

                        <div className="mt-1 flex items-center gap-1.5 px-1 text-[10px] text-muted-foreground tabular-nums">
                          <span>{formatMessageTime(msg.createdAt)}</span>
                          {isOwn &&
                            msg.id === latestOwnMessageId &&
                            !isRecalled &&
                            msg.messageType !== 'SYSTEM' && (
                              <span
                                className={
                                  msg.read || msg.readAt != null
                                    ? 'font-medium text-primary'
                                    : 'text-muted-foreground'
                                }
                                title={
                                  msg.readAt
                                    ? `Đã xem lúc ${formatMessageTime(msg.readAt)}`
                                    : undefined
                                }
                              >
                                · {msg.read || msg.readAt != null ? 'Đã xem' : 'Đã gửi'}
                              </span>
                            )}
                        </div>
                      </div>
                    </motion.div>
                  </div>
                )
              })
            )}
            <div ref={bottomAnchorRef} />
          </>
        )}
      </div>

      {/* Composer */}
      <div className="border-t border-border/70 bg-card p-3">
        {sendError && (
          <Alert
            variant="destructive"
            className="mb-2.5 border-red-200 bg-red-50 py-2 text-red-800"
          >
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertDescription className="text-xs text-current/90">
              {sendError}
            </AlertDescription>
          </Alert>
        )}

        {isClosed ? (
          <p className="py-2 text-center text-xs text-muted-foreground">
            Cuộc hội thoại này đã đóng và không thể gửi thêm tin nhắn.
          </p>
        ) : (
          <>
            <ChatMediaPreviewStrip
              items={mediaUpload.items}
              validationError={localMediaError || mediaUpload.validationError}
              onClearValidationError={() => {
                setLocalMediaError(null)
                mediaUpload.clearValidationError()
              }}
              onRemove={(itemId) => {
                setLocalMediaError(null)
                mediaUpload.removeItem(itemId)
              }}
              onRetry={(itemId) => {
                setSendError(null)
                mediaUpload.retryItem(itemId)
              }}
              disabled={sendMutation.isPending}
            />

            <div className="flex items-end gap-2">
              <input
                ref={fileInputRef}
                type="file"
                multiple
                accept={getDefaultAcceptForPurpose('CHAT_MEDIA')}
                onChange={handleFilesSelected}
                className="hidden"
              />
              <Button
                type="button"
                variant="outline"
                size="icon"
                disabled={sendMutation.isPending || occupiedSlotCount >= CHAT_MEDIA_MAX_FILES}
                onClick={() => fileInputRef.current?.click()}
                aria-label="Đính kèm ảnh hoặc video"
                title="Đính kèm ảnh (tối đa 5) hoặc video (tối đa 1)"
                className="h-[42px] w-[42px] shrink-0 cursor-pointer rounded-xl"
              >
                <ImagePlus className="size-4 text-primary" aria-hidden="true" />
              </Button>

              <div className="relative min-w-0 flex-1">
                <textarea
                  rows={1}
                  maxLength={5000}
                  value={draft}
                  onChange={(e) => {
                    setDraft(e.target.value)
                    if (sendError) setSendError(null)
                  }}
                  onKeyDown={handleKeyDown}
                  disabled={sendMutation.isPending}
                  placeholder="Nhập tin nhắn... (Enter để gửi, Shift+Enter xuống dòng)"
                  aria-label="Nhập nội dung tin nhắn"
                  className="max-h-32 min-h-[42px] w-full resize-none rounded-xl border border-input bg-background px-3.5 py-2.5 text-sm shadow-2xs transition-[color,box-shadow] placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-60"
                />
                {draft.length > 4000 && (
                  <span className="mt-0.5 block text-right text-[10px] text-muted-foreground tabular-nums">
                    {draft.length}/5000
                  </span>
                )}
              </div>

              <motion.div whileTap={{ scale: canSend ? 0.96 : 1 }}>
                <Button
                  type="button"
                  onClick={handleSend}
                  disabled={!canSend}
                  aria-label="Gửi tin nhắn"
                  className="h-[42px] shrink-0 cursor-pointer rounded-xl px-4 font-semibold shadow-xs"
                >
                  {sendMutation.isPending ? (
                    <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  ) : (
                    <Send className="size-4" aria-hidden="true" />
                  )}
                  <span className="hidden sm:inline">Gửi</span>
                </Button>
              </motion.div>
            </div>
          </>
        )}
      </div>
      <ChatConfirmDialog
        open={Boolean(confirmState)}
        title={
          confirmState?.type === 'recall'
            ? 'Thu hồi tin nhắn?'
            : confirmState?.type === 'delete-conversation'
              ? 'Xóa cuộc trò chuyện?'
              : 'Xóa tin nhắn ở phía bạn?'
        }
        description={
          confirmState?.type === 'recall'
            ? 'Tin nhắn này sẽ được thu hồi với cả hai bên và không thể khôi phục nội dung hoặc tệp đính kèm.'
            : confirmState?.type === 'delete-conversation'
              ? 'Cuộc trò chuyện sẽ bị xóa khỏi danh sách của bạn. Lịch sử trò chuyện phía tài khoản người đối thoại không bị ảnh hưởng.'
              : 'Tin nhắn này sẽ chỉ bị ẩn khỏi lịch sử trò chuyện của bạn. Người đối thoại vẫn có thể xem bình thường.'
        }
        confirmLabel={
          confirmState?.type === 'recall'
            ? 'Thu hồi'
            : confirmState?.type === 'delete-conversation'
              ? 'Xóa cuộc trò chuyện'
              : 'Xóa ở phía tôi'
        }
        confirmVariant={confirmState?.type === 'delete-for-me' ? 'default' : 'destructive'}
        isPending={isActionPending}
        errorMessage={confirmError}
        onConfirm={handleConfirmAction}
        onCancel={closeConfirmDialog}
      />
    </div>
  )
}
