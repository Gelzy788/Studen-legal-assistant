export const UNIVERSITY_STORAGE_KEY = 'pravilo.university'

/** Выбранный вуз из localStorage (код, например MAI) или null — вуз не выбран. */
export function getSavedUniversity() {
  try {
    const code = window.localStorage.getItem(UNIVERSITY_STORAGE_KEY)
    return typeof code === 'string' && code.trim() ? code : null
  } catch {
    return null
  }
}

/** Запоминает выбор в браузере; null — «Вуз не выбран». Ошибку хранилища молча пропускаем. */
export function saveUniversity(code) {
  try {
    if (code) window.localStorage.setItem(UNIVERSITY_STORAGE_KEY, code)
    else window.localStorage.removeItem(UNIVERSITY_STORAGE_KEY)
  } catch {
    // Выбор просто не переживёт обновление страницы — задать вопрос это не мешает.
  }
}
