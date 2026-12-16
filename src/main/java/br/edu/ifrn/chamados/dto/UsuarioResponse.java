package br.edu.ifrn.chamados.dto;

import br.edu.ifrn.chamados.model.TipoUsuario;

// Não existe campo de senha aqui: ela nunca sai da API.
public record UsuarioResponse(Long id, String nome, String email, String matricula,
                              TipoUsuario tipo, boolean ativo, Long setorId, String setorNome) {
}
