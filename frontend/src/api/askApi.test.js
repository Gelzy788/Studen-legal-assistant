// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { CLIENT_ID_STORAGE_KEY } from './clientIdentity.js'
import { askQuestion } from './askApi.js'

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

function problem(status, code, detail) {
  return jsonResponse({ type: 'about:blank', title: 'Error', status, detail, code }, status)
}

describe('API вопроса', () => {
  beforeEach(() => {
    localStorage.clear()
    localStorage.setItem(CLIENT_ID_STORAGE_KEY, CLIENT_ID)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('отправляет POST /api/ask с вопросом и X-Client-Id', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(entry))
    vi.stubGlobal('fetch', fetchMock)

    await expect(askQuestion('  Тестовый вопрос?  ')).resolves.toEqual(entry)

    expect(fetchMock).toHaveBeenCalledWith('/api/ask', expect.objectContaining({
      method: 'POST',
      headers: expect.objectContaining({ 'X-Client-Id': CLIENT_ID, 'Content-Type': 'application/json' }),
      body: JSON.stringify({ question: 'Тестовый вопрос?' }),
    }))
  })

  it('передаёт код выбранного вуза полем university', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse({ ...entry, university: 'MAI' }))
    vi.stubGlobal('fetch', fetchMock)

    await expect(askQuestion('Тестовый вопрос?', { university: 'MAI' })).resolves.toMatchObject({ university: 'MAI' })
    expect(fetchMock).toHaveBeenCalledWith('/api/ask', expect.objectContaining({
      body: JSON.stringify({ question: 'Тестовый вопрос?', university: 'MAI' }),
    }))
  })

  it('не передаёт поле university, если вуз не выбран', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(entry))
    vi.stubGlobal('fetch', fetchMock)

    await askQuestion('Тестовый вопрос?', { university: null })

    expect(JSON.parse(fetchMock.mock.calls[0][1].body)).not.toHaveProperty('university')
  })

  it('показывает понятный текст для UNIVERSITY_UNKNOWN', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(problem(400, 'UNIVERSITY_UNKNOWN', 'Такого вуза нет в списке. Выберите вуз из списка.')))

    await expect(askQuestion('Тестовый вопрос?', { university: 'OLD' })).rejects.toMatchObject({
      kind: 'request',
      status: 400,
      code: 'UNIVERSITY_UNKNOWN',
      message: 'Выбранного вуза нет в списке. Выберите вуз заново или задайте вопрос без выбора вуза.',
    })
  })

  it.each(['NOT_FOUND', 'URGENT'])('возвращает ответ со статусом %s как обычную запись', async (status) => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse({ ...entry, status })))

    await expect(askQuestion('Тестовый вопрос?')).resolves.toMatchObject({ status })
  })

  it('разбирает ProblemDetail 503 в понятную ошибку недоступности', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(problem(503, 'LLM_UNAVAILABLE', 'Сервис временно недоступен')))

    await expect(askQuestion('Тестовый вопрос?')).rejects.toMatchObject({
      name: 'AskApiError',
      kind: 'unavailable',
      status: 503,
      code: 'LLM_UNAVAILABLE',
      detail: 'Сервис временно недоступен',
      message: 'Сервис ответов пока недоступен. Попробуйте позже.',
    })
  })

  it('разбирает ProblemDetail 400 и показывает общий текст ошибки', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(problem(400, 'QUESTION_TOO_LONG', 'Вопрос длиннее 1000 символов. Сократите его.')))

    await expect(askQuestion('Тестовый вопрос?')).rejects.toMatchObject({
      kind: 'request',
      status: 400,
      code: 'QUESTION_TOO_LONG',
      detail: 'Вопрос длиннее 1000 символов. Сократите его.',
      message: 'Не удалось получить ответ. Попробуйте ещё раз.',
    })
  })

  it('не падает, если тело ошибки не JSON', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('Bad Gateway', { status: 502 })))

    await expect(askQuestion('Тестовый вопрос?')).rejects.toMatchObject({
      kind: 'request',
      status: 502,
      code: null,
      detail: null,
    })
  })

  it('сообщает об отсутствии соединения без технического текста', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('private network detail')))

    await expect(askQuestion('Тестовый вопрос?')).rejects.toMatchObject({
      kind: 'network',
      message: 'Не удалось получить ответ. Попробуйте ещё раз.',
    })
  })

  it('отклоняет ответ не в формате записи истории', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse({ ...entry, status: 'MAYBE' })))

    await expect(askQuestion('Тестовый вопрос?')).rejects.toMatchObject({ kind: 'invalidResponse' })
  })

  it('не отправляет пустой вопрос и строку из пробелов', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)

    await expect(askQuestion('')).rejects.toMatchObject({ kind: 'request', code: 'QUESTION_BLANK' })
    await expect(askQuestion(' \t\n ')).rejects.toMatchObject({ kind: 'request', code: 'QUESTION_BLANK' })
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('не отправляет запрос без сохраняемого анонимного идентификатора', async () => {
    localStorage.clear()
    vi.stubGlobal('crypto', { randomUUID: vi.fn(() => { throw new Error('unavailable') }) })
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)

    await expect(askQuestion('Тестовый вопрос?')).rejects.toMatchObject({ kind: 'identity' })
    expect(fetchMock).not.toHaveBeenCalled()
  })
})
