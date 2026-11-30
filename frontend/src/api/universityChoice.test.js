// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { UNIVERSITY_STORAGE_KEY, getSavedUniversity, saveUniversity } from './universityChoice.js'

describe('выбор вуза в браузере', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('по умолчанию вуз не выбран', () => {
    expect(getSavedUniversity()).toBeNull()
  })

  it('сохраняет код в pravilo.university и читает его обратно', () => {
    saveUniversity('MAI')

    expect(localStorage.getItem(UNIVERSITY_STORAGE_KEY)).toBe('MAI')
    expect(getSavedUniversity()).toBe('MAI')
  })

  it('«Вуз не выбран» удаляет сохранённый выбор', () => {
    saveUniversity('MAI')
    saveUniversity(null)

    expect(localStorage.getItem(UNIVERSITY_STORAGE_KEY)).toBeNull()
    expect(getSavedUniversity()).toBeNull()
  })

  it('не падает, если localStorage недоступен', () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('storage disabled', 'SecurityError')
    })
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new DOMException('storage disabled', 'SecurityError')
    })

    expect(() => saveUniversity('MAI')).not.toThrow()
    expect(getSavedUniversity()).toBeNull()
  })
})
