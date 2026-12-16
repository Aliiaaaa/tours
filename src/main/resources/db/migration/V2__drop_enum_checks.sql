-- V2: убираем проверки «значение из списка», которые Hibernate когда-то записал в старую базу.
-- Когда в Java-enum появляется новое значение (например, новый статус брони), такая проверка
-- не пускала его в базу. Раньше это чинил при каждом запуске класс SchemaFixes, теперь – одна миграция.
-- IF EXISTS: на новой базе этих проверок нет, и команда ничего не делает.

ALTER TABLE bookings DROP CONSTRAINT IF EXISTS bookings_status_check;
ALTER TABLE bookings DROP CONSTRAINT IF EXISTS bookings_status_before_trip_cancel_check;
ALTER TABLE bookings DROP CONSTRAINT IF EXISTS bookings_payment_plan_check;
ALTER TABLE booking_events DROP CONSTRAINT IF EXISTS booking_events_type_check;
ALTER TABLE staff DROP CONSTRAINT IF EXISTS staff_role_check;
ALTER TABLE tours DROP CONSTRAINT IF EXISTS tours_country_check;
ALTER TABLE tours DROP CONSTRAINT IF EXISTS tours_kind_check;
ALTER TABLE trip_dates DROP CONSTRAINT IF EXISTS trip_dates_cancel_reason_check;
ALTER TABLE trip_dates DROP CONSTRAINT IF EXISTS trip_dates_status_check;
