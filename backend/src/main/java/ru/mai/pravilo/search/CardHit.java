package ru.mai.pravilo.search;

/** Найденная карточка: id, код вуза (MAI, … или ALL), пункт нормы и ранг полнотекстового поиска (ts_rank). */
public record CardHit(String id, String university, String point, double rank) {
}
