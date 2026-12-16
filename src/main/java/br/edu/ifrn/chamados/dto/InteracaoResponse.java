package br.edu.ifrn.chamados.dto;

import java.time.OffsetDateTime;

public record InteracaoResponse(Long id, Long chamadoId, String texto, OffsetDateTime dataHora,
                                Long autorId, String autorNome) {
}
