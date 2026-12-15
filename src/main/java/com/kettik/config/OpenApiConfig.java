package com.kettik.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Заголовок страницы Swagger. Сами адреса API springdoc находит автоматически –
 * по контроллерам (@RestController, @GetMapping, @PostMapping…) и DTO.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI kettikOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Kettik API")
                .version("0.1.0")
                .description("""
                        Бэкенд сайта групповых туров Kettik (Spring Boot + PostgreSQL).

                        Открыто без входа: каталог туров, расписание, ИИ-помощник, вход и регистрация.
                        /api/account/** и покупка – после входа клиента; /api/manager/** – менеджер или админ;
                        /api/admin/** – только админ. Вход хранится в сессии (cookie), поэтому сначала войдите
                        на сайте в этом же браузере – тогда закрытые адреса заработают и здесь."""));
    }
}
