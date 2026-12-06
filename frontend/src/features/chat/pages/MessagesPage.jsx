import { useMemo, useState } from 'react'
import { useLocation, useSearchParams } from 'react-router-dom'
import { AppShell } from '@/components/layout/AppShell'
import { ChatThread } from '@/features/chat/components/ChatThread'
import { ConversationList } from '@/features/chat/components/ConversationList'
import { NewConversationDialog } from '@/features/chat/components/NewConversationDialog'
import { useConversationsQuery } from '@/features/chat/hooks/useChat'
import { useAuth } from '@/hooks/useAuth'

export function MessagesPage() {
  const { user } = useAuth()
  const location = useLocation()
  const [searchParams, setSearchParams] = useSearchParams()
  const [searchQuery, setSearchQuery] = useState('')
  const [pageSize, setPageSize] = useState(20)
  const [newDialogOpen, setNewDialogOpen] = useState(false)
  const [openedConversation, setOpenedConversation] = useState(null)

  const roles = user?.roles || []
  const isCustomer = roles.includes('CUSTOMER')
  const isSeller = roles.includes('SELLER')
  const isAdmin = roles.includes('ADMIN')
  const canCreateNewConversation = isCustomer || isSeller || isAdmin

  const selectedParamId = searchParams.get('conversationId')
  const initialConversation = location.state?.initialConversation

  const conversationsQuery = useConversationsQuery({
    page: 0,
    size: pageSize,
  })

  const pageData = conversationsQuery.data?.data
  const conversations = useMemo(
    () => pageData?.content || [],
    [pageData],
  )
  const hasMore = pageData ? !pageData.last : false

  const activeConversation = useMemo(() => {
    if (!selectedParamId) return null
    const fromList = conversations.find(
      (c) => String(c.id) === String(selectedParamId),
    )
    if (fromList) return fromList
    if (
      openedConversation &&
      String(openedConversation.id) === String(selectedParamId)
    ) {
      return openedConversation
    }
    if (
      initialConversation &&
      String(initialConversation.id) === String(selectedParamId)
    ) {
      return initialConversation
    }
    return null
  }, [conversations, selectedParamId, openedConversation, initialConversation])

  const handleSelectConversation = (conv) => {
    setSearchParams({ conversationId: String(conv.id) })
  }

  const handleConversationOpened = (conv) => {
    setNewDialogOpen(false)
    if (conv?.id) {
      setOpenedConversation(conv)
      setSearchParams({ conversationId: String(conv.id) })
    }
  }

  const handleBackMobile = () => {
    setSearchParams({})
  }

  const handleConversationDeleted = (deletedId) => {
    if (openedConversation && String(openedConversation.id) === String(deletedId)) {
      setOpenedConversation(null)
    }
    setSearchParams({})
  }

  return (
    <AppShell fullViewport>
      <div className="flex h-full min-h-0 w-full flex-1 overflow-hidden bg-background">
        <div
          className={`h-full w-full shrink-0 overflow-hidden border-border/70 bg-card md:w-[320px] md:border-r lg:w-[340px] ${
            activeConversation ? 'hidden md:flex md:flex-col' : 'flex flex-col'
          }`}
        >
          <ConversationList
            conversations={conversations}
            currentUserId={user?.id}
            selectedId={activeConversation?.id}
            searchQuery={searchQuery}
            onSearchChange={setSearchQuery}
            onSelect={handleSelectConversation}
            canCreateNew={canCreateNewConversation}
            onNewConversation={() => setNewDialogOpen(true)}
            isLoading={conversationsQuery.isLoading}
            isError={conversationsQuery.isError}
            errorMessage={conversationsQuery.error?.message}
            onRetry={() => conversationsQuery.refetch()}
            hasMore={hasMore}
            isFetchingMore={conversationsQuery.isFetching}
            onLoadMore={() => setPageSize((s) => s + 20)}
          />
        </div>

        <div
          className={`h-full min-w-0 flex-1 overflow-hidden bg-background ${
            activeConversation ? 'flex flex-col' : 'hidden md:flex md:flex-col'
          }`}
        >
          <ChatThread
            key={activeConversation?.id || 'empty'}
            conversation={activeConversation}
            currentUserId={user?.id}
            onBackMobile={handleBackMobile}
            onConversationDeleted={handleConversationDeleted}
          />
        </div>
      </div>

      <NewConversationDialog
        open={newDialogOpen}
        user={user}
        isSeller={isSeller}
        onClose={() => setNewDialogOpen(false)}
        onConversationOpened={handleConversationOpened}
      />
    </AppShell>
  )
}
