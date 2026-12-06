/**
 * Resolves counterparty and self participant display metadata without
 * cross-contaminating partial participant metadata with legacy identity guesses.
 */
export function resolveParticipantDisplay(conversation, currentUserId) {
  if (!conversation) {
    return {
      counterpartyName: 'Cuộc trò chuyện',
      counterpartyAvatarUrl: null,
      counterpartyIdentityType: null,
      counterpartyIdentityLabel: null,
      counterpartyRoleLabel: null,
      counterpartyStoreId: null,
      counterpartyUserId: null,
      isStoreCounterparty: false,
      myIdentityType: null,
      myIdentityLabel: null,
      myDisplayName: null,
    }
  }

  const myParticipant = conversation.myParticipant || null
  const counterparty = conversation.counterparty || null
  const hasMyParticipant = Boolean(myParticipant)
  const hasCounterparty = Boolean(counterparty)
  const isLegacyOnly = !hasMyParticipant && !hasCounterparty

  const hasLegacyCustomerPair =
    conversation.customerId != null && currentUserId != null
  const isLegacyCustomerSide =
    hasLegacyCustomerPair && conversation.customerId === currentUserId

  let myIdentityType = null
  let myIdentityLabel = null
  let myDisplayName = null

  if (hasMyParticipant) {
    myIdentityType = myParticipant.identityType || null
    myIdentityLabel =
      myParticipant.identityLabel ||
      (myIdentityType === 'STORE'
        ? 'Cửa hàng'
        : myIdentityType === 'USER'
          ? 'Cá nhân'
          : null)
    myDisplayName = myParticipant.displayName || null
  } else if (isLegacyOnly && hasLegacyCustomerPair) {
    myIdentityType = isLegacyCustomerSide ? 'USER' : 'STORE'
    myIdentityLabel = isLegacyCustomerSide ? 'Cá nhân' : 'Cửa hàng'
  }

  let counterpartyName = 'Cuộc trò chuyện'
  let counterpartyAvatarUrl = null
  let counterpartyIdentityType = null
  let counterpartyIdentityLabel = null
  let counterpartyRoleLabel = null
  let counterpartyStoreId = null
  let counterpartyUserId = null

  if (hasCounterparty) {
    counterpartyName = counterparty.displayName || 'Cuộc trò chuyện'
    counterpartyAvatarUrl = counterparty.avatarUrl || null
    counterpartyIdentityType = counterparty.identityType || null
    counterpartyIdentityLabel =
      counterparty.identityLabel ||
      (counterpartyIdentityType === 'STORE'
        ? 'Cửa hàng'
        : counterpartyIdentityType === 'USER'
          ? 'Cá nhân'
          : null)
    counterpartyRoleLabel = counterparty.roleLabel || null
    counterpartyStoreId =
      counterpartyIdentityType === 'STORE' ? counterparty.storeId || null : null
    counterpartyUserId =
      counterpartyIdentityType === 'USER' ? counterparty.userId || null : null
  } else if (isLegacyOnly) {
    if (hasLegacyCustomerPair) {
      counterpartyName =
        (isLegacyCustomerSide ? conversation.storeName : conversation.customerName) ||
        'Cuộc trò chuyện'
      counterpartyAvatarUrl = isLegacyCustomerSide
        ? conversation.storeLogoUrl || null
        : conversation.customerAvatarUrl || null
      counterpartyIdentityType = isLegacyCustomerSide ? 'STORE' : 'USER'
      counterpartyIdentityLabel = isLegacyCustomerSide ? 'Cửa hàng' : 'Cá nhân'
      counterpartyStoreId = isLegacyCustomerSide ? conversation.storeId || null : null
      counterpartyUserId = !isLegacyCustomerSide ? conversation.customerId || null : null
    } else if (conversation.storeName && !conversation.customerName) {
      counterpartyName = conversation.storeName
      counterpartyAvatarUrl = conversation.storeLogoUrl || null
    } else if (conversation.customerName && !conversation.storeName) {
      counterpartyName = conversation.customerName
      counterpartyAvatarUrl = conversation.customerAvatarUrl || null
    }
  } else if (hasLegacyCustomerPair) {
    // Only myParticipant exists: safely reuse legacy name/avatar when customerId
    // unambiguously identifies the other side, without inferring counterparty identity.
    counterpartyName =
      (isLegacyCustomerSide ? conversation.storeName : conversation.customerName) ||
      'Cuộc trò chuyện'
    counterpartyAvatarUrl = isLegacyCustomerSide
      ? conversation.storeLogoUrl || null
      : conversation.customerAvatarUrl || null
  }

  const isStoreCounterparty = counterpartyIdentityType === 'STORE'

  return {
    counterpartyName,
    counterpartyAvatarUrl,
    counterpartyIdentityType,
    counterpartyIdentityLabel,
    counterpartyRoleLabel,
    counterpartyStoreId,
    counterpartyUserId,
    isStoreCounterparty,
    myIdentityType,
    myIdentityLabel,
    myDisplayName,
  }
}
