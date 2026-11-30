import { getClientId } from './clientIdentity.js'

const HISTORY_API = '/api/history'
const VALID_STATUSES = new Set(['FOUND', 'NOT_FOUND', 'URGENT'])

const MESSAGES = {
  identity: 'Не удалось сохранить анонимный идентификатор. История недоступна в этом браузере.',
  network: 'Не удалось подключиться к истории. Проверьте соединение и повторите попытку.',
  server: 'Сервис истории временно недоступен. Попробуйте ещё раз.',
  invalidResponse: 'Сервис истории вернул некорректный ответ. Попробуйте ещё раз позже.',
  request: 'Не удалось загрузить историю. Попробуйте ещё раз.',
  entryNotFound: 'Эта запись истории не найдена или больше недоступна.',
}

export class HistoryApiError extends Error {
  constructor(kind, message = MESSAGES[kind] || MESSAGES.request) {
    super(message)
    this.name = 'HistoryApiError'
    this.kind = kind
  }
}

function isObject(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

function isStatus(value) {
  return typeof value === 'string' && VALID_STATUSES.has(value)
}

function isDate(value) {
  return typeof value === 'string' && value.length > 0 && Number.isFinite(Date.parse(value))
}

function isSummary(value) {
  return isObject(value)
    && typeof value.id === 'string'
    && typeof value.question === 'string'
    && isStatus(value.status)
    && isDate(value.createdAt)
}

function isEntry(value) {
  return isSummary(value)
    && typeof value.answerText === 'string'
    && Array.isArray(value.sources)
    && typeof value.disclaimer === 'string'
    && Array.isArray(value.contacts)
}

function isHistoryPage(value) {
  return isObject(value)
    && Array.isArray(value.items)
    && value.items.every(isSummary)
    && Number.isInteger(value.total)
    && value.total >= 0
    && Number.isInteger(value.limit)
    && value.limit >= 1
    && value.limit <= 100
    && Number.isInteger(value.offset)
    && value.offset >= 0
}

async function request(path, { signal, entry = false } = {}) {
  const clientId = getClientId()
  if (!clientId) throw new HistoryApiError('identity')

  let response
  try {
    response = await fetch(path, {
      headers: {
        Accept: 'application/json',
        'X-Client-Id': clientId,
      },
      ...(signal ? { signal } : {}),
    })
  } catch (error) {
    if (error?.name === 'AbortError') throw error
    throw new HistoryApiError('network')
  }

  if (!response.ok) {
    if (entry && response.status === 404) throw new HistoryApiError('entryNotFound')
    if (response.status >= 500) throw new HistoryApiError('server')
    throw new HistoryApiError('request')
  }

  try {
    return await response.json()
  } catch {
    throw new HistoryApiError('invalidResponse')
  }
}

export async function getHistory({ limit = 50, offset = 0, signal } = {}) {
  if (!Number.isInteger(limit) || limit < 1 || limit > 100 || !Number.isInteger(offset) || offset < 0) {
    throw new HistoryApiError('request', 'Не удалось запросить историю с такими параметрами.')
  }

  const query = new URLSearchParams({ limit: String(limit), offset: String(offset) })
  const page = await request(`${HISTORY_API}?${query}`, { signal })
  if (!isHistoryPage(page)) throw new HistoryApiError('invalidResponse')
  return page
}

export async function getHistoryEntry(id, { signal } = {}) {
  if (typeof id !== 'string' || !id.trim()) throw new HistoryApiError('request')

  const entry = await request(`${HISTORY_API}/${encodeURIComponent(id)}`, { signal, entry: true })
  if (!isEntry(entry)) throw new HistoryApiError('invalidResponse')
  return entry
}
