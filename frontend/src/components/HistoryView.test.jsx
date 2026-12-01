// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import '@testing-library/jest-dom/vitest'
import { getHistory, getHistoryEntry } from '../api/historyApi.js'
import { HistoryView } from './HistoryView.jsx'

vi.mock('../api/historyApi.js', () => ({
  getHistory: vi.fn(),
  getHistoryEntry: vi.fn(),
}))

const firstSummary = {
  id: '2d931510-d99f-494a-8c67-87feb05e1594',
  question: 'Как проверить статус стипендии?',
  status: 'FOUND',
  createdAt: '2026-11-30T12:00:00Z',
}
const secondSummary = {
  id: '2d931510-d99f-494a-8c67-87feb05e1595',
  question: 'Можно ли получить ответ по отпуску?',
  status: 'NOT_FOUND',
  createdAt: '2026-11-29T09:15:00Z',
}
const answer = {
  ...firstSummary,
  answerText: 'Сохранённое разъяснение.',
  sources: [{
    sourceId: 'SYNTHETIC-01',
    document: 'Тестовый документ',
    clause: 'пункт 4',
    quote: 'Синтетическая дословная цитата.',
    url: 'https://example.org/test-source',
    revision: 'Тестовая редакция',
    checkedAt: '2026-11-30',
  }],
  contacts: [{ organization: 'Тестовый офис', contact: 'Синтетический контакт' }],
  disclaimer: 'Синтетический дисклеймер.',
}

function page(items = [firstSummary, secondSummary], total = items.length, offset = 0) {
  return { items, total, limit: 50, offset }
}

function deferred() {
  let resolve
  let reject
  const promise = new Promise((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, resolve, reject }
}

afterEach(() => {
  cleanup()
  vi.clearAllMocks()
})

describe('экран истории', () => {
  it('показывает доступное состояние загрузки до ответа сервера', () => {
    getHistory.mockReturnValue(new Promise(() => {}))
    render(<HistoryView />)

    expect(screen.getByRole('status')).toHaveTextContent('Загружаем историю вопросов…')
    expect(screen.getByRole('region', { name: 'История вопросов' })).toHaveAttribute('aria-busy', 'true')
  })

  it('показывает сообщение для пустой истории только после успешной загрузки', async () => {
    getHistory.mockResolvedValue(page([], 0))
    render(<HistoryView onNewQuestion={vi.fn()} />)

    expect(await screen.findByText('У вас пока нет сохранённых вопросов.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Задать вопрос' })).toBeInTheDocument()
  })

  it('показывает вопросы, русские статусы и даты создания', async () => {
    getHistory.mockResolvedValue(page())
    render(<HistoryView />)

    expect(await screen.findByRole('heading', { name: firstSummary.question })).toBeInTheDocument()
    expect(screen.getByText('Ответ найден')).toBeInTheDocument()
    expect(screen.getByText('Нет в базе')).toBeInTheDocument()
    expect(document.querySelector(`time[datetime="${firstSummary.createdAt}"]`)).toBeInTheDocument()
    expect(document.querySelector(`time[datetime="${secondSummary.createdAt}"]`)).toBeInTheDocument()
  })

  it('показывает вуз у записи, а запись без вуза — «Вуз не выбран»', async () => {
    getHistory.mockResolvedValue(page([{ ...firstSummary, university: 'MAI' }, secondSummary]))
    render(<HistoryView universities={[{ code: 'MAI', name: 'МАИ' }]} />)

    expect(await screen.findByRole('heading', { name: firstSummary.question })).toBeInTheDocument()
    expect(screen.getAllByText(/^Вуз:/)).toHaveLength(1)
    expect(screen.getByText('Вуз: МАИ')).toBeInTheDocument()
    expect(screen.getByText('Вуз не выбран')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: secondSummary.question })).toBeInTheDocument()
  })

  it('открытая запись показывает метки источников', async () => {
    const user = userEvent.setup()
    getHistory.mockResolvedValue(page([{ ...firstSummary, university: 'MAI' }]))
    getHistoryEntry.mockResolvedValue({ ...answer, university: 'MAI', sources: [{ ...answer.sources[0], university: 'ALL' }] })
    render(<HistoryView universities={[{ code: 'MAI', name: 'МАИ' }]} />)

    await user.click(await screen.findByRole('button', { name: 'Открыть сохранённый ответ' }))

    expect(await screen.findByText('Федеральная норма')).toBeInTheDocument()
    expect(screen.getByText('Вуз: МАИ')).toBeInTheDocument()
  })

  it('открывает полную сохранённую запись в AnswerCard', async () => {
    const user = userEvent.setup()
    getHistory.mockResolvedValue(page([firstSummary]))
    getHistoryEntry.mockResolvedValue(answer)
    render(<HistoryView />)

    await user.click(await screen.findByRole('button', { name: 'Открыть сохранённый ответ' }))

    expect(await screen.findByText('Сохранённое разъяснение.')).toBeInTheDocument()
    expect(screen.getByText('Синтетическая дословная цитата.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Открыть источник: Тестовый документ' }))
      .toHaveAttribute('href', 'https://example.org/test-source')
    expect(screen.getByText('Синтетический дисклеймер.')).toBeInTheDocument()
    expect(getHistoryEntry).toHaveBeenCalledWith(firstSummary.id, expect.objectContaining({ signal: expect.any(AbortSignal) }))
  })

  it('показывает отдельное состояние загрузки при открытии записи', async () => {
    const user = userEvent.setup()
    getHistory.mockResolvedValue(page([firstSummary]))
    getHistoryEntry.mockReturnValue(new Promise(() => {}))
    render(<HistoryView />)

    await user.click(await screen.findByRole('button', { name: 'Открыть сохранённый ответ' }))

    expect(screen.getByRole('status')).toHaveTextContent('Загружаем сохранённый ответ…')
  })

  it('открывает сохранённый NOT_FOUND без источников и показывает контакты с дисклеймером', async () => {
    const user = userEvent.setup()
    const onNewQuestion = vi.fn()
    getHistory.mockResolvedValue(page([secondSummary]))
    getHistoryEntry.mockResolvedValue({
      ...secondSummary,
      answerText: 'Подтверждённого ответа в тестовой базе нет.',
      sources: [{ document: 'Не показывать этот синтетический источник' }],
      contacts: [{ organization: 'Тестовый студенческий офис', contact: 'Синтетический способ связи' }],
      disclaimer: 'Синтетический дисклеймер.',
    })
    render(<HistoryView onNewQuestion={onNewQuestion} />)

    await user.click(await screen.findByRole('button', { name: 'Открыть сохранённый ответ' }))

    expect(await screen.findByRole('heading', { name: 'Нет в базе' })).toBeInTheDocument()
    expect(screen.getByText('Подтверждённого ответа в тестовой базе нет.')).toBeInTheDocument()
    expect(screen.getByText('Тестовый студенческий офис')).toBeInTheDocument()
    expect(screen.getByText('Синтетический дисклеймер.')).toBeInTheDocument()
    expect(screen.queryByText('Не показывать этот синтетический источник')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Задать другой вопрос' }))
    expect(onNewQuestion).toHaveBeenCalledOnce()
  })

  it('даёт повторить загрузку списка после ошибки', async () => {
    const user = userEvent.setup()
    getHistory.mockRejectedValueOnce(new Error('Техническая ошибка')).mockResolvedValueOnce(page([firstSummary]))
    render(<HistoryView />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Не удалось загрузить историю вопросов.')
    await user.click(screen.getByRole('button', { name: 'Повторить загрузку истории' }))

    expect(await screen.findByRole('heading', { name: firstSummary.question })).toBeInTheDocument()
    expect(getHistory).toHaveBeenCalledTimes(2)
  })

  it('показывает отдельное сообщение, если сохранённая запись недоступна', async () => {
    const user = userEvent.setup()
    getHistory.mockResolvedValue(page([firstSummary]))
    const missingEntryError = new Error('Эта запись истории не найдена или больше недоступна.')
    missingEntryError.name = 'HistoryApiError'
    getHistoryEntry.mockRejectedValue(missingEntryError)
    render(<HistoryView />)

    await user.click(await screen.findByRole('button', { name: 'Открыть сохранённый ответ' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Эта запись истории не найдена или больше недоступна.')
    expect(screen.queryByText('Нет в базе')).not.toBeInTheDocument()
  })

  it('повторно загружает запись по явному действию после ошибки', async () => {
    const user = userEvent.setup()
    getHistory.mockResolvedValue(page([firstSummary]))
    getHistoryEntry.mockRejectedValueOnce(new Error('404')).mockResolvedValueOnce(answer)
    render(<HistoryView />)

    await user.click(await screen.findByRole('button', { name: 'Открыть сохранённый ответ' }))
    await user.click(await screen.findByRole('button', { name: 'Повторить загрузку ответа' }))

    expect(await screen.findByText('Сохранённое разъяснение.')).toBeInTheDocument()
    expect(getHistoryEntry).toHaveBeenCalledTimes(2)
  })

  it('не показывает устаревший ответ при быстром переключении записей', async () => {
    const user = userEvent.setup()
    const slowOldEntry = deferred()
    getHistory.mockResolvedValue(page())
    getHistoryEntry.mockImplementation((id) => id === firstSummary.id ? slowOldEntry.promise : Promise.resolve({
      ...answer,
      id: secondSummary.id,
      question: secondSummary.question,
      answerText: 'Актуальный ответ второй записи.',
      status: 'NOT_FOUND',
      sources: [],
    }))
    render(<HistoryView />)

    const openButtons = await screen.findAllByRole('button', { name: 'Открыть сохранённый ответ' })
    await user.click(openButtons[0])
    await user.click(await screen.findByRole('button', { name: 'К списку истории' }))
    await user.click((await screen.findAllByRole('button', { name: 'Открыть сохранённый ответ' }))[1])

    expect(await screen.findByText('Актуальный ответ второй записи.')).toBeInTheDocument()
    slowOldEntry.resolve(answer)
    await waitFor(() => expect(screen.queryByText('Сохранённое разъяснение.')).not.toBeInTheDocument())
  })

  it('загружает следующую страницу с доступным состоянием и не добавляет дубли по ID', async () => {
    const user = userEvent.setup()
    const nextPage = deferred()
    getHistory.mockResolvedValueOnce(page([firstSummary], 2)).mockReturnValueOnce(nextPage.promise)
    render(<HistoryView />)

    await user.click(await screen.findByRole('button', { name: 'Показать ещё' }))

    expect(screen.getByRole('status')).toHaveTextContent('Загружаем следующую страницу истории…')
    expect(screen.getByRole('region', { name: 'История вопросов' })).toHaveAttribute('aria-busy', 'true')
    expect(getHistory).toHaveBeenLastCalledWith({ limit: 50, offset: 1, signal: expect.any(AbortSignal) })

    nextPage.resolve(page([firstSummary, secondSummary], 2, 1))
    expect(await screen.findByRole('heading', { name: secondSummary.question })).toBeInTheDocument()
    expect(screen.getAllByRole('heading', { name: firstSummary.question })).toHaveLength(1)
  })
})
