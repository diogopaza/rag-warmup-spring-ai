package br.com.new_rag.service;

import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.ai.reader.TextReader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Service;
import org.springframework.ai.document.Document;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class DocumentosIngestaoService implements CommandLineRunner {

    @Value("classpath:/docs/*.txt")
    private Resource[] arquivos;
    private final VectorStore vectorStore;
    private static final Logger log = LoggerFactory.getLogger(DocumentosIngestaoService.class);

    public DocumentosIngestaoService(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Override
    public void run(String... args) throws Exception {
        List<Document> todosDocumentos = new ArrayList<>();
        for (Resource resource : arquivos) {
            log.info("[INGESTAO] Lendo arquivo: {}", resource.getFilename());
            //TextReader is the pattern Spring IA
            TextReader textReader = new TextReader(resource);
            textReader.setCharset(StandardCharsets.UTF_8);
            textReader.getCustomMetadata().put(
                    "arquivo", resource.getFilename()
            );
            todosDocumentos.addAll(textReader.get());
        }
        TextSplitter textSplitter = TokenTextSplitter.builder().withChunkSize(200).build();
        List<Document> documents = textSplitter.split(todosDocumentos);
        Map<Object, Long> chunksPorArquivo =
                documents.stream().collect(Collectors.groupingBy(
                        document -> document.getMetadata().get("arquivo"),
                        LinkedHashMap::new,
                        Collectors.counting()
                ));
        chunksPorArquivo.forEach((arquivo, total) ->
                log.info("[INGESTAO] O arquivo {} gerou {} chunks", arquivo, total));
        vectorStore.accept(documents);
        log.info("[INGESTAO] Concluída: {} chunks gravados no VectorStore", documents.size());

    }




}
