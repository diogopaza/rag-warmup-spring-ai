package br.com.new_rag.dto;

import java.util.List;

public record ResponseDto(String resposta,
                          List<String> arquivosFonte) {
}
