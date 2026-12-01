// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { getUniversities, universityLabel, universityLine } from './universityApi.js'

const universities = [{ code: 'MAI', name: 'МАИ' }]

function jsonResponse(data, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } })
}

describe('справочник вузов', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('загружает список GET /api/universities', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(universities))
    vi.stubGlobal('fetch', fetchMock)

    await expect(getUniversities()).resolves.toEqual(universities)
    expect(fetchMock).toHaveBeenCalledWith('/api/universities', expect.objectContaining({
      headers: expect.objectContaining({ Accept: 'application/json' }),
    }))
  })

  it('отклоняет ошибку сервера', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse({ detail: 'error' }, 500)))

    await expect(getUniversities()).rejects.toThrow()
  })

  it.each([
    [{ items: universities }],
    [[{ code: 'MAI' }]],
    [[{ code: 'ALL', name: 'Федеральные нормы' }]],
  ])('отклоняет некорректный ответ %j', async (body) => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(body)))

    await expect(getUniversities()).rejects.toThrow()
  })
})

describe('подпись вуза', () => {
  it('показывает ALL как «Федеральная норма»', () => {
    expect(universityLabel('ALL', universities)).toBe('Федеральная норма')
  })

  it('показывает название вуза из справочника', () => {
    expect(universityLabel('MAI', universities)).toBe('МАИ')
  })

  it('показывает код, если вуза нет в справочнике', () => {
    expect(universityLabel('DEMO', universities)).toBe('DEMO')
  })

  it.each([null, undefined, '', 42])('без кода показывает «Вуз не выбран» (%j)', (code) => {
    expect(universityLabel(code, universities)).toBe('Вуз не выбран')
    expect(universityLine(code, universities)).toBe('Вуз не выбран')
  })

  it('строка вуза для выбранного вуза — «Вуз: МАИ»', () => {
    expect(universityLine('MAI', universities)).toBe('Вуз: МАИ')
  })
})
