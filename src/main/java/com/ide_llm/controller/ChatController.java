package com.ide_llm.controller;

import com.ide_llm.model.ChatRequest;
import com.ide_llm.model.ChatResponse;
import com.ide_llm.service.OllamaService;
import com.ide_llm.service.WorkspaceService;
import com.ide_llm.service.WorkspaceService.FileChangeRequest;
import javax.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/chat")
public class ChatController {

    private final OllamaService ollamaService;
    private final WorkspaceService workspaceService;

    public ChatController(OllamaService ollamaService, WorkspaceService workspaceService) {
        this.ollamaService = ollamaService;
        this.workspaceService = workspaceService;
    }

    @PostMapping
    public ResponseEntity<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        ChatResponse response = ollamaService.chat(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/apply")
    public ResponseEntity<Map<String, Object>> applyChanges(@RequestBody List<FileChangeRequest> changes) {
        workspaceService.applyChanges(changes);
        return ResponseEntity.ok(Collections.<String, Object>singletonMap("applied", changes.size()));
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, String>> ollamaStatus() {
        Map<String, String> statusMap = new HashMap<>();
        statusMap.put("available", String.valueOf(ollamaService.isAvailable()));
        statusMap.put("message", ollamaService.getStatus());
        return ResponseEntity.ok(statusMap);
    }

    @GetMapping("/models")
    public ResponseEntity<Map<String, Object>> listModels() {
        Map<String, Object> modelsMap = new HashMap<>();
        modelsMap.put("models", ollamaService.listModels());
        modelsMap.put("default", "qwen2.5-coder:7b");
        return ResponseEntity.ok(modelsMap);
    }
}