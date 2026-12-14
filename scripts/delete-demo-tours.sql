-- Удаляет 9 демо-туров, которые Claude создал при первом запуске (DataSeeder),
-- вместе с их датами выездов и тестовыми бронями на эти даты.
-- Туры, которые вы создали сами, НЕ трогаются (удаление идёт строго по названиям ниже).
-- ВНИМАНИЕ: отменить удаление нельзя.
--
-- Как запустить: pgAdmin → база kettik → правой кнопкой → Query Tool → вставить весь файл → ▶ (F5).

-- 1) Сначала посмотрите, что будет удалено (только чтение, ничего не меняет):
SELECT t.id, t.name,
       (SELECT count(*) FROM trip_dates d WHERE d.tour_id = t.id) AS dates,
       (SELECT count(*) FROM bookings b JOIN trip_dates d ON d.id = b.trip_date_id WHERE d.tour_id = t.id) AS bookings
FROM tours t
WHERE t.name IN ('Ала-Арча', 'Подвесной мост', 'Каньоны и Иссык-Куль', 'Конная прогулка', 'Алматы за 1 день',
                 'Сары-Челек', 'Кель-Суу', 'Ташкент и Самарканд', 'Каракол: горнолыжный тур')
ORDER BY t.id;

-- 2) Удаление – всё в одной транзакции: либо удалится всё, либо ничего.
BEGIN;

CREATE TEMP TABLE demo_tours ON COMMIT DROP AS
SELECT id FROM tours
WHERE name IN ('Ала-Арча', 'Подвесной мост', 'Каньоны и Иссык-Куль', 'Конная прогулка', 'Алматы за 1 день',
               'Сары-Челек', 'Кель-Суу', 'Ташкент и Самарканд', 'Каракол: горнолыжный тур');

DELETE FROM bookings WHERE trip_date_id IN (SELECT id FROM trip_dates WHERE tour_id IN (SELECT id FROM demo_tours));
DELETE FROM trip_dates WHERE tour_id IN (SELECT id FROM demo_tours);
DELETE FROM customer_favorites WHERE tour_id IN (SELECT id FROM demo_tours);
DELETE FROM tour_photos WHERE tour_id IN (SELECT id FROM demo_tours);
DELETE FROM tour_included WHERE tour_id IN (SELECT id FROM demo_tours);
DELETE FROM tour_not_included WHERE tour_id IN (SELECT id FROM demo_tours);
DELETE FROM tours WHERE id IN (SELECT id FROM demo_tours);

COMMIT;
