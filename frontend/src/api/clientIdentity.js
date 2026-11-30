export const CLIENT_ID_STORAGE_KEY = 'pravilo.clientId'

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

function isUuid(value) {
  return typeof value === 'string' && UUID_PATTERN.test(value)
}

function generateUuid() {
  const cryptoApi = window.crypto
  if (typeof cryptoApi.randomUUID === 'function') {
    try {
      return cryptoApi.randomUUID()
    } catch {
      // Попробуем безопасный генератор ниже, если он доступен.
    }
  }
  if (typeof cryptoApi.getRandomValues !== 'function') return null

  const bytes = cryptoApi.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

export function getClientId() {
  let storage

  try {
    storage = window.localStorage
    const storedId = storage.getItem(CLIENT_ID_STORAGE_KEY)
    if (isUuid(storedId)) return storedId
  } catch {
    return null
  }

  let clientId
  try {
    clientId = generateUuid()
  } catch {
    return null
  }

  if (!isUuid(clientId)) return null

  try {
    storage.setItem(CLIENT_ID_STORAGE_KEY, clientId)
    return storage.getItem(CLIENT_ID_STORAGE_KEY) === clientId ? clientId : null
  } catch {
    return null
  }
}
