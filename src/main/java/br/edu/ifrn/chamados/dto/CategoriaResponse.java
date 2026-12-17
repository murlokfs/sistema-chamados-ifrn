package br.edu.ifrn.chamados.dto;

public record CategoriaResponse(Long id, String nome, String descricao,
                                Long setorId, String setorNome, String setorSigla) {
}
