package com.kettik.controller;

import com.kettik.ai.AssistantService;
import com.kettik.dto.AssistantRequest;
import com.kettik.dto.AssistantResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Чат с ИИ-помощником по подбору туров. */
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    private final AssistantService assistantService;

    public AssistantController(AssistantService assistantService) {
        this.assistantService = assistantService;
    }

    /** POST /api/assistant — отправить переписку, получить ответ и подобранные туры. */
    @PostMapping
    public AssistantResponse ask(@Valid @RequestBody AssistantRequest request) {
        return assistantService.reply(request);
    }
}
