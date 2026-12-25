package br.com.new_rag.controller;

import br.com.new_rag.dto.ResponseDto;
import br.com.new_rag.service.RagService;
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
    private final RagService ragService;

    public LlmController(ChatClient.Builder builder, RagService ragService) {
        this.chatClient = builder.build();
        this.ragService = ragService;
    }

    @GetMapping("/sem-rag")
    public ResponseEntity<String> perguntarLlmSemRag(@RequestParam String pergunta) {

        var resposta = chatClient
                .prompt(pergunta)
                .call()
                .content();
        return ResponseEntity.ok(resposta);
    }

    @GetMapping("/com-rag")
    public ResponseEntity<?> perguntarLlmComRag(@RequestParam String pergunta) {
        var documents = ragService.retornarTextoComTotalChunksPreDefinidos(3, pergunta);
        var resposta = ragService.responderPerguntaComBaseContexto(pergunta, documents);
        var arquivos = documents.stream()
                .map(document -> document.getMetadata().get("arquivo").toString())
                .distinct()
                .toList();
        ResponseDto responseDto = new ResponseDto(resposta, arquivos);

        return ResponseEntity.ok(responseDto);
    }
}
