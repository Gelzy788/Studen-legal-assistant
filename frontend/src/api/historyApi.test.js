// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { CLIENT_ID_STORAGE_KEY } from './clientIdentity.js'
import { getHistory, getHistoryEntry } from './historyApi.js'

const CLIENT_ID = '550e8400-e29b-41d4-a716-446655440000'
const entry = {
  id: '2d931510-d99f-494a-8c67-87feb05e1594',
  question: 'Тестовый вопрос?',
  status: 'FOUND',
  answerText: 'Синтетический ответ.',
  sources: [],
  disclaimer: 'Тестовый дисклеймер.',
  contacts: [],
  createdAt: '2026-11-30T12:00:00Z',
}

function jsonResponse(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

describe('API истории', () => {
  beforeEach(() => {
    localStorage.clear()
    localStorage.setItem(CLIENT_ID_STORAGE_KEY, CLIENT_ID)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('запрашивает страницу истории с пагинацией и X-Client-Id', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse({ items: [], total: 0, limit: 25, offset: 10 }))
    vi.stubGlobal('fetch', fetchMock)

    const page = await getHistory({ limit: 25, offset: 10 })

    expect(fetchMock).toHaveBeenCalledWith('/api/history?limit=25&offset=10', expect.objectContaining({
      headers: expect.objectContaining({ 'X-Client-Id': CLIENT_ID }),
    }))
    expect(page).toEqual({ items: [], total: 0, limit: 25, offset: 10 })
  })

  it('загружает полную запись по ID с тем же анонимным идентификатором', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(entry))
    vi.stubGlobal('fetch', fetchMock)

    await expect(getHistoryEntry(entry.id)).resolves.toEqual(entry)
    expect(fetchMock).toHaveBeenCalledWith(`/api/history/${entry.id}`, expect.objectContaining({
      headers: expect.objectContaining({ 'X-Client-Id': CLIENT_ID }),
    }))
  })

  it('передаёт разные UUID без смешивания записей двух клиентов', async () => {
    const anotherClientId = '7a901b8c-1338-4e70-b833-39f1b2628f79'
    const firstItem = { id: 'first-id', question: 'Вопрос клиента A?', status: 'NOT_FOUND', createdAt: '2026-11-30T12:00:00Z' }
    const secondItem = { id: 'second-id', question: 'Вопрос клиента B?', status: 'URGENT', createdAt: '2026-11-30T12:00:00Z' }
    const fetchMock = vi.fn((url, options) => jsonResponse({
      items: [options.headers['X-Client-Id'] === CLIENT_ID ? firstItem : secondItem],
      total: 1,
      limit: 50,
      offset: 0,
    }))
    vi.stubGlobal('fetch', fetchMock)

    const firstPage = await getHistory()
    localStorage.setItem(CLIENT_ID_STORAGE_KEY, anotherClientId)
    const secondPage = await getHistory()

    expect(firstPage.items[0].question).toBe('Вопрос клиента A?')
    expect(secondPage.items[0].question).toBe('Вопрос клиента B?')
    expect(fetchMock.mock.calls.map(([, options]) => options.headers['X-Client-Id']))
      .toEqual([CLIENT_ID, anotherClientId])
  })

  it('сообщает об ошибке сервера без выдачи технического текста', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse({ detail: 'internal sql error' }, 500)))

    await expect(getHistory()).rejects.toMatchObject({
      name: 'HistoryApiError',
      kind: 'server',
      message: 'Сервис истории временно недоступен. Попробуйте ещё раз.',
    })
  })

  it('сообщает об отсутствии соединения', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('private network detail')))

    await expect(getHistory()).rejects.toMatchObject({
      name: 'HistoryApiError',
      kind: 'network',
      message: 'Не удалось подключиться к истории. Проверьте соединение и повторите попытку.',
    })
  })

  it('отклоняет некорректный ответ списка', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse({ items: 'invalid', total: 0, limit: 50, offset: 0 })))

    await expect(getHistory()).rejects.toMatchObject({ kind: 'invalidResponse' })
  })

  it('отклоняет неразбираемый JSON сервера', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('{', {
      status: 200,
      headers: { 'Content-Type': 'application/json' },
    })))

    await expect(getHistory()).rejects.toMatchObject({ kind: 'invalidResponse' })
  })

  it('отличает HTTP 404 записи от статуса ответа NOT_FOUND', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse({ code: 'HISTORY_NOT_FOUND' }, 404)))

    await expect(getHistoryEntry(entry.id)).rejects.toMatchObject({
      kind: 'entryNotFound',
      message: 'Эта запись истории не найдена или больше недоступна.',
    })
  })

  it('не отправляет запрос без сохраняемого анонимного идентификатора', async () => {
    localStorage.clear()
    vi.stubGlobal('crypto', { randomUUID: vi.fn(() => { throw new Error('unavailable') }) })
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)

    await expect(getHistory()).rejects.toMatchObject({ kind: 'identity' })
    expect(fetchMock).not.toHaveBeenCalled()
  })
})
