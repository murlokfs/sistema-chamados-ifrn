package br.edu.ifrn.chamados.dto;

import br.edu.ifrn.chamados.model.TipoUsuario;
import java.time.Instant;

public record LoginResponse(String token, String tipo, Instant expiraEm, TipoUsuario perfil) {
}
