package ru.mai.pravilo.search;

/** Найденная карточка: id, пункт нормы и ранг полнотекстового поиска (ts_rank). */
public record CardHit(String id, String point, double rank) {
}
