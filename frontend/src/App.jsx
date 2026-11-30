import { useState } from 'react'
import { QuestionForm } from './components/QuestionForm.jsx'
import { AnswerCard } from './components/AnswerCard.jsx'
import './App.css'

const SERVICE_UNAVAILABLE = 'Сервис ответов пока недоступен. Попробуйте позже.'

async function unavailableQuestionHandler() {
  throw new Error(SERVICE_UNAVAILABLE)
}

export default function App({ onSubmitQuestion = unavailableQuestionHandler } = {}) {
  const [answer, setAnswer] = useState(null)

  async function handleQuestionSubmit(question) {
    setAnswer(null)
    const receivedAnswer = await onSubmitQuestion(question)
    setAnswer(receivedAnswer)
  }

  return (
    <main className="app-shell">
      <header className="app-header">
        <h1>ПравИИло</h1>
        <p className="app-tagline">Справочная информация о правах и обязанностях студентов МАИ</p>
        <p className="app-disclaimer">
          Сервис предоставляет справочную информацию по официальным документам и не заменяет консультацию юриста или обращение в университет. Проверяйте актуальность документов; решение по конкретной ситуации принимает университет.
        </p>
      </header>
      <QuestionForm onSubmit={handleQuestionSubmit} />
      {answer && <AnswerCard entry={answer} />}
    </main>
  )
}
