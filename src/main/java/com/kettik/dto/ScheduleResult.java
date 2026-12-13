package com.kettik.dto;

import java.time.LocalDate;
import java.util.List;

/** Итог расписания: какие даты созданы и сколько пропущено (такая дата у тура уже была). */
public record ScheduleResult(List<LocalDate> created, int skipped) {
}
