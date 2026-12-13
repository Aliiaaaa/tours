package com.kettik.dto;

/** Фото тура: имя файла (для удаления и выбора обложки) и адрес для показа. */
public record PhotoResponse(String name, String url) {
}
