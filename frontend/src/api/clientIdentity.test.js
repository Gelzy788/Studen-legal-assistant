// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { CLIENT_ID_STORAGE_KEY, getClientId } from './clientIdentity.js'

const EXISTING_ID = '3d813cbb-47fb-32ba-91df-831e1593ac29'
const NEW_ID = '550e8400-e29b-41d4-a716-446655440000'

function setCryptoRandomUUID(value) {
  vi.stubGlobal('crypto', { randomUUID: vi.fn(() => value) })
}

describe('анонимный идентификатор клиента', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  afterEach(() => {
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it('создаёт UUID и сохраняет его в localStorage', () => {
    setCryptoRandomUUID(NEW_ID)

    expect(getClientId()).toBe(NEW_ID)
    expect(localStorage.getItem(CLIENT_ID_STORAGE_KEY)).toBe(NEW_ID)
  })

  it('сохраняет канонический UUID без битов версии и не заменяет его', () => {
    const nilUuid = '00000000-0000-0000-0000-000000000000'
    localStorage.setItem(CLIENT_ID_STORAGE_KEY, nilUuid)
    setCryptoRandomUUID(NEW_ID)

    expect(getClientId()).toBe(nilUuid)
    expect(crypto.randomUUID).not.toHaveBeenCalled()
  })

  it('создаёт UUID v4 через getRandomValues, если randomUUID недоступен', () => {
    const values = Uint8Array.from({ length: 16 }, (_, index) => index)
    vi.stubGlobal('crypto', { getRandomValues: vi.fn((buffer) => {
      buffer.set(values)
      return buffer
    }) })

    expect(getClientId()).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i)
    expect(localStorage.getItem(CLIENT_ID_STORAGE_KEY)).toBe(getClientId())
  })

  it('повторно использует существующий корректный UUID без генерации нового', () => {
    localStorage.setItem(CLIENT_ID_STORAGE_KEY, EXISTING_ID)
    setCryptoRandomUUID(NEW_ID)

    expect(getClientId()).toBe(EXISTING_ID)
    expect(crypto.randomUUID).not.toHaveBeenCalled()
  })

  it('восстанавливает тот же UUID при повторной инициализации модуля', async () => {
    setCryptoRandomUUID(NEW_ID)
    expect(getClientId()).toBe(NEW_ID)

    vi.resetModules()
    const { getClientId: initializeAgain } = await import('./clientIdentity.js')

    expect(initializeAgain()).toBe(NEW_ID)
    expect(crypto.randomUUID).toHaveBeenCalledTimes(1)
  })

  it('заменяет некорректный идентификатор новым UUID', () => {
    localStorage.setItem(CLIENT_ID_STORAGE_KEY, 'not-a-uuid')
    setCryptoRandomUUID(NEW_ID)

    expect(getClientId()).toBe(NEW_ID)
    expect(localStorage.getItem(CLIENT_ID_STORAGE_KEY)).toBe(NEW_ID)
  })

  it('не выдаёт постоянный идентификатор, если запись в localStorage завершается ошибкой', () => {
    setCryptoRandomUUID(NEW_ID)
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('storage disabled', 'SecurityError')
    })

    expect(getClientId()).toBeNull()
  })

  it('возвращает null, если UUID невозможно сгенерировать', () => {
    vi.stubGlobal('crypto', { randomUUID: vi.fn(() => { throw new Error('unavailable') }) })

    expect(getClientId()).toBeNull()
  })
})
