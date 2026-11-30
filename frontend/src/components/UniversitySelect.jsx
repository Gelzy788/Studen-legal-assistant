const NOT_SELECTED = ''

/**
 * Список «Ваш вуз» (ui.md, 4.1). value — код вуза или null («Вуз не выбран»).
 * Нативный <select>: сам работает с клавиатуры и экранным диктором.
 */
export function UniversitySelect({ universities = [], value = null, onChange = () => {}, loadFailed = false, disabled = false }) {
  const selected = universities.find((university) => university.code === value)
  const hint = selected
    ? `Ответ будет по документам ${selected.name} и федеральным нормам.`
    : 'Без выбора вуза ответ строится только по федеральным нормам.'

  return (
    <div className="university-field">
      <label className="field-label" htmlFor="university-select">Ваш вуз</label>
      <select
        id="university-select"
        name="university"
        value={selected ? selected.code : NOT_SELECTED}
        onChange={(event) => onChange(event.target.value || null)}
        aria-describedby="university-hint"
        disabled={disabled}
      >
        <option value={NOT_SELECTED}>Вуз не выбран</option>
        {universities.map((university) => (
          <option key={university.code} value={university.code}>{university.name}</option>
        ))}
      </select>
      <p className="university-hint" id="university-hint" aria-live="polite">{hint}</p>
      {loadFailed
        ? <p className="university-note">Не удалось загрузить список вузов. Можно задать вопрос — ответ будет по федеральным нормам.</p>
        : <p className="university-note">Вашего вуза нет в списке? Его документов в базе пока нет — выберите «Вуз не выбран», чтобы получить ответ по федеральным нормам.</p>}
    </div>
  )
}
