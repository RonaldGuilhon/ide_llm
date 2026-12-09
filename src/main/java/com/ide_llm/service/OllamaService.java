package com.ide_llm.service;

import com.ide_llm.config.OllamaConfig;
import com.ide_llm.model.ChatMessage;
import com.ide_llm.model.ChatRequest;
import com.ide_llm.model.ChatResponse;
import javax.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class OllamaService {

    private final OllamaConfig config;
    private RestTemplate restTemplate;

    @Value("${ollama.url:http://localhost:11434}")
    private String ollamaUrl;

    public OllamaService(OllamaConfig config) {
        this.config = config;
    }

    @PostConstruct
    public void init() {
        this.restTemplate = new RestTemplate();
    }

    public boolean isAvailable() {
        try {
            Map<String, Object> response = restTemplate.getForObject(ollamaUrl + "/api/tags", Map.class);
            return response != null;
        } catch (Exception e) {
            return false;
        }
    }

    public String getStatus() {
        if (isAvailable()) {
            return "Ollama is running at " + ollamaUrl;
        }
        return "Ollama is not available at " + ollamaUrl;
    }

    public List<String> listModels() {
        try {
            Map<String, Object> response = restTemplate.getForObject(ollamaUrl + "/api/tags", Map.class);

            if (response != null && response.containsKey("models")) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> models = (List<Map<String, Object>>) response.get("models");
                return models.stream()
                        .map(m -> (String) m.get("name"))
                        .collect(Collectors.toList());
            }
        } catch (Exception e) {
            return new ArrayList<>();
        }
        return new ArrayList<>();
    }

    public ChatResponse chat(ChatRequest request) {
        String model = (request.getModel() != null && !request.getModel().trim().isEmpty())
                ? request.getModel() : config.getModel();

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", buildOllamaMessages(request));
        requestBody.put("stream", false);
        Map<String, Object> options = new HashMap<>();
        options.put("temperature", 0.2);
        requestBody.put("options", options);

        try {
            Map<String, Object> response = restTemplate.postForObject(
                    ollamaUrl + "/api/chat", requestBody, Map.class);

            if (response != null && response.containsKey("message")) {
                @SuppressWarnings("unchecked")
                Map<String, Object> message = (Map<String, Object>) response.get("message");
                String content = (String) message.get("content");
                return new ChatResponse(content, extractCommands(content));
            }
        } catch (Exception e) {
            return new ChatResponse("Erro ao comunicar com Ollama: " + e.getMessage()
                    + "\n\nVerifique se o Ollama esta rodando (ollama serve) e se o modelo '" + model + "' esta instalado (ollama pull " + model + ").",
                    new ArrayList<String>());
        }

        return new ChatResponse("Sem resposta do Ollama.", new ArrayList<String>());
    }

    private List<Map<String, Object>> buildOllamaMessages(ChatRequest request) {
        List<ChatMessage> messages = request.getMessages();
        if (messages == null || messages.isEmpty()) {
            Map<String, Object> msg = new HashMap<>();
            msg.put("role", "user");
            msg.put("content", request.getPrompt());
            List<Map<String, Object>> result = new ArrayList<>();
            result.add(msg);
            return result;
        }
        return messages.stream()
                .map(m -> {
                    Map<String, Object> mMsg = new HashMap<>();
                    mMsg.put("role", m.getRole());
                    mMsg.put("content", m.getContent());
                    return mMsg;
                })
                .collect(Collectors.toList());
    }

    private List<String> extractCommands(String content) {
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(
                "```(?:cmd|shell|bash|sh|terminal)\\s*\\n(.*?)```",
                java.util.regex.Pattern.DOTALL);
        java.util.regex.Matcher matcher = pattern.matcher(content);

        java.util.List<String> commands = new java.util.ArrayList<>();
        while (matcher.find()) {
            String block = matcher.group(1).trim();
            for (String line : block.split("\\n")) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) {
                    commands.add(line);
                }
            }
        }
        return commands;
    }
}