package br.edu.ifrn.chamados.dto;

import br.edu.ifrn.chamados.model.TipoUsuario;
import jakarta.validation.constraints.*;

// Usado pelo ADMIN para cadastrar usuários (principalmente técnicos, com setorId).
public record UsuarioRequest(
        @NotBlank @Size(max = 100) String nome,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 6, max = 72) String senha,
        @NotBlank @Size(max = 30) String matricula,
        @NotNull TipoUsuario tipo,
        @Positive Long setorId) {
}
