// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import '@testing-library/jest-dom/vitest'
import App from './App.jsx'
import { QuestionForm } from './components/QuestionForm.jsx'
import { AnswerCard } from './components/AnswerCard.jsx'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

function renderForm(onSubmit = vi.fn()) {
  const user = userEvent.setup()
  render(<QuestionForm onSubmit={onSubmit} />)
  return { user, onSubmit, field: screen.getByRole('textbox', { name: 'Вопрос' }) }
}

describe('форма вопроса', () => {
  it('показывает ошибку при пустом поле и возвращает фокус', async () => {
    const { user, onSubmit, field } = renderForm()
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Введите вопрос, чтобы получить ответ')
    expect(field).toHaveFocus()
    expect(onSubmit).not.toHaveBeenCalled()
  })

  it('отклоняет строку из пробелов', async () => {
    const { user, onSubmit, field } = renderForm()
    await user.type(field, '   ')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Введите вопрос, чтобы получить ответ')
    expect(onSubmit).not.toHaveBeenCalled()
  })

  it.each(['\t', '\n', ' \t\n  '])('отклоняет пробельную строку %j', async (value) => {
    const { user, onSubmit, field } = renderForm()
    fireEvent.change(field, { target: { value } })
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Введите вопрос, чтобы получить ответ')
    expect(onSubmit).not.toHaveBeenCalled()
  })

  it('не выполняет HTTP-запрос и не вызывает обработчик для невалидного ввода', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    const { user } = renderForm()
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))
    expect(fetchMock).not.toHaveBeenCalled()
    expect(screen.getByRole('alert')).toBeInTheDocument()
  })

  it('связывает ошибку с полем через aria-атрибуты и убирает её после исправления', async () => {
    const { user, field } = renderForm()
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))
    expect(field).toHaveAttribute('aria-invalid', 'true')
    expect(field).toHaveAttribute('aria-describedby')
    await user.type(field, 'Вопрос о стипендии')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(field).toHaveAttribute('aria-invalid', 'false')
  })

  it.each(['{Enter}', ' '])('валидирует при активации кнопки клавишей %j', async (key) => {
    const { user, onSubmit } = renderForm()
    const button = screen.getByRole('button', { name: 'Получить ответ' })
    button.focus()
    await user.keyboard(key)
    expect(screen.getByRole('alert')).toHaveTextContent('Введите вопрос, чтобы получить ответ')
    expect(onSubmit).not.toHaveBeenCalled()
  })

  it('передаёт обработчику вопрос после trim()', async () => {
    const onSubmit = vi.fn().mockResolvedValue(undefined)
    const { user, field } = renderForm(onSubmit)
    await user.type(field, '  Где посмотреть положение о стипендии?  ')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))
    await waitFor(() => expect(onSubmit).toHaveBeenCalledWith('Где посмотреть положение о стипендии?'))
  })

  it('блокирует повторную отправку во время загрузки', async () => {
    let finishRequest
    const onSubmit = vi.fn(() => new Promise((resolve) => { finishRequest = resolve }))
    const { user, field } = renderForm(onSubmit)
    await user.type(field, 'Как узнать размер стипендии?')
    const button = screen.getByRole('button', { name: 'Получить ответ' })
    await user.click(button)
    expect(button).toBeDisabled()
    expect(screen.getByRole('status')).toHaveTextContent('Проверяем доступность сервиса…')
    await user.click(button)
    expect(onSubmit).toHaveBeenCalledTimes(1)
    finishRequest()
    await waitFor(() => expect(button).toBeEnabled())
  })

  it('сохраняет вопрос при технической ошибке', async () => {
    const onSubmit = vi.fn().mockRejectedValue(new Error('Сервис ответов пока недоступен. Попробуйте позже.'))
    const { user, field } = renderForm(onSubmit)
    await user.type(field, 'Как подать заявление на общежитие?')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Сервис ответов пока недоступен. Попробуйте позже.')
    expect(field).toHaveValue('Как подать заявление на общежитие?')
  })

  it('не показывает пользователю внутренний текст ошибки обработки', async () => {
    const onSubmit = vi.fn().mockRejectedValue(new Error('org.postgresql.SQLException: SELECT * FROM question_history; key=secret'))
    const { user, field } = renderForm(onSubmit)
    await user.type(field, 'Вопрос о правах студента')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Не удалось получить ответ. Попробуйте ещё раз.')
    expect(screen.queryByText(/SQLException|question_history|secret/)).not.toBeInTheDocument()
    expect(field).toHaveValue('Вопрос о правах студента')
  })

  it('добавляет перенос строки по Enter внутри многострочного поля', async () => {
    const { user, field } = renderForm()
    await user.type(field, 'Первая строка{Enter}Вторая строка')
    expect(field).toHaveValue('Первая строка\nВторая строка')
  })
})

const sourceOne = {
  sourceId: 'test-source-1',
  document: 'Тестовый документ (фиктивные данные для теста)',
  clause: 'пункт 2.1',
  quote: 'Тестовая дословная цитата.',
  url: 'https://example.org/test-document',
  revision: 'Тестовая редакция',
  checkedAt: '2026-11-28',
}

const foundEntry = {
  id: 'test-entry',
  question: 'Тестовый вопрос?',
  status: 'FOUND',
  answerText: 'Тестовое пояснение к синтетическому источнику.',
  sources: [sourceOne],
  disclaimer: 'Тестовый дисклеймер.',
  contacts: [{ organization: 'Тестовая организация', contact: 'Тестовый контакт', sourceUrl: 'https://example.org/contact' }],
  createdAt: '2026-11-28T12:00:00Z',
}

describe('карточка ответа и источников', () => {
  it('отображает текст ответа и исходный вопрос', () => {
    render(<AnswerCard entry={foundEntry} />)
    expect(screen.getByText('Тестовое пояснение к синтетическому источнику.')).toBeInTheDocument()
    expect(screen.getByText('Тестовый вопрос?')).toBeInTheDocument()
  })

  it('отображает название документа и пункт', () => {
    render(<AnswerCard entry={foundEntry} />)
    expect(screen.getByText('Тестовый документ (фиктивные данные для теста)')).toBeInTheDocument()
    expect(screen.getByText('пункт 2.1')).toBeInTheDocument()
  })

  it('выделяет дословную цитату отдельно от пояснения', () => {
    render(<AnswerCard entry={foundEntry} />)
    const quote = screen.getByText('Тестовая дословная цитата.')
    expect(quote.tagName).toBe('BLOCKQUOTE')
    expect(screen.getByText('Тестовое пояснение к синтетическому источнику.').tagName).not.toBe('BLOCKQUOTE')
  })

  it('показывает корректную кликабельную ссылку на источник', () => {
    render(<AnswerCard entry={foundEntry} />)
    const link = screen.getByRole('link', { name: 'Открыть источник: Тестовый документ (фиктивные данные для теста)' })
    expect(link).toHaveAttribute('href', 'https://example.org/test-document')
    expect(link).toHaveAttribute('rel', 'noopener noreferrer')
    expect(link).toHaveAttribute('target', '_blank')
  })

  it('выводит несколько источников отдельными карточками', () => {
    const entry = { ...foundEntry, sources: [sourceOne, { ...sourceOne, sourceId: 'test-source-2', document: 'Второй тестовый документ' }] }
    const { container } = render(<AnswerCard entry={entry} />)
    expect(screen.getByText('Тестовый документ (фиктивные данные для теста)')).toBeInTheDocument()
    expect(screen.getByText('Второй тестовый документ')).toBeInTheDocument()
    expect(container.querySelectorAll('.source-card')).toHaveLength(2)
  })

  it('показывает NOT_FOUND без источников', () => {
    render(<AnswerCard entry={{ ...foundEntry, status: 'NOT_FOUND', sources: [] }} />)
    expect(screen.getByText('Нет в базе')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Открыть источник/ })).not.toBeInTheDocument()
    expect(screen.getByText('Тестовый дисклеймер.')).toBeInTheDocument()
  })

  it('показывает направление и действие для NOT_FOUND без фиктивных источников', async () => {
    const user = userEvent.setup()
    const onNewQuestion = vi.fn()
    render(<AnswerCard entry={{
      ...foundEntry,
      status: 'NOT_FOUND',
      answerText: 'В доступных документах не найдено достаточно информации для ответа.',
      sources: [sourceOne],
    }} onNewQuestion={onNewQuestion} />)

    expect(screen.getByRole('heading', { name: 'Нет в базе' })).toBeInTheDocument()
    expect(screen.getByText('В доступных документах не найдено достаточно информации для ответа.')).toBeInTheDocument()
    expect(screen.getByText('Тестовая организация')).toBeInTheDocument()
    expect(screen.getByText('Тестовый дисклеймер.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Открыть источник/ })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Задать другой вопрос' }))
    expect(onNewQuestion).toHaveBeenCalledOnce()
  })

  it('игнорирует источники для NOT_FOUND, если они ошибочно присутствуют', () => {
    render(<AnswerCard entry={{ ...foundEntry, status: 'NOT_FOUND' }} />)
    expect(screen.queryByText('Тестовый документ (фиктивные данные для теста)')).not.toBeInTheDocument()
  })

  it('переживает отсутствие необязательных полей', () => {
    render(<AnswerCard entry={{ status: 'FOUND', answerText: 'Ответ без необязательных данных.' }} />)
    expect(screen.getByText('Ответ без необязательных данных.')).toBeInTheDocument()
  })

  it.each(['javascript:alert(1)', 'data:text/html,<script>alert(1)</script>', '/relative/path'])('не делает небезопасную ссылку %s кликабельной', (url) => {
    render(<AnswerCard entry={{ ...foundEntry, sources: [{ ...sourceOne, url }] }} />)
    expect(screen.queryByRole('link', { name: /Открыть источник/ })).not.toBeInTheDocument()
    expect(screen.getByText('Ссылка на источник недоступна.')).toBeInTheDocument()
  })

  it('безопасно отображает HTML и скрипты из ответа как текст', () => {
    const answerText = '<img src=x onerror=alert(1)><script>alert(2)</script>'
    const { container } = render(<AnswerCard entry={{ ...foundEntry, answerText }} />)
    expect(screen.getByText(answerText)).toBeInTheDocument()
    expect(container.querySelector('img')).not.toBeInTheDocument()
    expect(container.querySelector('script')).not.toBeInTheDocument()
  })

  it('показывает срочное направление первым и контакты с дисклеймером', () => {
    render(<AnswerCard entry={{ ...foundEntry, status: 'URGENT', answerText: 'Срочно обратитесь к человеку.\nЗатем проверьте справочную информацию.' }} />)
    expect(screen.getByRole('heading', { name: 'Острая ситуация' })).toBeInTheDocument()
    const urgent = screen.getByRole('alert')
    expect(urgent.compareDocumentPosition(screen.getByText('Тестовый вопрос?')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(screen.getByText('Тестовая организация')).toBeInTheDocument()
    expect(screen.getByText('Тестовый дисклеймер.')).toBeInTheDocument()
  })

  it('отображает редакцию и дату проверки, когда они заданы', () => {
    render(<AnswerCard entry={foundEntry} />)
    expect(screen.getByText('Редакция: Тестовая редакция')).toBeInTheDocument()
    expect(screen.getByText('Проверено: 2026-11-28')).toBeInTheDocument()
  })
})

describe('метки вуза в карточке ответа', () => {
  const universities = [{ code: 'MAI', name: 'МАИ' }]

  it('у каждого источника видно, чей это документ', () => {
    const entry = {
      ...foundEntry,
      university: 'MAI',
      sources: [
        { ...sourceOne, university: 'MAI' },
        { ...sourceOne, sourceId: 'test-source-2', document: 'Федеральный тестовый документ', university: 'ALL' },
      ],
    }
    const { container } = render(<AnswerCard entry={entry} universities={universities} />)

    const owners = [...container.querySelectorAll('.source-card .source-owner')].map((node) => node.textContent)
    expect(owners).toEqual(['МАИ', 'Федеральная норма'])
    expect(screen.getByText('Вуз: МАИ')).toBeInTheDocument()
  })

  it('старая запись без кода вуза показывается без меток', () => {
    const { container } = render(<AnswerCard entry={foundEntry} universities={universities} />)

    expect(container.querySelector('.source-owner')).not.toBeInTheDocument()
    expect(screen.queryByText(/^Вуз:/)).not.toBeInTheDocument()
    expect(screen.getByText('Тестовая дословная цитата.')).toBeInTheDocument()
  })
})

describe('приложение без API ответов', () => {
  it('передаёт ответ обработчика в карточку, включая цитату и ссылку', async () => {
    const user = userEvent.setup()
    const onSubmitQuestion = vi.fn().mockResolvedValue(foundEntry)
    render(<App onSubmitQuestion={onSubmitQuestion} />)
    const field = screen.getByRole('textbox', { name: 'Вопрос' })
    await user.type(field, '  Тестовый вопрос?  ')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))

    // Вуз не выбран → в обработчик не передаётся код вуза.
    expect(onSubmitQuestion).toHaveBeenCalledWith('Тестовый вопрос?', {})
    expect(await screen.findByRole('heading', { name: 'Ответ найден' })).toBeInTheDocument()
    expect(screen.getByText('Тестовая дословная цитата.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Открыть источник: Тестовый документ (фиктивные данные для теста)' }))
      .toHaveAttribute('href', 'https://example.org/test-document')
  })

  it('по умолчанию шлёт вопрос в /api/ask и показывает ошибку 503, сохраняя вопрос', async () => {
    const user = userEvent.setup()
    const fetchMock = vi.fn().mockResolvedValue(new Response(
      JSON.stringify({ status: 503, code: 'LLM_UNAVAILABLE', detail: 'Сервис временно недоступен' }),
      { status: 503, headers: { 'Content-Type': 'application/problem+json' } },
    ))
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    const field = screen.getByRole('textbox', { name: 'Вопрос' })
    await user.type(field, 'Сколько раз можно пересдавать экзамен?')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Сервис ответов пока недоступен. Попробуйте позже.')
    expect(field).toHaveValue('Сколько раз можно пересдавать экзамен?')
    expect(fetchMock).toHaveBeenCalledWith('/api/ask', expect.objectContaining({ method: 'POST' }))
  })
})
