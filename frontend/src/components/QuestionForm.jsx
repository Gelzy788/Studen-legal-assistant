import { useRef, useState } from 'react'
import { UNIVERSITY_UNKNOWN_ERROR } from '../api/askApi.js'
import { UniversitySelect } from './UniversitySelect.jsx'

const EMPTY_QUESTION_ERROR = 'Введите вопрос, чтобы получить ответ'
const DEFAULT_SUBMIT_ERROR = 'Не удалось получить ответ. Попробуйте ещё раз.'
const SAFE_SUBMIT_ERRORS = new Set([
  DEFAULT_SUBMIT_ERROR,
  'Сервис ответов пока недоступен. Попробуйте позже.',
  UNIVERSITY_UNKNOWN_ERROR,
])

function publicSubmitError(error) {
  return error instanceof Error && SAFE_SUBMIT_ERRORS.has(error.message) ? error.message : DEFAULT_SUBMIT_ERROR
}

export function QuestionForm({
  onSubmit,
  universities = [],
  university = null,
  onUniversityChange = () => {},
  universitiesLoadFailed = false,
}) {
  const [question, setQuestion] = useState('')
  const [validationError, setValidationError] = useState('')
  const [submitError, setSubmitError] = useState('')
  const [isLoading, setIsLoading] = useState(false)
  const questionRef = useRef(null)

  async function handleSubmit(event) {
    event.preventDefault()
    if (isLoading) return

    const normalizedQuestion = question.trim()
    if (!normalizedQuestion) {
      setValidationError(EMPTY_QUESTION_ERROR)
      questionRef.current?.focus()
      return
    }

    setValidationError('')
    setSubmitError('')
    setIsLoading(true)
    try {
      await onSubmit(normalizedQuestion)
    } catch (error) {
      setSubmitError(publicSubmitError(error))
    } finally {
      setIsLoading(false)
    }
  }

  function handleQuestionChange(event) {
    setQuestion(event.target.value)
    setValidationError('')
    setSubmitError('')
  }

  const describedBy = validationError
    ? 'question-privacy question-error'
    : 'question-privacy'

  return (
    <form className="question-form" onSubmit={handleSubmit} aria-busy={isLoading}>
      <h2>Задайте вопрос</h2>
      <p className="form-intro">Опишите ситуацию своими словами — мы поможем найти информацию в официальных документах.</p>

      <UniversitySelect
        universities={universities}
        value={university}
        onChange={(code) => {
          setSubmitError('')
          onUniversityChange(code)
        }}
        loadFailed={universitiesLoadFailed}
        disabled={isLoading}
      />

      <label className="field-label" htmlFor="question-input">Вопрос</label>
      <textarea
        ref={questionRef}
        id="question-input"
        name="question"
        rows={5}
        value={question}
        onChange={handleQuestionChange}
        placeholder="Например: сколько раз можно пересдать экзамен?"
        aria-invalid={validationError ? 'true' : 'false'}
        aria-describedby={describedBy}
        disabled={isLoading}
      />

      <p className="privacy-note" id="question-privacy">
        Не указывайте ФИО, номер группы и другие персональные данные. Текст вопроса может сохраняться в истории.
      </p>
      {validationError && <p className="form-error" id="question-error" role="alert">{validationError}</p>}
      {submitError && <p className="form-error" role="alert">{submitError}</p>}

      <button className="primary-button" type="submit" disabled={isLoading}>
        {isLoading ? 'Проверяем доступность сервиса…' : 'Получить ответ'}
      </button>
      {isLoading && <p className="loading-message" role="status">Проверяем доступность сервиса…</p>}
    </form>
  )
}
