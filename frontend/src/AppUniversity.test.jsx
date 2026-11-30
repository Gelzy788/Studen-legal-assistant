// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import '@testing-library/jest-dom/vitest'
import App from './App.jsx'
import { AskApiError } from './api/askApi.js'
import { UNIVERSITY_STORAGE_KEY } from './api/universityChoice.js'

const universities = [{ code: 'MAI', name: 'МАИ' }]
const answer = {
  id: 'test-entry',
  question: 'Тестовый вопрос о пересдаче?',
  university: 'MAI',
  status: 'FOUND',
  answerText: 'Синтетический ответ.',
  sources: [{ sourceId: 'test-source', document: 'Тестовый документ', university: 'MAI' }],
  disclaimer: 'Синтетический дисклеймер.',
  contacts: [],
  createdAt: '2026-11-30T12:00:00Z',
}

function renderApp(props = {}) {
  const user = userEvent.setup()
  const loadUniversities = props.loadUniversities || vi.fn().mockResolvedValue(universities)
  const onSubmitQuestion = props.onSubmitQuestion || vi.fn().mockResolvedValue(answer)
  const view = render(<App loadUniversities={loadUniversities} onSubmitQuestion={onSubmitQuestion} />)
  return { user, onSubmitQuestion, view }
}

describe('выбор вуза в приложении', () => {
  beforeEach(() => {
    localStorage.clear()
    window.history.replaceState(null, '', '/#question')
  })

  afterEach(() => {
    cleanup()
    window.history.replaceState(null, '', '/')
    vi.restoreAllMocks()
  })

  it('по умолчанию вуз не выбран, варианты — из справочника', async () => {
    renderApp()
    const select = screen.getByRole('combobox', { name: 'Ваш вуз' })

    expect(await screen.findByRole('option', { name: 'МАИ' })).toBeInTheDocument()
    expect(select).toHaveValue('')
    expect(screen.getByRole('option', { name: 'Вуз не выбран' })).toBeInTheDocument()
    expect(screen.getByText('Без выбора вуза ответ строится только по федеральным нормам.')).toBeInTheDocument()
  })

  it('без выбора вуза отправляет вопрос без university', async () => {
    const { user, onSubmitQuestion } = renderApp()
    await screen.findByRole('option', { name: 'МАИ' })

    await user.type(screen.getByRole('textbox', { name: 'Вопрос' }), 'Тестовый вопрос?')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))

    expect(onSubmitQuestion).toHaveBeenCalledWith('Тестовый вопрос?', {})
  })

  it('сохраняет выбор в localStorage, передаёт вуз в вопрос и показывает метку', async () => {
    const { user, onSubmitQuestion } = renderApp()
    await screen.findByRole('option', { name: 'МАИ' })

    await user.selectOptions(screen.getByRole('combobox', { name: 'Ваш вуз' }), 'MAI')
    expect(localStorage.getItem(UNIVERSITY_STORAGE_KEY)).toBe('MAI')
    expect(screen.getByText('Ответ будет по документам МАИ и федеральным нормам.')).toBeInTheDocument()

    await user.type(screen.getByRole('textbox', { name: 'Вопрос' }), 'Тестовый вопрос о пересдаче?')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))

    expect(onSubmitQuestion).toHaveBeenCalledWith('Тестовый вопрос о пересдаче?', { university: 'MAI' })
    expect(await screen.findByText('Вуз: МАИ')).toBeInTheDocument()
    expect(document.querySelector('.source-owner')).toHaveTextContent('МАИ')
  })

  it('восстанавливает выбранный вуз после перезапуска страницы', async () => {
    localStorage.setItem(UNIVERSITY_STORAGE_KEY, 'MAI')
    renderApp()

    await screen.findByRole('option', { name: 'МАИ' })
    expect(screen.getByRole('combobox', { name: 'Ваш вуз' })).toHaveValue('MAI')
  })

  it('сохранённый код, которого нет в справочнике, считается «вуз не выбран»', async () => {
    localStorage.setItem(UNIVERSITY_STORAGE_KEY, 'OLD')
    const { user, onSubmitQuestion } = renderApp()
    await screen.findByRole('option', { name: 'МАИ' })

    expect(screen.getByRole('combobox', { name: 'Ваш вуз' })).toHaveValue('')
    await user.type(screen.getByRole('textbox', { name: 'Вопрос' }), 'Тестовый вопрос?')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))
    expect(onSubmitQuestion).toHaveBeenCalledWith('Тестовый вопрос?', {})
  })

  it('если справочник не загрузился, можно спросить по федеральным нормам', async () => {
    const { user, onSubmitQuestion } = renderApp({ loadUniversities: vi.fn().mockRejectedValue(new Error('offline')) })

    expect(await screen.findByText(/Не удалось загрузить список вузов/)).toBeInTheDocument()
    expect(screen.getAllByRole('option')).toHaveLength(1)
    await user.type(screen.getByRole('textbox', { name: 'Вопрос' }), 'Тестовый вопрос?')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))
    expect(onSubmitQuestion).toHaveBeenCalledWith('Тестовый вопрос?', {})
  })

  it('показывает понятный текст ошибки UNIVERSITY_UNKNOWN', async () => {
    const onSubmitQuestion = vi.fn().mockRejectedValue(new AskApiError('request', { status: 400, code: 'UNIVERSITY_UNKNOWN', detail: 'internal detail' }))
    const { user } = renderApp({ onSubmitQuestion })
    await screen.findByRole('option', { name: 'МАИ' })

    await user.selectOptions(screen.getByRole('combobox', { name: 'Ваш вуз' }), 'MAI')
    await user.type(screen.getByRole('textbox', { name: 'Вопрос' }), 'Тестовый вопрос?')
    await user.click(screen.getByRole('button', { name: 'Получить ответ' }))

    expect(await screen.findByRole('alert'))
      .toHaveTextContent('Выбранного вуза нет в списке. Выберите вуз заново или задайте вопрос без выбора вуза.')
    expect(screen.queryByText('internal detail')).not.toBeInTheDocument()
  })
})
