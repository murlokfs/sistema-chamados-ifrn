package br.edu.ifrn.chamados.dto;

import br.edu.ifrn.chamados.model.TipoUsuario;
import jakarta.validation.constraints.*;

// Atualização parcial: só os campos enviados (não nulos) são alterados.
public record UsuarioAtualizacaoRequest(
        @Size(min = 1, max = 100) String nome,
        @Email @Size(max = 254) String email,
        @Size(min = 6, max = 72) String senha,
        @Size(min = 1, max = 30) String matricula,
        TipoUsuario tipo,
        @Positive Long setorId) {
}
