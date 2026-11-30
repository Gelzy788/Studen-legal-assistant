const UNIVERSITIES_API = '/api/universities'

/** Код федеральных норм в источниках ответа. Это не вуз: в списке выбора его нет. */
export const FEDERAL_CODE = 'ALL'
export const FEDERAL_LABEL = 'Федеральная норма'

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
 * незнакомый код → сам код. Нет кода (старые записи) → null, метку не показываем.
 */
export function universityLabel(code, universities = []) {
  if (typeof code !== 'string' || !code.trim()) return null
  if (code === FEDERAL_CODE) return FEDERAL_LABEL
  const university = universities.find((item) => item.code === code)
  return university ? university.name : code
}
