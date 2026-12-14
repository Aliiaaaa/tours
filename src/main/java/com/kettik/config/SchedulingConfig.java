package com.kettik.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Включает задачи по расписанию (@Scheduled): напоминания о выездах — см. TripReminderService.
 * Отдельный класс, а не аннотация на KettikApplication, — чтобы лёгкие тесты контроллеров не запускали расписание.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
