package com.kettik;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Точка входа в приложение. Запусти этот класс — и поднимется сервер на http://localhost:8080
 */
@SpringBootApplication
public class KettikApplication {

    public static void main(String[] args) {
        SpringApplication.run(KettikApplication.class, args);
    }
}
