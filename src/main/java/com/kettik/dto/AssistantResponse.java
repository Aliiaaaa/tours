package com.kettik.dto;

import java.util.List;

/**
 * Ответ помощника.
 * tours — подобранные туры (только реально существующие, проверены по базе).
 * aiPowered — true, если ответил ИИ; false — простой подбор по ключевым словам.
 */
public record AssistantResponse(
        String reply,
        List<TourSummaryResponse> tours,
        boolean aiPowered
) {
}
