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
