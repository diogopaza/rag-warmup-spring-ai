package br.com.new_rag.controller;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/llm")
public class LlmController {
    private final ChatClient chatClient;
    public LlmController(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    @GetMapping("/sem-rag")
    public ResponseEntity<String> perguntarLlm(@RequestParam String pergunta) {

        var resposta =  chatClient
                .prompt(pergunta)
                .call()
                .content();
        return  ResponseEntity.ok(resposta);
    }
}
