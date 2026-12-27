// Only unsynced changes belong in local storage. A saved answer comes from the session API.
export function draftKey(userId, sessionId) {
  return 'ai_exam_pending_' + userId + '_' + sessionId
}

export function readDraft(key) {
  try {
    const list = JSON.parse(localStorage.getItem(key) || '[]')
    return Array.isArray(list) ? list : []
  } catch {
    return []
  }
}

export function storeDraft(key, pending) {
  try {
    if (pending.size) localStorage.setItem(key, JSON.stringify([...pending.values()]))
    else localStorage.removeItem(key)
    return true
  } catch {
    return false
  }
}
