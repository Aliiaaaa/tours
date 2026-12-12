package com.kettik.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class AppConfig {

    /**
     * Часы приложения во времени Бишкека.
     * Сервисы берут «сегодня» отсюда, а не через LocalDate.now() —
     * так в тестах можно подставить любую дату.
     */
    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("Asia/Bishkek"));
    }

    /** Разрешаем фронтенду с локального сервера обращаться к API. */
    @Bean
    public WebMvcConfigurer corsConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {
                registry.addMapping("/api/**")
                        .allowedOrigins("http://localhost:5173", "http://localhost:3000", "http://127.0.0.1:5500")
                        .allowedMethods("GET", "POST", "PATCH", "PUT", "DELETE");
            }
        };
    }
}
