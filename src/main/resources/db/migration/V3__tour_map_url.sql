-- V3: ссылка на место сбора в 2ГИС у тура (необязательно). Показываем на странице тура и отправляем клиенту в Telegram.
ALTER TABLE tours ADD COLUMN map_url character varying(500);
