package com.kettik.ai;

/** Модель не ответила: нет сети, неверный ключ, превышен лимит и т.п. */
public class LlmException extends RuntimeException {

    public LlmException(String message) {
        super(message);
    }

    public LlmException(String message, Throwable cause) {
        super(message, cause);
    }
}
