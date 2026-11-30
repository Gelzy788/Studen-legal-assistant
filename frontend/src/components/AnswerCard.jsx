import './AnswerCard.css'

const STATUS_LABELS = {
  FOUND: 'Ответ найден',
  NOT_FOUND: 'Нет в базе',
  URGENT: 'Острая ситуация',
}

export function safeHttpUrl(value) {
  if (typeof value !== 'string' || !value.trim()) return null

  try {
    const url = new URL(value)
    return url.protocol === 'http:' || url.protocol === 'https:' ? url.href : null
  } catch {
    return null
  }
}

export function SourceCard({ source }) {
  if (!source || typeof source !== 'object') return null

  const documentName = typeof source.document === 'string' ? source.document : ''
  const clause = typeof source.clause === 'string' ? source.clause : ''
  const quote = typeof source.quote === 'string' ? source.quote : ''
  const url = safeHttpUrl(source.url)
  const revision = typeof source.revision === 'string' ? source.revision : ''
  const checkedAt = typeof source.checkedAt === 'string' ? source.checkedAt : ''

  return (
    <article className="source-card">
      <h4>{documentName || 'Источник'}</h4>
      {clause && <p className="source-clause">{clause}</p>}
      {quote && <blockquote className="source-quote">{quote}</blockquote>}
      {url
        ? <a href={url} target="_blank" rel="noopener noreferrer">Открыть источник: {documentName || 'нормативный документ'}</a>
        : <p className="source-link-unavailable">Ссылка на источник недоступна.</p>}
      {revision && <p className="source-meta">Редакция: {revision}</p>}
      {checkedAt && <p className="source-meta">Проверено: {checkedAt}</p>}
    </article>
  )
}

function ContactCard({ contact }) {
  if (!contact || typeof contact !== 'object') return null

  const organization = typeof contact.organization === 'string' ? contact.organization : ''
  const details = typeof contact.contact === 'string' ? contact.contact : ''
  const sourceUrl = safeHttpUrl(contact.sourceUrl)

  if (!organization && !details && !sourceUrl) return null

  return (
    <li>
      {organization && <strong>{organization}</strong>}
      {details && <span>{organization ? ` — ${details}` : details}</span>}
      {sourceUrl && <> <a href={sourceUrl} target="_blank" rel="noopener noreferrer">Источник контакта</a></>}
    </li>
  )
}

export function AnswerCard({ entry }) {
  const answer = entry && typeof entry === 'object' ? entry : {}
  const status = typeof answer.status === 'string' ? answer.status : ''
  const statusLabel = STATUS_LABELS[status] || 'Ответ'
  const question = typeof answer.question === 'string' ? answer.question : ''
  const answerText = typeof answer.answerText === 'string' ? answer.answerText : ''
  const disclaimer = typeof answer.disclaimer === 'string' ? answer.disclaimer : ''
  const contacts = Array.isArray(answer.contacts) ? answer.contacts : []
  const sources = status === 'NOT_FOUND' || !Array.isArray(answer.sources) ? [] : answer.sources

  return (
    <section className="answer-card" aria-labelledby="answer-card-title">
      <h2 id="answer-card-title">{statusLabel}</h2>

      {status === 'URGENT' && (
        <div className="urgent-notice" role="alert">
          <h3>Обратитесь к человеку без промедления</h3>
          {answerText && <p>{answerText}</p>}
        </div>
      )}

      {question && <section className="answer-question"><h3>Ваш вопрос</h3><p>{question}</p></section>}
      {answerText && status !== 'URGENT' && <section className="answer-explanation"><h3>Ответ</h3><p>{answerText}</p></section>}

      {sources.length > 0 && (
        <section className="answer-sources" aria-label="Источники ответа">
          <h3>Источники</h3>
          <div className="source-list">
            {sources.map((source, index) => (
              <SourceCard key={source?.sourceId || `${source?.document || 'source'}-${index}`} source={source} />
            ))}
          </div>
        </section>
      )}

      {contacts.some((contact) => contact && typeof contact === 'object') && (
        <section className="answer-contacts">
          <h3>Куда обратиться</h3>
          <ul>{contacts.map((contact, index) => <ContactCard key={`${contact?.organization || 'contact'}-${index}`} contact={contact} />)}</ul>
        </section>
      )}

      {disclaimer && <p className="answer-disclaimer">{disclaimer}</p>}
    </section>
  )
}
