package br.edu.ifrn.chamados.dto;

import jakarta.validation.constraints.*;

public record ResolverChamadoRequest(
        @NotBlank @Size(max = 5000) String solucao) {
}
