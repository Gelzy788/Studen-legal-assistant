import { getClientId } from './clientIdentity.js'

const ASK_API = '/api/ask'
const VALID_STATUSES = new Set(['FOUND', 'NOT_FOUND', 'URGENT'])

// Тексты совпадают с теми, что QuestionForm умеет показывать студенту (SAFE_SUBMIT_ERRORS).
const DEFAULT_ERROR = 'Не удалось получить ответ. Попробуйте ещё раз.'
const UNAVAILABLE_ERROR = 'Сервис ответов пока недоступен. Попробуйте позже.'

export class AskApiError extends Error {
  /**
   * kind — что случилось (identity, network, unavailable, request, invalidResponse);
   * code и detail — поля ProblemDetail от backend, если он их прислал.
   */
  constructor(kind, { status = null, code = null, detail = null } = {}) {
    super(kind === 'unavailable' ? UNAVAILABLE_ERROR : DEFAULT_ERROR)
    this.name = 'AskApiError'
    this.kind = kind
    this.status = status
    this.code = code
    this.detail = detail
  }
}

function isObject(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

function isEntry(value) {
  return isObject(value)
    && typeof value.id === 'string'
    && typeof value.question === 'string'
    && VALID_STATUSES.has(value.status)
    && typeof value.answerText === 'string'
    && Array.isArray(value.sources)
    && typeof value.disclaimer === 'string'
    && Array.isArray(value.contacts)
}

/** Достаёт code и detail из тела ошибки ProblemDetail; если тело не JSON — null. */
async function readProblem(response) {
  try {
    const body = await response.json()
    return {
      code: typeof body?.code === 'string' ? body.code : null,
      detail: typeof body?.detail === 'string' ? body.detail : null,
    }
  } catch {
    return { code: null, detail: null }
  }
}

/** POST /api/ask: отправляет вопрос и возвращает запись в формате истории. */
export async function askQuestion(question, { signal } = {}) {
  const text = typeof question === 'string' ? question.trim() : ''
  if (!text) throw new AskApiError('request', { code: 'QUESTION_BLANK' })

  const clientId = getClientId()
  if (!clientId) throw new AskApiError('identity')

  let response
  try {
    response = await fetch(ASK_API, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        'X-Client-Id': clientId,
      },
      body: JSON.stringify({ question: text }),
      ...(signal ? { signal } : {}),
    })
  } catch (error) {
    if (error?.name === 'AbortError') throw error
    throw new AskApiError('network')
  }

  if (!response.ok) {
    const problem = await readProblem(response)
    const kind = response.status === 503 ? 'unavailable' : 'request'
    throw new AskApiError(kind, { status: response.status, ...problem })
  }

  let entry
  try {
    entry = await response.json()
  } catch {
    throw new AskApiError('invalidResponse')
  }
  if (!isEntry(entry)) throw new AskApiError('invalidResponse')
  return entry
}
