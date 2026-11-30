package com.smartshop.modules.ai.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.ai.dto.AiAssistantResponse;
import com.smartshop.modules.ai.dto.AiChatRequest;
import com.smartshop.modules.ai.dto.AiSearchRequest;
import com.smartshop.modules.ai.service.AiAssistantService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ai")
public class AiAssistantController {

    private final AiAssistantService aiAssistantService;

    public AiAssistantController(AiAssistantService aiAssistantService) {
        this.aiAssistantService = aiAssistantService;
    }

    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<AiAssistantResponse>> chat(@Valid @RequestBody AiChatRequest request) {
        AiAssistantResponse response = aiAssistantService.chat(request.getMessage(), request.getHistory());
        return ResponseEntity.ok(ApiResponse.ok("AI assistant response generated", response));
    }

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<AiAssistantResponse>> search(@Valid @RequestBody AiSearchRequest request) {
        AiAssistantResponse response = aiAssistantService.search(request.getQuery());
        return ResponseEntity.ok(ApiResponse.ok("AI product search completed", response));
    }
}
