package com.kettik.telegram;

import com.kettik.entity.Customer;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Уведомления клиенту в Telegram: бронь создана, выезд подтверждён, выезд отменён.
 *
 *  - отправляем только после успешного сохранения в базе (afterCommit) — чтобы не написать о брони, которой нет;
 *  - отправляем в отдельном потоке — сайт не ждёт Telegram;
 *  - ошибка отправки ничего не ломает, только пишется в лог.
 */
@Component
public class TelegramNotifier {

    private static final Logger log = LoggerFactory.getLogger(TelegramNotifier.class);

    private final TelegramSettings settings;
    private final TelegramBotClient client;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "telegram-notify");
        t.setDaemon(true);
        return t;
    });

    public TelegramNotifier(TelegramSettings settings, TelegramBotClient client) {
        this.settings = settings;
        this.client = client;
    }

    public void notify(Customer customer, String text) {
        if (customer == null || !settings.botEnabled() || !customer.isNotificationsEnabled()) return;
        Long chatId = customer.getTelegramChatId();
        if (chatId == null || chatId <= 0) return; // нет чата или вход был в режиме разработки
        Runnable send = () -> executor.submit(() -> {
            try {
                client.sendMessage(chatId, text, null);
            } catch (Exception e) {
                log.warn("Не удалось отправить уведомление клиенту {}: {}", customer.getId(), e.getMessage());
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();
    }
}
