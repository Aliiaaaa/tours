package com.kettik.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kettik.telegram.TelegramLoginService.ContactResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Логика бота на готовых JSON-сообщениях, без настоящего Telegram. */
@ExtendWith(MockitoExtension.class)
class TelegramBotTest {

    @Mock private TelegramBotClient client;
    @Mock private TelegramLoginService loginService;

    private final ObjectMapper json = new ObjectMapper();
    private TelegramBot bot;

    @BeforeEach
    void setUp() {
        bot = new TelegramBot(new TelegramSettings("", "", false), client, loginService);
    }

    private JsonNode message(String body) throws Exception {
        return json.readTree(body);
    }

    @Test
    void startWithToken_asksForContact() throws Exception {
        when(loginService.onStart(111L, "abc")).thenReturn(true);

        bot.handle(message("{\"chat\":{\"id\":111,\"type\":\"private\"},\"from\":{\"id\":111},\"text\":\"/start abc\"}"));

        verify(client).sendMessage(eq(111L), eq(TelegramBot.ASK_CONTACT), any());
    }

    @Test
    void startWithoutToken_explainsHowToLogin() throws Exception {
        bot.handle(message("{\"chat\":{\"id\":111,\"type\":\"private\"},\"from\":{\"id\":111},\"text\":\"/start\"}"));

        verify(client).sendMessage(eq(111L), eq(TelegramBot.HELLO), isNull());
        verify(loginService, never()).onStart(anyLong(), any());
    }

    @Test
    void ownContact_confirmsLogin() throws Exception {
        when(loginService.onContact(111L, 111L, 111L, "996555123456", "Алия", "aliya")).thenReturn(ContactResult.OK);

        bot.handle(message("{\"chat\":{\"id\":111,\"type\":\"private\"},\"from\":{\"id\":111,\"first_name\":\"Алия\",\"username\":\"aliya\"},"
                + "\"contact\":{\"phone_number\":\"996555123456\",\"user_id\":111}}"));

        verify(client).sendMessage(eq(111L), eq(TelegramBot.DONE), any());
    }

    @Test
    void groupChats_areIgnored() throws Exception {
        bot.handle(message("{\"chat\":{\"id\":-500,\"type\":\"group\"},\"from\":{\"id\":111},\"text\":\"/start abc\"}"));

        verifyNoInteractions(client, loginService);
    }
}
