#!/usr/bin/env bash
# Отчёт о покрытии базы знаний.
# Читает шапки (YAML между первыми двумя строками «---») карточек knowledge/cards/*.md
# и пишет таблицу в knowledge/coverage.md, сгруппированную сначала по university (вуз или ALL),
# потом по section; в конце — итог по каждому вузу и общий.
# «В базе: да» — карточку загрузит backend (правила CardLoader, см. parse_cards);
# у пропущенных — причина в разделе «Пропущенные карточки».
# Нужны python3 и PyYAML: шапка разбирается настоящим YAML-парсером, как в backend.
# Запуск из любой папки: bash scripts/coverage.sh
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
cards_dir="$root/knowledge/cards"
out="$root/knowledge/coverage.md"

# Разбор карточек — те же правила и тот же порядок проверок, что в CardLoader/CardParser (backend):
#   1) шапка — настоящий YAML (PyYAML, как SnakeYAML в backend): ошибка разбора → пропуск;
#   2) нет id или раздела «## Цитата» → пропуск;
#   3) нет university → пропуск;
#   4) university нет в app.universities (application.yml) и это не ALL → пропуск;
#   5) checked_at пустой или «нужно проверить» → пропуск.
# На выходе по строке на карточку, через табуляцию:
#   вуз, раздел, id, тема, пункт, checked_at, в базе (да/нет), причина пропуска.
parse_cards() {
  python3 -I - "$cards_dir" "$root/backend/src/main/resources/application.yml" <<'PY'
import glob, os, re, sys
try:
    import yaml
except ImportError:
    sys.exit("coverage.sh: нужен PyYAML (pip install pyyaml) — им разбираются шапки карточек")

cards_dir, app_yml = sys.argv[1], sys.argv[2]
with open(app_yml, encoding="utf-8") as f:
    codes = {u["code"] for u in yaml.safe_load(f)["app"]["universities"]}

def text(value):
    """YAML-значение → строка, как CardParser.asText: список через запятую, дата как 2026-11-30."""
    if value is None:
        return ""
    if isinstance(value, list):
        return ", ".join(str(v) for v in value)
    return str(value).strip()

def section(body, title):
    """Текст раздела «## …» до следующего заголовка — как CardParser.section."""
    lines, inside = [], False
    for line in body.split("\n"):
        if line.startswith("## "):
            inside = line.strip() == title
            continue
        if inside:
            lines.append(line)
    return "\n".join(lines).strip()

def raw(header, key):
    """Значение поля прямо из строки шапки — для карточки, чья шапка не разобралась."""
    m = re.search(r"^" + key + r":[ \t]*(.*)$", header, re.M)
    return m.group(1).strip().strip('"') if m else ""

def clean(value):
    """Для markdown-таблицы и разделителя-табуляции."""
    return value.replace("\t", " ").replace("\n", " ").replace("|", "\\|")

for path in sorted(glob.glob(os.path.join(cards_dir, "*.md"))):
    name = os.path.basename(path)
    normalized = open(path, encoding="utf-8").read().replace("\r\n", "\n")
    head, body, data, reason = "", "", {}, ""
    if not normalized.startswith("---\n"):
        reason = "нет YAML-шапки в начале файла"
    elif normalized.find("\n---\n", 4) < 0:
        reason = "YAML-шапка не закрыта строкой «---»"
    else:
        end = normalized.find("\n---\n", 4)
        head, body = normalized[4:end], normalized[end + 5:]
        try:
            data = yaml.safe_load(head) or {}
            if not isinstance(data, dict):
                raise ValueError("шапка не является набором «ключ: значение»")
        except Exception as e:
            reason = "ошибка YAML: " + " ".join(str(e).split())
            data = {}

    if reason:
        # Шапка не разобралась — для отчёта берём поля из строк как есть.
        get = lambda key: raw(head, key)
    else:
        get = lambda key: text(data.get(key))

    card_id, university, checked = get("id"), get("university"), get("checked_at")
    if not reason:
        if not card_id or not section(body, "## Цитата"):
            reason = "нет id или раздела «## Цитата»"
        elif not university:
            reason = "нет поля university (код вуза или ALL)"
        elif university != "ALL" and university not in codes:
            reason = "university = «" + university + "» нет в справочнике app.universities и это не ALL"
        elif not checked or checked.lower() == "нужно проверить":
            reason = "checked_at = «" + checked + "», цитата не сверена"

    print("\t".join(clean(v) for v in [
        university or "без вуза", get("section") or "без раздела", card_id or name,
        get("topic") or "—", get("point") or "—", checked or "—",
        "нет" if reason else "да", reason]))
PY
}

total=0
loaded=0
rows="$(parse_cards)"
skipped_rows=""
# Итоги по вузам: код → число карточек / число загружаемых.
declare -A uni_total=()
declare -A uni_loaded=()

while IFS=$'\t' read -r university section id topic point checked in_base reason; do
  total=$((total + 1))
  uni_total[$university]=$(( ${uni_total[$university]:-0} + 1 ))
  if [[ "$in_base" == "да" ]]; then
    loaded=$((loaded + 1))
    uni_loaded[$university]=$(( ${uni_loaded[$university]:-0} + 1 ))
  else
    skipped_rows+="| $id | $university | $reason |"$'\n'
  fi
done <<< "$rows"

{
  echo "# Покрытие базы знаний"
  echo
  echo "Файл создаётся скриптом \`scripts/coverage.sh\` — руками не править."
  echo "«В базе: да» — карточку загрузит backend (те же правила, что в CardLoader)."
  echo
  echo "ALL — федеральные нормы, общие для всех вузов."
  echo
  echo "| Вуз | Раздел | Тема | id | Пункт | checked_at | В базе |"
  echo "|---|---|---|---|---|---|---|"
  prev_university=""
  prev_section=""
  printf '%s\n' "$rows" | LC_ALL=C.UTF-8 sort -t $'\t' -k1,1 -k2,2 -k3,3 |
    while IFS=$'\t' read -r university section id topic point checked in_base _reason; do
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
  echo "## Пропущенные карточки"
  echo
  if [[ -z "$skipped_rows" ]]; then
    echo "Нет: все карточки загружаются."
  else
    echo "| id | Вуз | Причина |"
    echo "|---|---|---|"
    printf '%s' "$skipped_rows"
  fi
  echo
  echo "## Итог"
  echo
  echo "- Всего карточек: $total"
  echo "- Загружается: $loaded"
  echo "- Пропущено: $((total - loaded))"
} > "$out"

echo "Готово: $out (всего $total, загружается $loaded, пропущено $((total - loaded)))"
