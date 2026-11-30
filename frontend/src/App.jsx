import { useEffect, useState } from 'react'
import { QuestionForm } from './components/QuestionForm.jsx'
import { AnswerCard } from './components/AnswerCard.jsx'
import { HistoryView } from './components/HistoryView.jsx'
import { getClientId } from './api/clientIdentity.js'
import { askQuestion } from './api/askApi.js'
import { getUniversities } from './api/universityApi.js'
import { getSavedUniversity, saveUniversity } from './api/universityChoice.js'
import './App.css'

function currentScreen() {
  return window.location.hash === '#history' ? 'history' : 'question'
}

export default function App({ onSubmitQuestion = askQuestion, loadUniversities = getUniversities } = {}) {
  const [answer, setAnswer] = useState(null)
  const [screen, setScreen] = useState(currentScreen)
  const [clientIdentityAvailable] = useState(() => Boolean(getClientId()))
  const [universities, setUniversities] = useState([])
  const [universitiesLoadFailed, setUniversitiesLoadFailed] = useState(false)
  const [savedUniversity, setSavedUniversity] = useState(getSavedUniversity)

  // Сохранённый код считается выбранным, только если такой вуз есть в загруженном справочнике.
  const university = universities.some((item) => item.code === savedUniversity) ? savedUniversity : null

  useEffect(() => {
    const controller = new AbortController()
    loadUniversities({ signal: controller.signal })
      .then((list) => setUniversities(list))
      .catch((error) => {
        if (error?.name !== 'AbortError') setUniversitiesLoadFailed(true)
      })
    return () => controller.abort()
  }, [loadUniversities])

  useEffect(() => {
    function syncScreenWithLocation() {
      setScreen(currentScreen())
    }
    window.addEventListener('hashchange', syncScreenWithLocation)
    return () => window.removeEventListener('hashchange', syncScreenWithLocation)
  }, [])

  function navigateTo(nextScreen) {
    const hash = nextScreen === 'history' ? '#history' : '#question'
    if (window.location.hash !== hash) window.location.hash = hash
    setScreen(nextScreen)
  }

  function handleUniversityChange(code) {
    setSavedUniversity(code)
    saveUniversity(code)
  }

  async function handleQuestionSubmit(question) {
    setAnswer(null)
    const receivedAnswer = await onSubmitQuestion(question, university ? { university } : {})
    setAnswer(receivedAnswer)
  }

  function startNewQuestion() {
    setAnswer(null)
    navigateTo('question')
  }

  return (
    <main className="app-shell">
      <header className="app-header">
        <h1>ПравИИло</h1>
        <p className="app-tagline">Справочная информация о правах и обязанностях студентов МАИ</p>
        <p className="app-disclaimer">
          Сервис предоставляет справочную информацию по официальным документам и не заменяет консультацию юриста или обращение в университет. Проверяйте актуальность документов; решение по конкретной ситуации принимает университет.
        </p>
        <nav className="app-navigation" aria-label="Основная навигация">
          <a href="#question" aria-current={screen === 'question' ? 'page' : undefined}>Вопрос</a>
          <a href="#history" aria-current={screen === 'history' ? 'page' : undefined}>История</a>
        </nav>
        {!clientIdentityAvailable && (
          <p className="identity-warning" role="status">
            Не удалось создать или сохранить анонимный идентификатор. История может быть недоступна после обновления страницы.
          </p>
        )}
      </header>
      {screen === 'history' ? (
        <HistoryView onBack={startNewQuestion} onNewQuestion={startNewQuestion} universities={universities} />
      ) : (
        <>
          <QuestionForm
            onSubmit={handleQuestionSubmit}
            universities={universities}
            university={university}
            onUniversityChange={handleUniversityChange}
            universitiesLoadFailed={universitiesLoadFailed}
          />
          {answer && <AnswerCard entry={answer} onNewQuestion={startNewQuestion} universities={universities} />}
        </>
      )}
    </main>
  )
}
