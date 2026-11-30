#!/usr/bin/env bash
# Отчёт о покрытии базы знаний.
# Читает шапки (YAML между первыми двумя строками «---») карточек knowledge/cards/*.md
# и пишет таблицу в knowledge/coverage.md, сгруппированную сначала по university (вуз или ALL),
# потом по section; в конце — итог по каждому вузу и общий.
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
# Итоги по вузам: код → число карточек / число загружаемых.
declare -A uni_total=()
declare -A uni_loaded=()

for file in "$cards_dir"/*.md; do
  id="$(field "$file" id)"
  university="$(field "$file" university)"
  university="${university:-без вуза}"
  section="$(field "$file" section)"
  topic="$(field "$file" topic)"
  point="$(field "$file" point)"
  checked="$(field "$file" checked_at)"

  if [[ "$checked" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]]; then
    in_base="да"
    loaded=$((loaded + 1))
    uni_loaded[$university]=$(( ${uni_loaded[$university]:-0} + 1 ))
  else
    in_base="нет"
  fi
  total=$((total + 1))
  uni_total[$university]=$(( ${uni_total[$university]:-0} + 1 ))

  # Табуляция — разделитель для сортировки: вуз, раздел, id.
  rows+="${university}"$'\t'"${section:-без раздела}"$'\t'"${id:-?}"$'\t'"${topic:-—}"$'\t'"${point:-—}"$'\t'"${checked:-—}"$'\t'"${in_base}"$'\n'
done

{
  echo "# Покрытие базы знаний"
  echo
  echo "Файл создаётся скриптом \`scripts/coverage.sh\` — руками не править."
  echo "«В базе: да» — у карточки в \`checked_at\` стоит дата."
  echo
  echo "ALL — федеральные нормы, общие для всех вузов."
  echo
  echo "| Вуз | Раздел | Тема | id | Пункт | checked_at | В базе |"
  echo "|---|---|---|---|---|---|---|"
  prev_university=""
  prev_section=""
  printf '%s' "$rows" | LC_ALL=C.UTF-8 sort -t $'\t' -k1,1 -k2,2 -k3,3 |
    while IFS=$'\t' read -r university section id topic point checked in_base; do
      # Вуз и раздел пишутся только в первой строке своей группы.
      if [[ "$university" == "$prev_university" ]]; then
        shown_uni=""
      else
        shown_uni="**$university**"
        prev_section=""   # новый вуз — раздел показываем заново
      fi
      if [[ "$section" == "$prev_section" ]]; then shown_section=""; else shown_section="**$section**"; fi
      prev_university="$university"
      prev_section="$section"
      echo "| $shown_uni | $shown_section | $topic | $id | $point | $checked | $in_base |"
    done
  echo
  echo "## Итог по вузам"
  echo
  echo "| Вуз | Всего | Загружается | Пропущено |"
  echo "|---|---|---|---|"
  for university in $(printf '%s\n' "${!uni_total[@]}" | LC_ALL=C.UTF-8 sort); do
    t=${uni_total[$university]}
    l=${uni_loaded[$university]:-0}
    echo "| $university | $t | $l | $((t - l)) |"
  done
  echo
  echo "## Итог"
  echo
  echo "- Всего карточек: $total"
  echo "- Загружается: $loaded"
  echo "- Пропущено: $((total - loaded))"
} > "$out"

echo "Готово: $out (всего $total, загружается $loaded, пропущено $((total - loaded)))"
