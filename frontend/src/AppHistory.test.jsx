// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import '@testing-library/jest-dom/vitest'
import App from './App.jsx'
import { CLIENT_ID_STORAGE_KEY } from './api/clientIdentity.js'

const CLIENT_ID = '550e8400-e29b-41d4-a716-446655440000'
const savedAnswer = {
  id: '2d931510-d99f-494a-8c67-87feb05e1594',
  question: 'Синтетический вопрос для теста?',
  status: 'FOUND',
  answerText: 'Синтетический сохранённый ответ.',
  sources: [],
  disclaimer: 'Синтетический дисклеймер.',
  contacts: [],
  createdAt: '2026-11-30T12:00:00Z',
}

function response(data) {
  return new Response(JSON.stringify(data), { status: 200, headers: { 'Content-Type': 'application/json' } })
}

function mockHistoryApi(fetchMock, items = [savedAnswer]) {
  fetchMock.mockImplementation((url) => {
    if (String(url) === '/api/universities') return Promise.resolve(response([{ code: 'MAI', name: 'МАИ' }]))
    if (String(url).startsWith('/api/history?')) {
      return Promise.resolve(response({ items: items.map(({ answerText, sources, disclaimer, contacts, ...summary }) => summary), total: items.length, limit: 50, offset: 0 }))
    }
    const id = String(url).split('/').at(-1)
    return Promise.resolve(items.some((item) => item.id === id) ? response(items.find((item) => item.id === id)) : response({ code: 'HISTORY_NOT_FOUND' }))
  })
}

describe('навигация и сохранение истории в приложении', () => {
  beforeEach(() => {
    localStorage.clear()
    vi.stubGlobal('crypto', { randomUUID: vi.fn(() => CLIENT_ID) })
    window.history.replaceState(null, '', '/#question')
  })

  afterEach(() => {
    cleanup()
    window.history.replaceState(null, '', '/')
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it('создаёт анонимный UUID уже при первом открытии экрана вопроса', () => {
    render(<App />)

    expect(localStorage.getItem(CLIENT_ID_STORAGE_KEY)).toBe(CLIENT_ID)
  })

  it('предупреждает, если анонимный идентификатор не удалось сохранить', () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('storage disabled', 'SecurityError')
    })

    render(<App />)

    expect(screen.getByRole('status')).toHaveTextContent('История может быть недоступна после обновления страницы.')
  })

  it('загружает историю по текущему UUID и открывает полную запись', async () => {
    window.history.replaceState(null, '', '/#history')
    const user = userEvent.setup()
    const fetchMock = vi.fn()
    mockHistoryApi(fetchMock)
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)

    expect(await screen.findByRole('heading', { name: savedAnswer.question })).toBeInTheDocument()
    expect(localStorage.getItem(CLIENT_ID_STORAGE_KEY)).toBe(CLIENT_ID)
    expect(fetchMock).toHaveBeenCalledWith('/api/history?limit=50&offset=0', expect.objectContaining({
      headers: expect.objectContaining({ 'X-Client-Id': CLIENT_ID }),
    }))

    await user.click(screen.getByRole('button', { name: 'Открыть сохранённый ответ' }))
    expect(await screen.findByText(savedAnswer.answerText)).toBeInTheDocument()
    expect(screen.getByText(savedAnswer.disclaimer)).toBeInTheDocument()
  })

  it('повторно загружает список при перемонтировании с прежним UUID', async () => {
    window.history.replaceState(null, '', '/#history')
    const fetchMock = vi.fn()
    mockHistoryApi(fetchMock)
    vi.stubGlobal('fetch', fetchMock)

    const firstMount = render(<App />)
    expect(await screen.findByRole('heading', { name: savedAnswer.question })).toBeInTheDocument()
    firstMount.unmount()
    render(<App />)

    // Справочник вузов тоже запрашивается при монтировании — здесь считаем только запросы истории.
    const historyCalls = () => fetchMock.mock.calls.filter(([url]) => String(url).startsWith('/api/history'))
    await waitFor(() => expect(historyCalls()).toHaveLength(2))
    expect(historyCalls().map(([url, options]) => [url, options.headers['X-Client-Id']]))
      .toEqual([
        ['/api/history?limit=50&offset=0', CLIENT_ID],
        ['/api/history?limit=50&offset=0', CLIENT_ID],
      ])
    expect(screen.getByRole('heading', { name: savedAnswer.question })).toBeInTheDocument()
  })

  it('позволяет переключаться между вопросом и историей через навигацию', async () => {
    const user = userEvent.setup()
    const fetchMock = vi.fn()
    mockHistoryApi(fetchMock)
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)

    expect(screen.getByRole('heading', { name: 'Задайте вопрос' })).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'История' }))
    expect(await screen.findByRole('heading', { name: savedAnswer.question })).toBeInTheDocument()
    expect(window.location.hash).toBe('#history')

    await user.click(screen.getByRole('link', { name: 'Вопрос' }))
    expect(await screen.findByRole('heading', { name: 'Задайте вопрос' })).toBeInTheDocument()
    expect(window.location.hash).toBe('#question')
  })

  it('перечитывает серверную историю после ответа и не добавляет дубль на клиенте', async () => {
    const user = userEvent.setup()
    const storedItems = []
    const fetchMock = vi.fn().mockImplementation((url) => {
      if (String(url).startsWith('/api/history?')) {
        const items = storedItems.map(({ answerText, sources, disclaimer, contacts, ...summary }) => summary)
        return Promise.resolve(response({ items, total: items.length, limit: 50, offset: 0 }))
      }
      return Promise.resolve(response(storedItems[0]))
    })
    vi.stubGlobal('fetch', fetchMock)
    const onSubmitQuestion = vi.fn(async (question) => {
      storedItems.push({ ...savedAnswer, question })
      return { ...savedAnswer, question }
    })
    render(<App onSubmitQuestion={onSubmitQuestion} />)

    await user.type(screen.getByRole('textbox', { name: 'Вопрос' }), 'Синтетический вопрос для теста?')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))
    expect(await screen.findByText(savedAnswer.answerText)).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'История' }))

    expect(await screen.findByRole('heading', { name: savedAnswer.question })).toBeInTheDocument()
    expect(screen.getAllByRole('heading', { name: savedAnswer.question })).toHaveLength(1)
  })
})
