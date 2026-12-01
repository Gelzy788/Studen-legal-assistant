#!/usr/bin/env python3
"""Проверка цитат карточек по текстам актов.

Для каждой карточки берёт текст раздела «## Цитата» и ищет его во всех .txt
в knowledge/raw/** (кроме links.txt). Сравнение — после нормализации:
пробелы и переносы строк схлопываются, кавычки «»“”„" приводятся к одному виду.

Есть ли у карточки «текст акта»:
  - в knowledge/raw/** есть .txt, имя которого начинается с source_id в нижнем
    регистре (fed-01-st58.txt → FED-01), или
  - в links.txt папки акта есть строка «<SOURCE_ID> <файл>.pdf …», и рядом
    лежит <файл>.txt или <файл>.ocr.txt.
  Если в имени файла есть «-st<N>» (fed-01-st58.txt), в нём только статья N:
  он считается текстом акта лишь для карточек с point «ст. N, …».
Нет текста акта → статус «нет текста акта» (это не ошибка).

Запуск из корня репозитория:
  python3 scripts/check-quotes.py                       # все карточки knowledge/cards
  python3 scripts/check-quotes.py knowledge/cards/mai-09.md knowledge/cards/mai-10.md
Код выхода 1, если хотя бы одна цитата НЕ НАЙДЕНА.
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RAW_DIR = ROOT / "knowledge" / "raw"
DEFAULT_CARDS = ROOT / "knowledge" / "cards"

QUOTES = str.maketrans({"«": '"', "»": '"', "“": '"', "”": '"', "„": '"'})


def normalize(text):
    return re.sub(r"\s+", " ", text.translate(QUOTES)).strip()


def read_card(path):
    """Возвращает (поля шапки, текст раздела «## Цитата»)."""
    lines = path.read_text(encoding="utf-8").splitlines()
    fields = {}
    if lines and lines[0].strip() == "---":
        for i in range(1, len(lines)):
            if lines[i].strip() == "---":
                lines = lines[i + 1:]
                break
            key, sep, value = lines[i].partition(":")
            if sep:
                fields[key.strip()] = value.strip()
    quote, inside = [], False
    for line in lines:
        if line.startswith("## "):
            inside = line.strip() == "## Цитата"
            continue
        if inside:
            quote.append(line)
    return fields, "\n".join(quote)


def load_raw_texts():
    """{путь .txt: нормализованный текст} для всех актов в knowledge/raw/**."""
    return {
        p: normalize(p.read_text(encoding="utf-8"))
        for p in sorted(RAW_DIR.rglob("*.txt"))
        if p.name != "links.txt"
    }


def text_files_by_source(raw_paths):
    """{source_id в верхнем регистре: [пути .txt этого акта]}."""
    result = {}
    for p in raw_paths:
        m = re.match(r"([a-z]+-\d+)", p.name)
        if m:
            result.setdefault(m.group(1).upper(), []).append(p)
    for links in RAW_DIR.rglob("links.txt"):
        for line in links.read_text(encoding="utf-8").splitlines():
            parts = line.split()
            if len(parts) < 2 or line.startswith("#"):
                continue
            stem = Path(parts[1]).stem
            for name in (stem + ".txt", stem + ".ocr.txt"):
                if (links.parent / name).exists():
                    result.setdefault(parts[0].upper(), []).append(links.parent / name)
    return result


def has_act_text(files, point):
    """Есть ли среди файлов акта текст, где может быть пункт point."""
    for p in files:
        m = re.search(r"-st(\d+)", p.name)
        if not m or re.match(r"ст\. " + m.group(1) + r"\b", point):
            return True
    return False


def card_files(args):
    targets = [Path(a) for a in args] or [DEFAULT_CARDS]
    files = []
    for t in targets:
        files.extend(sorted(t.glob("*.md")) if t.is_dir() else [t])
    return files


def main():
    raw = load_raw_texts()
    by_source = text_files_by_source(raw)
    rows, not_found = [], 0
    for card in card_files(sys.argv[1:]):
        fields, quote = read_card(card)
        card_id = fields.get("id", card.stem)
        point = fields.get("point", "?")
        source_id = fields.get("source_id", "").upper()
        needle = normalize(quote)
        if not needle:
            status, where = "НЕ НАЙДЕНО", "раздел «## Цитата» пуст"
            not_found += 1
        elif not has_act_text(by_source.get(source_id, []), point):
            status, where = "нет текста акта", "-"
        else:
            hits = [p for p, text in raw.items() if needle in text]
            if hits:
                status = "НАЙДЕНО"
                where = ", ".join(str(p.relative_to(ROOT)) for p in hits)
            else:
                status, where = "НЕ НАЙДЕНО", "-"
                not_found += 1
        rows.append((card_id, point, status, where))

    print("id | point | статус | файл")
    print("---|---|---|---")
    for row in rows:
        print(" | ".join(row))
    print(f"\nВсего: {len(rows)}, НЕ НАЙДЕНО: {not_found}")
    return 1 if not_found else 0


if __name__ == "__main__":
    sys.exit(main())
