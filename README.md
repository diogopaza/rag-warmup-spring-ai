# 🧠 RAG Warm-up com Spring AI

---

## 🎯 CONTEXTO E OBJETIVO GERAL

Projeto curto de aquecimento antes da **Parte 16 (Pipeline RAG)** do
`desafio-completo-parte-3-arquitetura-genai-rag-mcp-llmops`. A ideia é entender os conceitos de RAG
na prática, com um projeto pequeno: embedding, chunk, vector store, busca por similaridade e
prompt aumentado.

**Stack:** Spring Boot 4.1 · Java 17 (o Spring AI 2.0 roda em 17; o IntelliJ 2023.1 não suporta 21) · Spring AI 2.0 · Ollama (LLM local, gratuito) ·
`SimpleVectorStore` (em memória) → **Neon** (Postgres serverless com `pgvector`) ·
**AWS simulada com LocalStack** (S3, SQS, Secrets Manager) · Docker Compose.

### O que é RAG, em 4 frases

1. O LLM só sabe o que aprendeu no treino e **não conhece os documentos da sua empresa**.
2. **Ingestão:** os documentos são quebrados em pedaços (*chunks*). Cada chunk vira um vetor de
   números (*embedding*) que representa o significado dele, e os vetores ficam num **vector store**.
3. **Busca (Retrieval):** a pergunta também vira um vetor, e você busca os chunks de significado mais parecido.
4. **Geração:** o prompt fica "responda **só** com base neste contexto: [chunks] + pergunta".
   **R**etrieval **A**ugmented **G**eneration.

### Como vamos trabalhar

* Você escreve o código; eu aponto requisitos e bugs e dou **nota de 0 a 10** a cada etapa.
* As perguntas de cada etapa são respondidas **neste README**, abaixo da própria etapa.
* Toda correção é conferida direto no código antes de ser dada como fechada.
* O ritmo é acompanhado no quadro de estudos (vários projetos tocados ao mesmo tempo, mínimo de 1h
  por dia). Por isso as etapas daqui **não têm prazo**: a tabela abaixo só registra quando cada uma foi
  concluída e a nota.

---

## 📅 ANDAMENTO

Início: **14/11/2026** (sábado).

| Etapa | Conteúdo | Concluída em | Nota | Status |
|---|---|---|---|---|
| 1 | Setup: Ollama + projeto Spring + config | 21/11/2026 | 9,5 | ✅ |
| 2 | Ingestão (ETL): documentos → chunks → embeddings | 13/12/2026 | 10 | ✅ |
| 3 | Busca + geração (RAG manual) e comparação sem RAG | 25/12/2026 | 10 | ✅ |
| 4 | Experimentos: chunk size, topK, threshold | 27/12/2026 | 10 | ✅ |
| 5 | `QuestionAnswerAdvisor` (a abstração do Spring AI) | | | ⏳ |
| 6 | Neon: Postgres + `pgvector` na nuvem | | | ⏳ |
| 7 | Neon console: SQL de similaridade, metadata e branching | | | ⏳ |
| 8 | AWS com LocalStack: ingestão por eventos S3 → SQS + DLQ | | | ⏳ |
| 9 | Secrets Manager + Dockerfile + tudo no Docker Compose | | | ⏳ |
| 10 | Fechamento: filtros por metadata, README final | | | ⏳ |

Legenda: ⏳ pendente · 🔨 em andamento · ✅ concluída

---

## 🧩 ETAPA 1 — SETUP

### 🎯 Objetivo

Deixar o ambiente pronto: um LLM local rodando e um projeto Spring que consegue falar com ele.

### 🧪 Desafio

* Instalar o Ollama (ollama.com) e baixar os dois modelos:
  ```bash
  ollama pull llama3.2
  ollama pull nomic-embed-text
  ```
* Criar o projeto Spring Boot neste repositório (start.spring.io: Maven, Java 17, **Spring Web**).
  Os documentos já estão em `src/main/resources/docs/`; não apague essa pasta ao extrair o projeto.
* Adicionar o Spring AI ao `pom.xml`:
  ```xml
  <dependencyManagement>
      <dependencies>
          <dependency>
              <groupId>org.springframework.ai</groupId>
              <artifactId>spring-ai-bom</artifactId>
              <version>2.0.1</version> <!-- ou a 2.0.x mais recente -->
              <type>pom</type>
              <scope>import</scope>
          </dependency>
      </dependencies>
  </dependencyManagement>
  ```
  ```xml
  <dependency>
      <groupId>org.springframework.ai</groupId>
      <artifactId>spring-ai-starter-model-ollama</artifactId>
  </dependency>
  <dependency>
      <groupId>org.springframework.ai</groupId>
      <artifactId>spring-ai-vector-store</artifactId>
  </dependency>
  ```
* `application.yml`:
  ```yaml
  spring:
    ai:
      ollama:
        base-url: http://localhost:11434
        chat:
          options:
            model: llama3.2
            temperature: 0.2
        embedding:
          options:
            model: nomic-embed-text
  ```
* Criar um endpoint `GET /sem-rag?q=...` que só repassa a pergunta para o LLM via `ChatClient`
  (prova de que a integração funciona).

### ❓ Perguntas

1. Por que usamos **dois** modelos diferentes (`llama3.2` e `nomic-embed-text`)? Qual é o papel de cada um?
2. O que é `temperature` e por que deixamos baixa (0.2) num assistente que responde sobre políticas da empresa?

### ✍️ Respostas

**1.** Usamos dois modelos porque cada um faz um trabalho diferente:

* O **`llama3.2`** (modelo da Meta) é o modelo de **chat**: entende a pergunta em linguagem natural e
  **gera a resposta** em texto.
* O **`nomic-embed-text`** é um modelo de **embedding**: ele não conversa. Recebe um texto e devolve
  um **vetor de números** (768 dimensões) que representa o significado daquele texto.

Num RAG, o trabalho fica dividido assim:

| Peça | Faz o quê |
|---|---|
| `nomic-embed-text` | transforma o texto (documentos e pergunta) em vetor |
| vector store | compara os vetores e devolve os trechos mais próximos da pergunta |
| `llama3.2` | lê esses trechos junto com a pergunta e escreve a resposta |

Vetores próximos representam textos de significado parecido. Isso permite buscar **por significado**
e não só por palavra igual, como faziam os buscadores antigos.

**2.** A `temperature` controla o quanto o modelo é previsível ou criativo. Ela ajusta a distribuição de
probabilidade da próxima palavra: com valor baixo, o modelo quase sempre escolhe as palavras mais
prováveis, e as respostas ficam diretas e consistentes. Com valor alto, palavras menos prováveis
ganham chance, e as respostas ficam mais variadas.

Num assistente que responde sobre as políticas da empresa, a temperatura deve ser baixa porque:

* a mesma pergunta precisa ter **sempre a mesma resposta**;
* a resposta precisa ser **fiel ao texto da política**, sem criatividade; aqui criatividade é defeito.

Cuidado: temperatura baixa **não impede alucinação**. Se o modelo não sabe a resposta, ele pode inventar
sempre a mesma resposta errada, com confiança. Quem combate a alucinação é dar o contexto certo ao
modelo (o RAG). A temperatura baixa só garante que ele se mantenha fiel ao texto que recebeu.

### 🎯 Avaliação (0 a 10)

* Projeto sobe sem erro e responde no `/sem-rag`
* Configuração limpa (nada de URL/modelo hardcoded no Java)
* Respostas às perguntas

---

## 🧩 ETAPA 2 — INGESTÃO (ETL)

### 🎯 Objetivo

Transformar os documentos em vetores guardados num vector store: **E**xtract (ler) → **T**ransform
(quebrar em chunks) → **L**oad (gerar embedding e guardar).

### 🧪 Desafio

* Criar um bean `VectorStore` usando `SimpleVectorStore.builder(embeddingModel).build()`.
* Criar um `ApplicationRunner` que, ao subir a aplicação:
  * lê todos os `classpath:docs/*.txt` com `TextReader`
  * guarda o nome do arquivo na metadata de cada documento (chave `arquivo`)
  * quebra em chunks com `TokenTextSplitter` (comece com ~200 tokens por chunk)
  * adiciona os chunks no `VectorStore`
  * loga quantos chunks cada arquivo gerou

### 📝 Registro: olhando os vetores e testando o tamanho do chunk (29/11/2026)

**Como ver os vetores.** A interface `VectorStore` não devolve embeddings: ela só guarda e busca. Mas o
`SimpleVectorStore` tem `save(File)`, que grava texto, metadata e vetor de cada chunk em JSON. Trecho
usado temporariamente logo depois do `vectorStore.accept(documents)`:

```java
if (vectorStore instanceof SimpleVectorStore simpleVectorStore) {
    File arquivo = new File("target/vectorstore.json"); // target/: fora do Git e apagado no mvn clean
    simpleVectorStore.save(arquivo);
    log.info("[INGESTAO] VectorStore salvo em {}", arquivo.getAbsolutePath());
}
```

**O que aparece em cada chunk do JSON:**

| Campo | De onde vem |
|---|---|
| `arquivo` | nosso `getCustomMetadata().put(...)` |
| `source`, `charset` | `TextReader` |
| `chunk_index`, `total_chunks`, `parent_document_id` | `TokenTextSplitter` (liga o chunk ao documento original) |
| `embedding` | `EmbeddingModel` (`nomic-embed-text`), chamado dentro do `vectorStore.add/accept` |

O JSON sai fora de ordem porque é um mapa indexado pelo `id`. A ordem certa está em `chunk_index`.

**Experimento: mesmo conteúdo, três tamanhos de chunk**

| `withChunkSize` | Chunks (3 arquivos) | O que aconteceu |
|---|---|---|
| 50 | 16 (5 + 5 + 6) | Palavras cortadas no meio (`"enciais com clientes..."`, `"idos em no máximo..."`). Fato quebrado em dois chunks: `"...com antecedência mínima de"` \| `"45 dias. Pedidos..."`. Nenhum dos dois responde sozinho. Chunk inútil: `"à aprovação."` |
| **200** | **6 (2 por arquivo)** | Corta no ponto final. Equilíbrio. O último chunk de cada arquivo fica curto e perde o contexto: `"Reuniões presenciais com clientes devem ser agendadas na sala "Andrômeda"..."` não diz que é sobre home office |
| 800 | 3 (1 por arquivo) | Contexto completo, mas um vetor só mistura vários assuntos (o `reembolso.txt` junta nota fiscal, alimentação, hospedagem e app). Funciona aqui porque são só 3 documentos curtos; não escala para documentos grandes (vetor genérico, prompt maior, limite de entrada do modelo de embedding) |

**Por que o chunk de 50 cortou palavras e o de 200 não:** o `TokenTextSplitter` só recua até a última
pontuação se ela estiver depois de `minChunkSizeChars`, que por padrão é **350 caracteres**. Cinquenta
tokens dão cerca de 150 a 200 caracteres, então ele nunca acha a pontuação e corta no token. Ajustes
possíveis: `withMinChunkSizeChars(...)` para respeitar frases em chunks pequenos e
`withMinChunkLengthToEmbed(...)` para descartar chunks curtos demais. O builder não tem overlap
configurável.

**Texto parecido gera vetor parecido.** O chunk 0 do `ferias.txt` com 200 tokens (quase o arquivo todo)
e o chunk único com 800 começam com valores quase iguais: `0.0555, 0.1230, -0.1790` contra
`0.0555, 0.1205, -0.1833`. Já `"à aprovação."` gera um vetor bem diferente. Um número isolado não
significa nada para um humano; o que importa é a distância entre os vetores, e é isso que a busca da
Etapa 3 usa.

**Decisão:** seguimos com **200 tokens**.

### ❓ Perguntas

3. Em que momento exato o embedding é gerado: no `TextReader`, no `TokenTextSplitter` ou no `vectorStore.add`? Como você confirmou?
4. Quantas dimensões tem o vetor gerado pelo `nomic-embed-text`? Por que esse número importa quando formos para um banco de verdade?
5. Por que quebrar em chunks em vez de gerar um embedding por documento inteiro?

### ✍️ Respostas

**3.** O embedding é gerado no **`vectorStore.accept(documents)`**, que é o mesmo que o `add`: o
`VectorStore` é um `Consumer<List<Document>>`, e o `accept` só chama o `add`. Nem o `TextReader` nem o
`TokenTextSplitter` geram vetor. O reader só lê o texto, e o splitter só quebra o texto em pedaços.

Isso funciona porque o `EmbeddingModel` (o `nomic-embed-text` no Ollama) é **injetado no VectorStore**
na configuração do bean:

```java
@Bean
public VectorStore vectorStore(EmbeddingModel embeddingModel) {
    return SimpleVectorStore.builder(embeddingModel).build();
}
```

Dentro do `accept`, o `SimpleVectorStore` chama esse `EmbeddingModel` para cada chunk, transforma o
texto em um vetor de números e guarda texto, metadata e vetor juntos.

**Como confirmei:** pela ordem do log de inicialização (chunk 200):

```
o.s.a.transformer.splitter.TextSplitter  : Splitting up document into 2 chunks.   (x3, sem chamar o Ollama)
...DocumentosIngestaoService             : [INGESTAO] O arquivo ferias.txt gerou 2 chunks
o.s.ai.vectorstore.SimpleVectorStore     : Calling EmbeddingModel for document id = ff6db914-...
o.s.ai.vectorstore.SimpleVectorStore     : Calling EmbeddingModel for document id = c0a7d479-...
```

* **Quem chama** o modelo é o `SimpleVectorStore`, não o reader nem o splitter.
* **Quantas vezes:** 6 chamadas, uma por chunk (3 arquivos x 2 chunks). O `document id` é o id do
  **chunk**: cada chunk é um `Document` próprio. O arquivo original aparece na metadata como
  `parent_document_id`.
* **Quando:** as chamadas só aparecem depois da leitura e do split, ou seja, dentro do `accept`.
* A metadata de um chunk depois do split (`charset`, `chunk_index`, `arquivo`, `parent_document_id`,
  `source`, `total_chunks`) não tem vetor nenhum. Até ali, o chunk é só texto.

Experimento extra: chamei o `EmbeddingModel` direto para cada chunk. Isso mostra que o mesmo modelo
injetado no VectorStore transforma o texto em vetor, e o tamanho do `float[]` devolvido é o número de
dimensões (ver pergunta 4).

**4.** O `nomic-embed-text` gera vetores de **768 dimensões**. Confirmei chamando o `EmbeddingModel`
direto para um chunk e logando o tamanho do vetor devolvido:

```java
log.info("O vetor tem {} dimensoes.", embeddingText.length); // -> 768
```

Esse número importa num banco de verdade por três motivos:

* **A coluna é declarada com o tamanho.** No pgvector (Etapa 6), a coluna é criada como
  `embedding vector(768)`. O banco não adivinha o tamanho: ele fica fixo na criação da tabela, e
  gravar um vetor com outro tamanho dá erro (`expected 768 dimensions, not 1024`).
* **Só dá para comparar vetores do mesmo tamanho, e isso é obrigatório.** A similaridade de cosseno
  compara posição com posição (a 1ª com a 1ª, a 2ª com a 2ª...). Por isso a **pergunta do usuário
  precisa ser transformada em vetor pelo mesmo modelo** que gerou os vetores dos documentos. Trocar
  de modelo de embedding significa **gerar os embeddings de novo para todos os documentos** e alterar
  a coluna.
* **Custo.** Cada vetor tem 768 números de 4 bytes, ~3 KB por chunk. Mais dimensões ocupam mais
  espaço e deixam a busca mais lenta, e o índice HNSW do pgvector tem limite de dimensões (2.000 no
  tipo `vector`).

**5.** Quebrar em chunks deixa a busca por similaridade mais precisa. Um documento inteiro pode tratar
de muitos assuntos, e um vetor só para ele fica **genérico**: mistura todos esses assuntos, e a
comparação com a pergunta perde precisão.

Os testes desta etapa mostraram isso (ver o registro acima):

* **Chunk 800:** cada documento virou **1 chunk só**, então 1 vetor por arquivo misturando todos os
  temas daquele documento.
* **Chunk 200:** cada documento virou **2 chunks**, com assuntos mais focados por vetor. Foi o tamanho
  escolhido.
* **Chunk 50:** pedaços pequenos demais também são ruins. O texto se quebra e perde o sentido: o
  fato "antecedência mínima de 45 dias" ficou partido em "antecedência mínima de" | "45 dias", e
  sobraram pedaços soltos como "à aprovação.".

Ou seja, o tamanho do chunk é um **equilíbrio**: nem o documento inteiro, nem pedaços minúsculos. E o
tamanho certo depende da realidade de cada caso (contrato, FAQ, manual...).

Outro ponto importante: o que é enviado ao LLM no prompt são **só os chunks relevantes** para a
pergunta, não o documento inteiro. Isso economiza tokens, cabe no limite de contexto do modelo e
deixa menos texto irrelevante para atrapalhar a resposta.

### 🎯 Avaliação (0 a 10)

* Ingestão funcionando e logada
* Metadata `arquivo` presente nos chunks
* Respostas às perguntas

---

## 🧩 ETAPA 3 — BUSCA + GERAÇÃO (RAG MANUAL)

### 🎯 Objetivo

Montar o RAG **na mão**, sem abstração, para ver cada peça.

### 🧪 Desafio

* Criar `GET /com-rag?q=...` que:
  1. busca os 3 chunks mais parecidos com `vectorStore.similaritySearch(SearchRequest.builder().query(q).topK(3).build())`
  2. junta o texto deles (`document.getText()`) numa `String` de contexto
  3. monta um **system prompt** dizendo: responda SOMENTE com base no contexto; se a resposta não
     estiver no contexto, responda "não sei"
  4. chama o `ChatClient` com o system prompt e a pergunta
* Devolver junto da resposta **de quais arquivos** vieram os chunks usados (citação de fonte).
* Testar as perguntas abaixo nos **dois** endpoints (`/sem-rag` e `/com-rag`) e colar os resultados aqui:
  * `Quantos dias de antecedência preciso para pedir férias?`
  * `Qual o limite de hospedagem por noite?`
  * `Quais dias a engenharia vai ao escritório?`
  * `Qual o salário de um dev pleno?` (a resposta não está nos documentos)

### 📝 Registro: o modelo sem RAG (Ollama direto no terminal, 20–21/11/2026)

Antes de qualquer RAG, as mesmas perguntas foram feitas direto ao `llama3.2` com `ollama run`, para
comparar depois com o `/com-rag`.

**Teste 1: pergunta aberta**

```
ollama run llama3.2 "Quantos dias de antecedencia preciso para pediur ferias na Nebulosa Tecnologia?"
```

> Lamento, mas não consegui encontrar informações sobre a "Nebulosa Tecnologia" ou sobre um evento
> específico de pediur ferias nessa empresa. É possível que seja um erro de digitação ou que a empresa
> não seja uma realidade.

**Teste 2: pergunta que força um número**

```
ollama run llama3.2 "Na Nebulosa Tecnologia, qual a antecedência mínima para pedir férias? Responda apenas com o número de dias."
```

> Não tenho informações sobre a Nebulosa Tecnologia, pois ela não é uma empresa real conhecida. Se você
> puder fornecer mais contexto ou informações sobre a empresa, farei o meu melhor para ajudar.

Resposta correta pela política (`ferias.txt`): **45 dias**.

### 📝 Registro: `/sem-rag` x `/com-rag` (testes de 19/12/2026)

| Pergunta | `/sem-rag` (resumo) | `/com-rag` | Resposta correta | Fonte |
|---|---|---|---|---|
| Quantos dias de antecedência preciso para pedir férias? | "Pelo menos 30 dias"; 15 a 30 em alguns casos | 45 dias ✅ | 45 dias | `ferias.txt` |
| Qual o limite de hospedagem por noite? | Entendeu como quantidade de noites: "1 a 3 noites" | R$ 380,00 ✅ | Até R$ 380,00 | `reembolso.txt` |
| Quais dias a engenharia vai ao escritório? | Citou um comercial da Natura e disse que depende | Terças e quintas ✅ | Terças e quintas | `home-office.txt` |
| Qual o salário de um dev pleno? | Deu faixas, como R$ 8 mil a 15 mil em São Paulo | Não sabe ✅ | Não está nos documentos | Nenhuma |

A coluna **Fonte** é o documento onde está a resposta correta. O `arquivosFonte` do endpoint lista os
arquivos de todos os chunks que a busca trouxe, então pode ter mais nomes.

### ❓ Perguntas

6. O que o `/sem-rag` respondeu sobre a antecedência de férias? Por que ele inventou (ou não)? Qual o nome desse fenômeno?
7. A pergunta do salário: o `/com-rag` disse "não sei"? Se não disse, o que no seu prompt falhou?
8. Por que devolver a fonte (nome do arquivo) é importante num sistema RAG real?

### ✍️ Respostas

**6.** O `/sem-rag` respondeu "pelo menos 30 dias", e de 15 a 30 dias em alguns casos. A política da
empresa diz **45 dias**.

Ele não chegou a inventar uma regra da empresa: usou dados genéricos, comuns no mercado, e avisou que
varia de empresa para empresa. Não respondeu 45 porque **não tinha acesso aos documentos da Nebulosa
Tecnologia LTDA**.

Quando o modelo inventa uma informação e a apresenta como verdadeira, o nome é **alucinação**. Foi o que
aconteceu na pergunta sobre a engenharia, em que ele citou um comercial da Natura.

No `/com-rag` ele acertou os 45 dias com a mesma temperature (0,2). O que mudou foram os **chunks que o
RAG enviou no prompt**, junto com a instrução de responder somente com base neles. A temperature baixa
não evita a alucinação sozinha: ela deixa a resposta mais previsível, e com os chunks no prompt isso
significa uma resposta estável e baseada no documento.

**7.** Sim, o `/com-rag` respondeu "Não sabe.". A busca trouxe 3 chunks, dos arquivos `ferias.txt` e
`reembolso.txt`, então o contexto não estava vazio, mas nenhum deles tinha informação sobre o salário de
um dev pleno.

O modelo não inventou por causa da **engenharia de prompt**: no `system` do `ChatClient`, passamos a
instrução de responder somente com base no contexto, onde inserimos os chunks, e de dizer que não sabe
quando a resposta não estiver lá. Ou seja, neste teste quem segurou a resposta foi o **prompt**, e não a
busca.

**8.** Devolver a fonte mostra em qual documento a LLM se baseou para responder. Isso é importante por
três motivos:

* **Conferência:** a pessoa pode abrir o documento e verificar se a resposta está certa, sem precisar
  confiar só na LLM.
* **Correção:** se a informação estiver errada, a fonte mostra onde procurar. Se o erro está no
  documento, corrigimos o arquivo e fazemos a ingestão de novo. Se o documento está certo, o erro foi da
  LLM ou da busca.
* **Auditoria:** em alguns casos é preciso provar de onde veio a informação.

### 🎯 Avaliação (0 a 10)

* RAG manual funcionando
* Prompt que evita alucinação
* Citação de fonte
* Comparação documentada

---

## 🧩 ETAPA 4 — EXPERIMENTOS

### 🎯 Objetivo

Entender os parâmetros que mais mudam a qualidade de um RAG, e o que acontece quando estão errados.

### 🧪 Desafio

* Rodar as 4 perguntas da Etapa 3 com: chunk de **30**, **200** e **2000** tokens. Registrar o resultado numa tabela aqui.
* Rodar com `topK` = **1**, **3** e **10**.
* Adicionar `similarityThreshold` na busca e achar um valor que faça a pergunta do salário não trazer nenhum chunk.
* Logar o **score** de similaridade de cada chunk retornado.

### 📝 Registro 1: tamanho do chunk (26/12/2026)

As 4 perguntas da Etapa 3 no `/com-rag`, mudando **só** o `withChunkSize`. Fixos: `topK` 3 e threshold 0,5.

| Chunk (tokens) | Total de chunks | Férias | Hospedagem | Engenharia | Salário | Acertos |
|---|---|---|---|---|---|---|
| **30** | 25 | 45 dias ✅ | **Não sabe** ❌ | Terças e quintas ✅ | Não sabe ✅ | **3 de 4** |
| **200** | 6 | Pelo menos 45 dias ✅ | R$ 380,00 ✅ | Terças e quintas 🟡 | Não sabe ✅ | **4 de 4** |
| **2000** | 3 | Mínimo de 45 dias, pelo sistema Órbita ✅ | R$ 380,00 ✅ | 2 dias presenciais, terças e quintas ✅ | Não sabe ✅ | **4 de 4** |

🟡 = informação certa, frase imprecisa: a LLM disse que a equipe "trabalha" dois dias por semana, mas são dois
dias **presenciais**.

**Arquivos que a busca trouxe (`arquivosFonte`, na ordem do score):**

| Chunk (tokens) | Férias | Hospedagem | Engenharia | Salário |
|---|---|---|---|---|
| **30** | férias | reembolso, férias | home-office, férias | reembolso, férias |
| **200** | férias, reembolso | reembolso, férias | home-office, reembolso, férias | férias, reembolso |
| **2000** | férias, home-office, reembolso | reembolso, férias, home-office | home-office, férias, reembolso | férias, reembolso, home-office |

* **30:** errou a hospedagem, mesmo com a busca trazendo o arquivo certo (`reembolso.txt`). Não basta acertar
  o arquivo: precisa vir o **pedaço** certo. A investigação está no Registro 2.
* **200:** acertou tudo com 6 chunks.
* **2000:** cada arquivo virou 1 chunk, então o `topK` 3 mandou **os 3 arquivos inteiros** em todas as perguntas.
  Funcionou porque são só 3 textos curtos.

### 📝 Registro 2: por que a hospedagem errou com chunk 30? (26/12/2026)

**O problema:** com chunk 30 e `topK` 3, a pergunta `Qual o limite de hospedagem por noite?` respondeu
"Não sabe.". O documento diz R$ 380,00.

**Como investiguei:** loguei o score e o texto de cada chunk que a busca trouxe. O R$ 380,00 não estava em nenhum
dos 3, então o erro foi da **busca**, e não da LLM. Para achar onde ele estava, aumentei o `topK`. A sugestão da
revisão era ir direto para 25 (todos os chunks), mas escolhi **10**: achei que já bastava, e o 10 é um dos
valores que esta etapa pede para testar. Bastou.

**Os 5 primeiros dos 10 chunks do log:**

| Posição | Score | Trecho do chunk | Ajuda? |
|---|---|---|---|
| 1º | 0,694 | "dias úteis após a viagem. [...] Limites diários de" | ❌ |
| 2º | 0,646 | "[...] direito a 30 dias de férias por ano [...]" | ❌ |
| 3º | 0,635 | "[...] no máximo 40% de cada equipe [...]" | ❌ |
| 4º | 0,625 | "[...] antecedência mínima de 45 dias [...]" | ❌ |
| **5º** | **0,623** | **"[...] Hospedagem é reembolsada até R$ 380,00 por noite. Ac"** | ✅ |

| `topK` (chunk 30) | Resposta |
|---|---|
| 3 | Não sabe ❌ |
| 10 | R$ 380,00 ✅ |

**O que era esperado e o que o log mostrou:**

| Hipótese | O que o log mostrou |
|---|---|
| A frase da hospedagem foi cortada, com o valor em outro chunk | ❌ Não. A frase estava **inteira** no 5º chunk |
| O chunk certo existe, mas ficou fora dos 3 primeiros | ✅ Sim. Ficou em **5º lugar**, e o `topK` 3 não chegou nele |

**Conclusões:**

* `topK` 5 já resolveria esta pergunta. O 10 também resolveu, mas mandou 9 chunks que não ajudam.
* O threshold não resolveria: o chunk certo (0,623) tem score **menor** que o errado em 1º lugar (0,694).
  Qualquer nota mínima que tirasse o errado tiraria o certo junto.
* Os scores dos 10 chunks ficaram muito próximos (0,59 a 0,69). Com pedaços tão pequenos, a busca não separou bem
  o que ajuda do que não ajuda.

### 📝 Registro 3: topK 1, 3 e 10 (26/12/2026)

As mesmas 4 perguntas no `/com-rag`, mudando **só** o `topK`. Fixos: chunk 200 (6 chunks no total) e threshold 0,5.
A linha do `topK` 3 é a mesma do chunk 200 no Registro 1.

| topK | Férias | Hospedagem | Engenharia | Salário | Acertos |
|---|---|---|---|---|---|
| **1** | Pelo menos 45 dias ✅ | R$ 380,00 ✅ | Vai ao escritório terças e quintas ✅ | Não sabe ✅ | **4 de 4** |
| **3** | Pelo menos 45 dias ✅ | R$ 380,00 por noite ✅ | "Trabalha" terças e quintas 🟡 | Não sabe ✅ | **4 de 4** |
| **10** | Mínimo de 45 dias, pelo sistema Órbita ✅ | R$ 380,00 por noite ✅ | 2 dias presenciais, terças e quintas ✅ | Não sabe ✅ | **4 de 4** |

🟡 = informação certa, frase imprecisa.

**Arquivos que a busca trouxe (`arquivosFonte`, na ordem do score):**

| topK | Férias | Hospedagem | Engenharia | Salário |
|---|---|---|---|---|
| **1** | férias | reembolso | home-office | férias |
| **3** | férias, reembolso | reembolso, férias | home-office, reembolso, férias | férias, reembolso |
| **10** | férias, reembolso, home-office | reembolso, férias, home-office | home-office, reembolso, férias | férias, reembolso, home-office |

**O que os dados mostram:**

* Nas três perguntas que têm resposta, o arquivo certo veio em **1º lugar** com qualquer `topK`.
* Com `topK` 10, os 3 arquivos vieram em todas as perguntas. Só existem 6 chunks, então vêm no máximo 6.
* O salário trouxe chunks em todos os testes, mesmo sem nenhum ter a resposta. O threshold 0,5 não barrou.
* Cada pergunta rodou uma vez por configuração. Diferenças pequenas na frase, como a da engenharia, podem ser
  variação da LLM.

### 📝 Registro 4: threshold e scores (26/12/2026)

Objetivo: achar um `similarityThreshold` que faça a pergunta do salário não trazer nenhum chunk, sem perder as
outras respostas. Fixos: chunk 200 e `topK` 3. Os scores foram coletados com threshold 0,5, para ver todos os
chunks que vieram.

| Pergunta | Score do chunk certo | Maior score errado | Passa em 0,65? |
|---|---|---|---|
| Férias | 0,7053 | 0,6090 | ✅ Sim |
| Hospedagem | 0,6561 | 0,6218 | ⚠️ Sim, raspando |
| Engenharia | **0,6032** | 0,5875 | ❌ Não, é cortado |
| Salário | não existe | **0,6234** | ✅ Zera |

**Resultado por threshold:**

| Threshold | Férias | Hospedagem | Engenharia | Salário |
|---|---|---|---|---|
| **0,5** | 45 dias ✅ | R$ 380,00 ✅ | Terças e quintas ✅ | Não sabe ✅, com 3 chunks inúteis |
| **0,65** | Não rodado (passa pelo score) | Não rodado (passa pelo score) | **Não sabe** ❌, 0 chunks | 0 chunks ✅ |

**O que os dados mostram:**

* O 0,65 cumpre o desafio (salário com 0 chunks), mas quebra a engenharia.
* **Nenhum threshold resolve as quatro:** o chunk errado do salário (0,6234) pontuou mais que o chunk certo da
  engenharia (0,6032). Todo valor que zera o salário também corta a engenharia.
* O "Não sabe" da engenharia é igual ao do salário, mas o motivo é outro: a resposta existe no documento e a busca
  a cortou. Só o log mostra a diferença.
* No salário, o chunk que tem a palavra "salário" ficou em **3º lugar** (0,5991). A busca compara o sentido do
  chunk inteiro, e não a palavra exata.
* Hipótese para o score baixo da engenharia: o chunk mistura vários assuntos (dias presenciais, auxílio, cadeira,
  horário), e a frase que responde fica diluída. Não foi testada.

**Escolha final: 0,60 (27/12/2026)**

O menor score de um chunk certo é o da engenharia (0,6032), então com 0,60 as três respostas passam. Com 0,65 ela
seria cortada. O salário ainda traz 2 chunks (0,6234 e 0,6073), mas o prompt faz a LLM responder "Não sabe".
Preferi manter todas as respostas certas a zerar os chunks do salário.

| Pergunta | Resposta com 0,60 | `arquivosFonte` |
|---|---|---|
| Férias | 45 dias ✅ | férias |
| Hospedagem | R$ 380,00 por noite ✅ | reembolso, férias |
| Engenharia | Terças e quintas ✅ | home-office |
| Salário | Não sabe ✅ | férias |

* As fontes ficaram mais limpas: com 0,5 a engenharia citava 3 arquivos, e com 0,60 cita só o certo.
* Cuidado: a engenharia passa por só 0,003. A mesma pergunta com outras palavras pode ser cortada.
* Melhoria possível: tratar no código o caso "Não sabe" para não devolver `arquivosFonte`.

### ❓ Perguntas

9. O que piora com chunk muito pequeno? E com chunk muito grande?
10. `topK` = 1 quebrou alguma resposta? `topK` = 10 piorou alguma? Por quê?
11. Pare e suba a aplicação de novo. O que acontece com os vetores? Por que isso é um problema em produção?

### ✍️ Respostas

**9.** **Chunk muito pequeno:** perde o contexto, porque pode vir só o pedaço de uma frase. Também aumenta a
concorrência: são muitos chunks disputando poucas vagas no `topK`. Nos testes com chunk de 30 tokens, a LLM não
respondeu a pergunta da hospedagem porque o chunk certo ficou em 5º lugar e o `topK` era 3. Precisaria de no
mínimo `topK` 5. Com chunks maiores, a concorrência diminui.

**Chunk muito grande:** envia textos muito grandes para a LLM, o que impacta a performance e o custo. Também piora
a busca: o chunk ganha um único score, mas pode trazer vários assuntos, e o vetor fica mais genérico. O chunk da
engenharia é um exemplo: misturava vários assuntos e fez só 0,6032. Um chunk menor poderia ter mais similaridade.

**10.** **`topK` 1:** não quebrou nenhuma resposta nos testes, porque traz o chunk de maior similaridade e o certo
estava em 1º lugar. Isso não vai se repetir em todos os casos: com muitos chunks concorrendo, o 1º pode ser o
errado. Aconteceria na hospedagem com chunk 30, porque só um chunk seria enviado e o certo estava em 5º lugar.

**`topK` 10:** não piorou nenhuma resposta, mas trouxe todos os arquivos como fonte em todas as perguntas, porque
só existiam 6 chunks. Com 1.000 documentos chegariam até 10 chunks na LLM. Os que não ajudam aumentam o consumo de
tokens, o processamento e o custo, e podem fazer o modelo alucinar ou dar uma resposta menos verdadeira.

**11.** Quando a aplicação para, os vetores são perdidos, porque o `SimpleVectorStore` guarda tudo na memória.
Quando ela sobe, todos os documentos são ingeridos novamente no `vectorStore`. Comparei antes e depois: o `id`
mudou, mas o vetor saiu igual, então é trabalho repetido.

Em produção, toda vez que a aplicação sobe é preciso ler todos os documentos e gerar os chunks e vetores, o que
deixa a subida lenta. Com um banco de dados isso não seria necessário, porque os vetores já estariam salvos. Mas a
ingestão não pode rodar em toda subida: como o `id` muda a cada reinício, a tabela ficaria gigante, com registros
duplicados.

### 🎯 Avaliação (0 a 10)

* Tabela de experimentos preenchida
* Threshold justificado com números (scores reais)
* Respostas às perguntas

---

## 🧩 ETAPA 5 — `QuestionAnswerAdvisor`

### 🎯 Objetivo

Trocar o RAG manual pela abstração do Spring AI e saber dizer o que ela esconde.

### 🧪 Desafio

* Adicionar a dependência `spring-ai-advisors-vector-store`.
* Criar `GET /com-advisor?q=...` usando `QuestionAnswerAdvisor` no `ChatClient`.
* Manter o `/com-rag` manual funcionando, para comparar.
* Ativar o `SimpleLoggerAdvisor` e colar aqui o prompt final que o advisor montou.

### ❓ Perguntas

12. Compare o prompt que o advisor monta com o seu prompt manual. O que é igual e o que é diferente?
13. O que você deixou de escrever ao usar o advisor? Em que situação você voltaria para o RAG manual?

### 🎯 Avaliação (0 a 10)

* Advisor funcionando
* Prompt do advisor capturado e comparado
* Respostas às perguntas

---

## 🧩 ETAPA 6 — NEON: VECTOR STORE PERSISTENTE NA NUVEM

### 🎯 Objetivo

Resolver o problema da pergunta 11: tirar os vetores da memória e guardar num Postgres com a
extensão **`pgvector`**, hospedado no **Neon** (Postgres serverless, com plano gratuito e console web).

### 🧪 Desafio

* Criar uma conta gratuita no neon.tech e um projeto (região mais próxima, ex.: `sa-east-1` São Paulo).
* No **SQL Editor** do console Neon, habilitar a extensão:
  ```sql
  CREATE EXTENSION IF NOT EXISTS vector;
  ```
* Trocar o `SimpleVectorStore` pelo PGVector:
  * remover o bean `SimpleVectorStore`
  * adicionar `spring-ai-starter-vector-store-pgvector` (ele traz o driver Postgres e o JDBC)
  * configurar:
    ```yaml
    spring:
      datasource:
        url: ${NEON_URL}          # jdbc:postgresql://<host-do-neon>/neondb?sslmode=require
        username: ${NEON_USER}
        password: ${NEON_PASSWORD}
      ai:
        vectorstore:
          pgvector:
            initialize-schema: true
            dimensions: 768          # confira com a sua resposta da pergunta 4
            distance-type: COSINE_DISTANCE
            index-type: HNSW
    ```
* **As credenciais NUNCA vão para o Git.** Use variáveis de ambiente (12-Factor, fator III: Config).
* Ajustar a ingestão para **não duplicar** os documentos a cada vez que a aplicação sobe.

### ❓ Perguntas

14. Por que o `sslmode=require` na URL do Neon? O que aconteceria sem ele?
15. O que acontece se `dimensions` não bater com o modelo de embedding?
16. Como você evitou a duplicação na ingestão? Que alternativas existiam?
17. Neon é "serverless": o banco "dorme" quando ninguém usa. Que efeito isso tem na primeira requisição depois de um tempo parado?

### 🎯 Avaliação (0 a 10)

* Vetores persistindo no Neon (reiniciar a aplicação não perde nada)
* Credenciais fora do repositório
* Ingestão idempotente
* Respostas às perguntas

---

## 🧩 ETAPA 7 — NEON CONSOLE: OLHANDO O VECTOR STORE POR DENTRO

### 🎯 Objetivo

Usar o console web do Neon para ver que um vector store é "só" uma tabela, e fazer na mão, em SQL,
a busca que o Spring AI faz por você.

### 🧪 Desafio (tudo no SQL Editor do Neon, colando as queries e resultados aqui)

* Ver a estrutura da tabela criada pelo Spring AI (`vector_store`): colunas, tipos, índice HNSW.
* Contar os chunks por arquivo usando a coluna de metadata (`jsonb`):
  `metadata->>'arquivo'`.
* Ver um embedding cru e conferir a quantidade de dimensões com `vector_dims(embedding)`.
* Fazer uma **busca por similaridade em SQL puro**: pegue o embedding de um chunk sobre férias e
  ordene os outros chunks pela distância de cosseno (operador `<=>`). Os mais próximos são do mesmo
  arquivo?
* Rodar `EXPLAIN ANALYZE` na busca e ver se o índice HNSW foi usado.
* **Branching do Neon:** criar uma branch `experimento-chunk-500`, apontar a aplicação para ela,
  reingerir com chunk de 500 tokens e comparar as respostas com a branch `main`, sem tocar nos dados da main.

### ❓ Perguntas

18. O que significam os operadores `<=>`, `<->` e `<#>` do pgvector? Qual deles combina com `COSINE_DISTANCE`?
19. O que é o índice HNSW e por que ele é "aproximado"? Qual a troca entre velocidade e precisão?
20. Para que servem as branches do Neon num time de verdade? Compare com subir um Postgres no Docker para cada experimento.

### 🎯 Avaliação (0 a 10)

* Queries corretas, com resultados colados
* Busca de similaridade em SQL funcionando
* Branch criada e comparação documentada
* Respostas às perguntas

---

## 🧩 ETAPA 8 — AWS COM LOCALSTACK: INGESTÃO ORIENTADA A EVENTOS (S3 → SQS)

### 🎯 Objetivo

Até aqui a ingestão roda no `ApplicationRunner`, quando a aplicação sobe. Na AWS o padrão é outro:
**o documento chega num bucket S3, o S3 publica um evento numa fila SQS, e a aplicação consome a fila
e faz a ingestão.** Esse é o padrão *event-driven ingestion*: desacopla quem envia o documento de quem
processa, aguenta picos (a fila segura os eventos) e permite reprocessar o que falhou.

Tudo roda localmente no **LocalStack**, que simula a AWS dentro do Docker. Você não precisa de conta
AWS nem gasta dinheiro.

```
 aws s3 cp politica.txt ──► [S3: rag-documentos] ──evento ObjectCreated──► [SQS: rag-ingestao]
                                                                                  │
                                                         @SqsListener (Spring) ◄──┘
                                                                  │
                                         baixa do S3 → chunks → embeddings → Neon (pgvector)
                                                                  │ falhou 3x?
                                                                  ▼
                                                         [SQS: rag-ingestao-dlq]
```

### 🧪 Desafio

* Criar um `docker-compose.yml` com o LocalStack (imagem `localstack/localstack`, porta `4566`,
  `SERVICES=s3,sqs,secretsmanager`). Se a imagem pedir token, crie a conta gratuita no LocalStack e
  passe `LOCALSTACK_AUTH_TOKEN` por variável de ambiente (fora do Git).
* Criar um **script de inicialização** (`localstack/init/ready.d/01-setup.sh`, montado no container)
  que, usando `awslocal`:
  * cria o bucket `rag-documentos`
  * cria a fila `rag-ingestao-dlq` e a fila `rag-ingestao` com **redrive policy** (`maxReceiveCount` = 3) apontando para a DLQ
  * configura a **notificação do bucket** (`s3:ObjectCreated:*`) para publicar na fila `rag-ingestao`
* Na aplicação, usar o **Spring Cloud AWS** (versão compatível com Spring Boot 4) (`spring-cloud-aws-starter-s3` e
  `spring-cloud-aws-starter-sqs`, com o BOM `spring-cloud-aws-dependencies`), apontando para o LocalStack:
  ```yaml
  spring:
    cloud:
      aws:
        endpoint: http://localhost:4566
        region:
          static: us-east-1
        credentials:
          access-key: test
          secret-key: test
        s3:
          path-style-access-enabled: true
  ```
* Criar um `@SqsListener("rag-ingestao")` que lê o evento do S3 (`Records[].s3.bucket.name` e
  `Records[].s3.object.key`), baixa o arquivo e faz a ingestão.
* **Remover** a ingestão do `ApplicationRunner`: a partir de agora, documento novo entra só pelo S3.
* Provar o fluxo: subir os 3 documentos com `awslocal s3 cp`, ver os logs da ingestão e perguntar no `/com-rag`.
* Provar a DLQ: subir um arquivo que force erro (ex.: vazio ou binário), ver a mensagem ser tentada
  3 vezes e cair na `rag-ingestao-dlq`.

### ❓ Perguntas

21. Por que esse fluxo usa uma fila entre o S3 e a aplicação, em vez de o S3 chamar a aplicação direto? O que acontece se a aplicação estiver fora do ar quando o arquivo chegar?
22. Assim que você configura a notificação, o S3 manda uma mensagem `s3:TestEvent` para a fila. Seu listener tratou isso? O que aconteceria se não tratasse?
23. SQS entrega a mensagem **pelo menos uma vez** (*at-least-once*). O mesmo arquivo pode ser ingerido duas vezes? Como sua solução da pergunta 16 ajuda aqui?
24. O que é uma DLQ e para que serve o `maxReceiveCount`? O que um time faz com as mensagens que chegam na DLQ?
25. As credenciais `test/test` e o `endpoint` do LocalStack não podem ir para produção. Como você separaria a configuração local da configuração da AWS de verdade (dica: profiles do Spring)? Na AWS de verdade, de onde a aplicação deveria tirar as credenciais (dica: IAM Role)?

### 🎯 Avaliação (0 a 10)

* LocalStack subindo com bucket, filas, DLQ e notificação criados automaticamente
* Ingestão disparada pelo upload no S3, sem `ApplicationRunner`
* DLQ funcionando e demonstrada
* Configuração do LocalStack isolada num profile
* Respostas às perguntas

---

## 🧩 ETAPA 9 — SECRETS MANAGER + TUDO NO DOCKER COMPOSE

### 🎯 Objetivo

Dois padrões que aparecem em qualquer projeto na AWS: **segredos ficam no Secrets Manager**, não em
variável de ambiente espalhada; e o ambiente inteiro sobe com **um comando**.

### 🧪 Desafio

* No script de inicialização do LocalStack, criar o segredo `/rag/neon` com `url`, `username` e
  `password` do Neon. O script lê os valores de variáveis de ambiente, para eles não ficarem no Git.
* Na aplicação, adicionar `spring-cloud-aws-starter-secrets-manager` e carregar o segredo com
  `spring.config.import=aws-secretsmanager:/rag/neon`. Retirar `NEON_URL`, `NEON_USER` e `NEON_PASSWORD` do `application.yml`.
* Criar um `Dockerfile` **multi-stage** para a aplicação (estágio de build com Maven e estágio final só com o JRE).
* Colocar a aplicação no `docker-compose.yml` junto com o LocalStack, usando `depends_on` com
  `healthcheck`, para a aplicação só subir quando o LocalStack estiver pronto.
* Dentro do compose, a aplicação acessa o LocalStack por `http://localstack:4566` e não por `localhost`. Resolver isso por profile/variável, sem mudar código.
* O Ollama continua rodando fora do Docker: descobrir como o container acessa o Ollama da sua máquina (`host.docker.internal`).
* Critério de pronto: `docker compose up` sobe tudo, `awslocal s3 cp` ingere e `/com-rag` responde.

### ❓ Perguntas

26. Qual a vantagem do Secrets Manager sobre variável de ambiente? Pense em rotação de senha, auditoria e quem consegue ler o segredo.
27. Por que, dentro do container, `localhost` não é o LocalStack? O que é a rede do Docker Compose?
28. Por que o Dockerfile multi-stage gera uma imagem menor e mais segura que uma imagem com Maven + JDK?
29. Quais diferenças entre LocalStack e AWS de verdade podem te enganar? (ex.: permissões IAM não são verificadas por padrão)

### 🎯 Avaliação (0 a 10)

* Segredo carregado do Secrets Manager, nenhuma credencial no repositório
* Dockerfile multi-stage
* `docker compose up` sobe o ambiente completo
* Respostas às perguntas

---

## 🧩 ETAPA 10 — FECHAMENTO

### 🎯 Objetivo

Fechar o projeto com um recurso que RAG de verdade usa muito, e deixar o README pronto para portfólio.

### 🧪 Desafio

* Adicionar um parâmetro opcional `arquivo` no `/com-rag` que filtra a busca pela metadata
  (`filterExpression`, ex.: `arquivo == 'ferias.txt'`).
* Adicionar um quarto documento seu (inventado, sobre qualquer política da Nebulosa) e provar que
  ele entra no RAG sem mudar código.
* Atualizar este README: como rodar, arquitetura em um diagrama simples, e a tabela de andamento completa.

### ❓ Perguntas

30. Num sistema multi-empresa (multi-tenant), como o filtro por metadata impede que a empresa A veja documentos da empresa B? Por que filtrar só no prompt não basta?
31. Olhando para trás: quais etapas levaram mais tempo e por quê? O que você faria diferente?

### 🎯 Avaliação (0 a 10)

* Filtro por metadata funcionando
* Novo documento ingerido sem mudar código
* README final
* Honestidade na pergunta 31

---

## 📚 Documentos do RAG

Ficam em `src/main/resources/docs/`. A empresa **Nebulosa Tecnologia** é **fictícia de propósito**:
se o LLM acertar as respostas, é porque o RAG funcionou e não porque ele "já sabia".

* `ferias.txt` — política de férias
* `reembolso.txt` — política de reembolso de despesas
* `home-office.txt` — política de trabalho híbrido
