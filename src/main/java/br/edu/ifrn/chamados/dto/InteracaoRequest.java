package br.edu.ifrn.chamados.dto;

import jakarta.validation.constraints.*;

// O autor não vem no corpo: é o usuário dono do token.
public record InteracaoRequest(
        @NotBlank @Size(max = 5000) String texto) {
}
