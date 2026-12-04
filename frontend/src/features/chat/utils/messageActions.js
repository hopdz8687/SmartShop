export function canRecallMessage(msg, currentUserId, myIdentityType) {
  if (!msg || msg.recalled) return false
  if (msg.messageType === 'SYSTEM') return false
  if (currentUserId == null || msg.senderId !== currentUserId) return false
  if (myIdentityType && msg.senderIdentityType && msg.senderIdentityType !== myIdentityType) {
    return false
  }
  return true
}

export function applyDeleteMessageForMeToList(messages, messageId) {
  if (!Array.isArray(messages)) return []
  return messages.filter((m) => m.id !== messageId)
}

export function applyRecalledMessageToList(messages, updatedMessage) {
  if (!Array.isArray(messages)) return []
  if (!updatedMessage?.id) return messages
  return messages.map((m) => (m.id === updatedMessage.id ? updatedMessage : m))
}

export function getLatestUnreadIncomingMessageId(messages, currentUserId) {
  if (!Array.isArray(messages) || currentUserId == null) return null
  let latestId = null
  for (const msg of messages) {
    if (!msg || typeof msg.id !== 'number' || msg.id <= 0) continue
    if (msg.senderId == null || msg.senderId === currentUserId) continue
    if (msg.messageType === 'SYSTEM') continue
    if (msg.recalled || msg.recalledAt != null) continue
    if (msg.deletedForMe || msg.deletedAt != null) continue
    if (msg.read || msg.readAt != null) continue
    if (latestId === null || msg.id > latestId) {
      latestId = msg.id
    }
  }
  return latestId
}

export function getLatestOwnMessageId(messages, currentUserId) {
  if (!Array.isArray(messages) || currentUserId == null) return null
  let latestId = null
  for (const msg of messages) {
    if (!msg || typeof msg.id !== 'number' || msg.id <= 0) continue
    if (msg.senderId !== currentUserId) continue
    if (msg.messageType === 'SYSTEM') continue
    if (latestId === null || msg.id > latestId) {
      latestId = msg.id
    }
  }
  return latestId
}

export function formatUnreadBadgeCount(count) {
  if (typeof count !== 'number' || count <= 0) return null
  return count > 99 ? '99+' : String(count)
}
