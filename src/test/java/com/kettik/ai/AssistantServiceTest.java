package com.kettik.ai;

import com.kettik.dto.AssistantRequest;
import com.kettik.dto.AssistantResponse;
import com.kettik.dto.ChatMessage;
import com.kettik.dto.TourSummaryResponse;
import com.kettik.entity.Country;
import com.kettik.entity.TourKind;
import com.kettik.service.TourService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Тесты помощника без настоящего ИИ: вместо Claude подставляем FakeLlm,
 * который возвращает заранее заданный ответ.
 */
@ExtendWith(MockitoExtension.class)
class AssistantServiceTest {

    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final LocalDate TODAY = LocalDate.of(2027, 3, 1);

    @Mock
    private AssistantCatalog catalog;
    @Mock
    private TourService tourService;

    private FakeLlm llm;
    private AssistantService service;

    /** Поддельная модель: запоминает, что ей отправили, и возвращает заготовленный ответ. */
    static class FakeLlm implements LlmClient {
        boolean configured = true;
        String answer = "";
        RuntimeException error;
        String lastSystemPrompt;
        final List<List<ChatMessage>> calls = new ArrayList<>();

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public String complete(String systemPrompt, List<ChatMessage> messages) {
            lastSystemPrompt = systemPrompt;
            calls.add(messages);
            if (error != null) throw error;
            return answer;
        }
    }

    private static TourSummaryResponse tour(long id, String name, Country country, TourKind kind, int price) {
        return new TourSummaryResponse(id, name, country, kind, 1, price, null, null, "Kettik", TODAY.plusDays(5), 10, null);
    }

    private final List<TourSummaryResponse> tours = List.of(
            tour(1, "Ала-Арча", Country.KG, TourKind.ONE_DAY, 1100),
            tour(5, "Алматы за 1 день", Country.KZ, TourKind.ONE_DAY, 2990),
            tour(6, "Сары-Челек", Country.KG, TourKind.MULTI_DAY, 8990));

    private static AssistantRequest ask(String text) {
        return new AssistantRequest(List.of(new ChatMessage("user", text)));
    }

    @BeforeEach
    void setUp() {
        llm = new FakeLlm();
        Clock clock = Clock.fixed(TODAY.atStartOfDay(BISHKEK).toInstant(), BISHKEK);
        service = new AssistantService(catalog, tourService, llm, clock);
        // lenient: в тесте про неверное последнее сообщение до поиска туров дело не доходит
        lenient().when(tourService.search(null, null)).thenReturn(tours);
    }

    @Test
    void reply_usesModelAnswer_andReturnsSuggestedTours() {
        when(catalog.build(TODAY)).thenReturn(new AssistantCatalog.Catalog("- id=1 | Ала-Арча ...", Set.of(1L, 5L, 6L)));
        llm.answer = "Советую Ала-Арчу — недорого и близко к Бишкеку.\nTOURS: 1";

        AssistantResponse response = service.reply(ask("Куда съездить на день недорого?"));

        assertThat(response.aiPowered()).isTrue();
        assertThat(response.reply()).isEqualTo("Советую Ала-Арчу — недорого и близко к Бишкеку.");
        assertThat(response.tours()).extracting(TourSummaryResponse::name).containsExactly("Ала-Арча");
        assertThat(llm.lastSystemPrompt).contains("- id=1 | Ала-Арча").contains("2027-03-01");
    }

    @Test
    void reply_dropsTourIdsThatDoNotExist() {
        when(catalog.build(TODAY)).thenReturn(new AssistantCatalog.Catalog("...", Set.of(1L, 5L, 6L)));
        llm.answer = "Вот варианты.\nTOURS: 6, 999, 5";

        AssistantResponse response = service.reply(ask("Что есть?"));

        assertThat(response.tours()).extracting(TourSummaryResponse::id).containsExactly(6L, 5L);
    }

    @Test
    void reply_noToursSuggested() {
        when(catalog.build(TODAY)).thenReturn(new AssistantCatalog.Catalog("...", Set.of(1L, 5L, 6L)));
        llm.answer = "Туров в Грузию у нас нет, напишите менеджеру.\nTOURS: -";

        AssistantResponse response = service.reply(ask("Есть туры в Грузию?"));

        assertThat(response.tours()).isEmpty();
        assertThat(response.reply()).doesNotContain("TOURS");
    }

    @Test
    void reply_withoutApiKey_usesKeywordMatching() {
        llm.configured = false;

        AssistantResponse response = service.reply(ask("Хочу в Казахстан"));

        assertThat(response.aiPowered()).isFalse();
        assertThat(response.tours()).extracting(TourSummaryResponse::name).containsExactly("Алматы за 1 день");
        assertThat(llm.calls).isEmpty();
        verify(catalog, never()).build(any());
    }

    @Test
    void reply_whenModelFails_fallsBackToKeywords() {
        when(catalog.build(TODAY)).thenReturn(new AssistantCatalog.Catalog("...", Set.of(1L, 5L, 6L)));
        llm.error = new LlmException("Claude API ответил кодом 529");

        AssistantResponse response = service.reply(ask("многодневный тур"));

        assertThat(response.aiPowered()).isFalse();
        assertThat(response.reply()).contains("недоступен");
        assertThat(response.tours()).extracting(TourSummaryResponse::name).containsExactly("Сары-Челек");
    }

    @Test
    void reply_lastMessageMustBeFromUser() {
        AssistantRequest request = new AssistantRequest(List.of(
                new ChatMessage("user", "Привет"),
                new ChatMessage("assistant", "Здравствуйте!")));

        assertThatThrownBy(() -> service.reply(request)).isInstanceOf(IllegalArgumentException.class);
    }
}
