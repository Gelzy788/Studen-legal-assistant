const UNIVERSITIES_API = '/api/universities'

/** Код федеральных норм в источниках ответа. Это не вуз: в списке выбора его нет. */
export const FEDERAL_CODE = 'ALL'
export const FEDERAL_LABEL = 'Федеральная норма'
/** Вопрос задан без выбора вуза. Старые записи (до выбора вуза) тоже без кода — показываем так же. */
export const NO_UNIVERSITY_LABEL = 'Вуз не выбран'

function hasCode(code) {
  return typeof code === 'string' && code.trim() !== ''
}

function isUniversity(value) {
  return value !== null
    && typeof value === 'object'
    && typeof value.code === 'string'
    && value.code.trim() !== ''
    && value.code !== FEDERAL_CODE
    && typeof value.name === 'string'
    && value.name.trim() !== ''
}

/** GET /api/universities → [{code, name}]. Любая ошибка — исключение: список тогда не показываем. */
export async function getUniversities({ signal } = {}) {
  const response = await fetch(UNIVERSITIES_API, {
    headers: { Accept: 'application/json' },
    ...(signal ? { signal } : {}),
  })
  if (!response.ok) throw new Error('universities request failed')

  const list = await response.json()
  if (!Array.isArray(list) || !list.every(isUniversity)) throw new Error('universities response is invalid')
  return list
}

/**
 * Подпись «чей документ / для какого вуза»: ALL → «Федеральная норма», код из справочника → его название,
 * незнакомый код → сам код. Нет кода → «Вуз не выбран».
 */
export function universityLabel(code, universities = []) {
  if (!hasCode(code)) return NO_UNIVERSITY_LABEL
  if (code === FEDERAL_CODE) return FEDERAL_LABEL
  const university = universities.find((item) => item.code === code)
  return university ? university.name : code
}

/** Строка под вопросом в ответе и в истории: «Вуз: МАИ» или «Вуз не выбран». */
export function universityLine(code, universities = []) {
  return hasCode(code) ? `Вуз: ${universityLabel(code, universities)}` : NO_UNIVERSITY_LABEL
}
