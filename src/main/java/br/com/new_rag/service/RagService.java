package br.com.new_rag.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class RagService {

    private final VectorStore vectorStore;
    private final ChatClient chatClient;
    private static final Logger log = LoggerFactory.getLogger(RagService.class);


    public RagService(VectorStore vectorStore, ChatClient.Builder builder) {
        this.vectorStore = vectorStore;
        this.chatClient = builder.build();
    }

    public List<Document> retornarTextoComTotalChunksPreDefinidos(int numeroChuncks, String pergunta) {
        List<Document> chunksSimilares = new ArrayList<Document>();
        var res = vectorStore.similaritySearch(SearchRequest.builder().
                query(pergunta)
                .topK(numeroChuncks)
                .similarityThreshold(0.60)
                .build());
        log.info("[BUSCA] pergunta={} chunks={}", pergunta, res.size());
        res.forEach(document -> {
            log.info("[BUSCA] score={} texto={}",
                    document.getScore(), document.getText());
            chunksSimilares.add(document);
        });
        return chunksSimilares;
    }

    public String responderPerguntaComBaseContexto(String pergunta, List<Document> contextos) {
        var chunksComoTexto = contextos.stream()
                .map(Document::getText)
                .collect(Collectors.joining("\n---\n"));

        var resposta = chatClient
                .prompt()
                .system("Você responde perguntas usando SOMENTE o contexto fornecido.\n" +
                        "Se a resposta não estiver no contexto, diga que não sabe."
                )
                .user(promptUserSpec -> promptUserSpec.text("""
                                Contextos: {contextos} - 
                                                    
                                Pergunta: {pergunta}                                      
                                                    
                                """)
                        .param("contextos", chunksComoTexto)
                        .param("pergunta", pergunta))
                .call()
                .content();
        return resposta;
    }

}
