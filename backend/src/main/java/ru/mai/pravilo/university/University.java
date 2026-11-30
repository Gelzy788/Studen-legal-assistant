package ru.mai.pravilo.university;

/** Вуз из справочника app.universities: код (MAI), короткое (МАИ) и полное название. */
public record University(String code, String shortName, String fullName) {
}
