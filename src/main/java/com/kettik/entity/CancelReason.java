package com.kettik.entity;

/** Почему отменили выезд. */
public enum CancelReason {
    WEATHER,    // погодные условия
    LOW_DEMAND, // недобор группы
    OTHER       // другое (подробности — в заметке)
}
