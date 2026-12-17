package br.edu.ifrn.chamados.dto;

import jakarta.validation.constraints.*;

// Cadastro público: quem se registra é sempre SOLICITANTE.
public record RegistroRequest(
        @NotBlank @Size(max = 100) String nome,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 6, max = 72) String senha,
        @NotBlank @Size(max = 30) String matricula) {
}
