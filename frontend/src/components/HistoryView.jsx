import { useEffect, useRef, useState } from 'react'
import { getHistory, getHistoryEntry } from '../api/historyApi.js'
import { AnswerCard } from './AnswerCard.jsx'
import { universityLabel } from '../api/universityApi.js'
import './HistoryView.css'

const PAGE_SIZE = 50
const STATUS_LABELS = {
  FOUND: 'Ответ найден',
  NOT_FOUND: 'Нет в базе',
  URGENT: 'Нужен человек',
}

function displayDate(value) {
  const date = new Date(value)
  if (!Number.isFinite(date.getTime())) return value
  return new Intl.DateTimeFormat('ru-RU', { dateStyle: 'medium', timeStyle: 'short' }).format(date)
}

function uniqueEntries(entries) {
  const seen = new Set()
  return entries.filter((entry) => {
    if (seen.has(entry.id)) return false
    seen.add(entry.id)
    return true
  })
}

function publicError(error, fallback) {
  return error?.name === 'HistoryApiError' && typeof error.message === 'string'
    ? error.message
    : fallback
}

export function HistoryView({ onBack, onNewQuestion, universities = [] }) {
  const [items, setItems] = useState([])
  const [total, setTotal] = useState(0)
  const [nextOffset, setNextOffset] = useState(0)
  const [isLoading, setIsLoading] = useState(true)
  const [loadError, setLoadError] = useState('')
  const [isLoadingMore, setIsLoadingMore] = useState(false)
  const [loadMoreError, setLoadMoreError] = useState('')
  const [reloadToken, setReloadToken] = useState(0)
  const [selectedId, setSelectedId] = useState(null)
  const [entry, setEntry] = useState(null)
  const [isLoadingEntry, setIsLoadingEntry] = useState(false)
  const [entryError, setEntryError] = useState('')
  const [entryRetryToken, setEntryRetryToken] = useState(0)
  const loadMoreController = useRef(null)

  useEffect(() => {
    const controller = new AbortController()
    let active = true
    setIsLoading(true)
    setLoadError('')
    setItems([])
    setTotal(0)
    setNextOffset(0)

    getHistory({ limit: PAGE_SIZE, offset: 0, signal: controller.signal })
      .then((page) => {
        if (!active) return
        setItems(uniqueEntries(page.items))
        setTotal(page.total)
        setNextOffset(page.offset + page.items.length)
      })
      .catch((error) => {
        if (!active || error?.name === 'AbortError') return
        setLoadError(publicError(error, 'Не удалось загрузить историю вопросов.'))
      })
      .finally(() => {
        if (active) setIsLoading(false)
      })

    return () => {
      active = false
      controller.abort()
    }
  }, [reloadToken])

  useEffect(() => {
    if (!selectedId) {
      setEntry(null)
      setEntryError('')
      setIsLoadingEntry(false)
      return undefined
    }

    const controller = new AbortController()
    let active = true
    setEntry(null)
    setEntryError('')
    setIsLoadingEntry(true)

    getHistoryEntry(selectedId, { signal: controller.signal })
      .then((savedEntry) => {
        if (active) setEntry(savedEntry)
      })
      .catch((error) => {
        if (!active || error?.name === 'AbortError') return
        setEntryError(publicError(error, 'Не удалось открыть сохранённый ответ. Попробуйте ещё раз.'))
      })
      .finally(() => {
        if (active) setIsLoadingEntry(false)
      })

    return () => {
      active = false
      controller.abort()
    }
  }, [selectedId, entryRetryToken])

  useEffect(() => () => loadMoreController.current?.abort(), [])

  async function loadNextPage() {
    if (isLoadingMore || nextOffset >= total) return
    loadMoreController.current?.abort()
    const controller = new AbortController()
    loadMoreController.current = controller
    setIsLoadingMore(true)
    setLoadMoreError('')

    try {
      const page = await getHistory({ limit: PAGE_SIZE, offset: nextOffset, signal: controller.signal })
      setItems((current) => uniqueEntries([...current, ...page.items]))
      setTotal(page.total)
      setNextOffset(page.offset + page.items.length)
    } catch (error) {
      if (error?.name !== 'AbortError') {
        setLoadMoreError(publicError(error, 'Не удалось загрузить следующие вопросы.'))
      }
    } finally {
      if (!controller.signal.aborted) setIsLoadingMore(false)
    }
  }

  function openEntry(id) {
    setSelectedId(id)
  }

  function showList() {
    setSelectedId(null)
    setEntry(null)
    setEntryError('')
  }

  function renderList() {
    if (isLoading) {
      return <p className="history-message" role="status">Загружаем историю вопросов…</p>
    }

    if (loadError) {
      return (
        <div className="history-error" role="alert">
          <p>{loadError}</p>
          <button type="button" className="secondary-button" onClick={() => setReloadToken((value) => value + 1)}>
            Повторить загрузку истории
          </button>
        </div>
      )
    }

    if (items.length === 0) {
      return (
        <div className="history-empty">
          <p>У вас пока нет сохранённых вопросов.</p>
          <button type="button" className="secondary-button" onClick={onNewQuestion}>Задать вопрос</button>
        </div>
      )
    }

    return (
      <>
        <ol className="history-list">
          {items.map((item) => {
            // Записи до появления выбора вуза приходят без кода — их показываем без строки «Вуз».
            const universityName = universityLabel(item.university, universities)
            return (
              <li className="history-item" key={item.id}>
                <article>
                  <h3>{item.question}</h3>
                  {universityName && <p className="history-university">Вуз: {universityName}</p>}
                  <p className={`history-status history-status-${item.status.toLowerCase()}`}>
                    {STATUS_LABELS[item.status]}
                  </p>
                  <time dateTime={item.createdAt}>{displayDate(item.createdAt)}</time>
                  <button type="button" className="secondary-button" onClick={() => openEntry(item.id)}>
                    Открыть сохранённый ответ
                  </button>
                </article>
              </li>
            )
          })}
        </ol>
        {isLoadingMore && <p className="history-message" role="status">Загружаем следующую страницу истории…</p>}
        {loadMoreError && (
          <div className="history-error" role="alert">
            <p>{loadMoreError}</p>
            <button type="button" className="secondary-button" onClick={loadNextPage}>
              Повторить загрузку следующей страницы
            </button>
          </div>
        )}
        {nextOffset < total && (
          <button type="button" className="secondary-button" onClick={loadNextPage} disabled={isLoadingMore}>
            {isLoadingMore ? 'Загружаем…' : 'Показать ещё'}
          </button>
        )}
      </>
    )
  }

  function renderEntry() {
    if (isLoadingEntry) {
      return <p className="history-message" role="status">Загружаем сохранённый ответ…</p>
    }

    if (entryError) {
      return (
        <div className="history-error" role="alert">
          <p>{entryError}</p>
          <button type="button" className="secondary-button" onClick={() => setEntryRetryToken((value) => value + 1)}>
            Повторить загрузку ответа
          </button>
        </div>
      )
    }

    return entry ? <AnswerCard entry={entry} onNewQuestion={onNewQuestion} universities={universities} /> : null
  }

  return (
    <section className="history-view" aria-labelledby="history-title" aria-busy={isLoading || isLoadingMore || isLoadingEntry}>
      <div className="history-heading-row">
        <h2 id="history-title">{selectedId ? 'Сохранённый ответ' : 'История вопросов'}</h2>
        {selectedId
          ? <button type="button" className="text-button" onClick={showList}>К списку истории</button>
          : <button type="button" className="text-button" onClick={onBack}>К вопросам</button>}
      </div>
      {selectedId ? renderEntry() : renderList()}
    </section>
  )
}
