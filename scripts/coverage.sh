#!/usr/bin/env bash
# Отчёт о покрытии базы знаний.
# Читает шапки (YAML между первыми двумя строками «---») карточек knowledge/cards/*.md
# и пишет таблицу в knowledge/coverage.md, сгруппированную по полю section.
# «В базе: да» — если checked_at является датой ГГГГ-ММ-ДД.
# Запуск из любой папки: bash scripts/coverage.sh
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
cards_dir="$root/knowledge/cards"
out="$root/knowledge/coverage.md"

# Значение поля из шапки: без кавычек по краям, «|» экранирован для markdown-таблицы.
field() {
  local file="$1" name="$2"
  awk -v key="$name" '
    NR == 1 && $0 == "---" { inside = 1; next }
    inside && $0 == "---"  { exit }
    inside && index($0, key ": ") == 1 { print substr($0, length(key) + 3); exit }
  ' "$file" | sed -e 's/^"\(.*\)"$/\1/' -e "s/^'\(.*\)'\$/\1/" -e 's/|/\\|/g'
}

total=0
loaded=0
rows=""

for file in "$cards_dir"/*.md; do
  id="$(field "$file" id)"
  section="$(field "$file" section)"
  topic="$(field "$file" topic)"
  point="$(field "$file" point)"
  checked="$(field "$file" checked_at)"

  if [[ "$checked" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]]; then
    in_base="да"
    loaded=$((loaded + 1))
  else
    in_base="нет"
  fi
  total=$((total + 1))

  # Табуляция — разделитель для сортировки: сначала по разделу, потом по id.
  rows+="${section:-без раздела}"$'\t'"${id:-?}"$'\t'"${topic:-—}"$'\t'"${point:-—}"$'\t'"${checked:-—}"$'\t'"${in_base}"$'\n'
done

{
  echo "# Покрытие базы знаний"
  echo
  echo "Файл создаётся скриптом \`scripts/coverage.sh\` — руками не править."
  echo "«В базе: да» — у карточки в \`checked_at\` стоит дата."
  echo
  echo "| Раздел | Тема | id | Пункт | checked_at | В базе |"
  echo "|---|---|---|---|---|---|"
  prev_section=""
  printf '%s' "$rows" | LC_ALL=C.UTF-8 sort -t $'\t' -k1,1 -k2,2 |
    while IFS=$'\t' read -r section id topic point checked in_base; do
      # Раздел пишется только в первой строке группы.
      if [[ "$section" == "$prev_section" ]]; then shown=""; else shown="**$section**"; fi
      prev_section="$section"
      echo "| $shown | $topic | $id | $point | $checked | $in_base |"
    done
  echo
  echo "## Итог"
  echo
  echo "- Всего карточек: $total"
  echo "- Загружается: $loaded"
  echo "- Пропущено: $((total - loaded))"
} > "$out"

echo "Готово: $out (всего $total, загружается $loaded, пропущено $((total - loaded)))"
