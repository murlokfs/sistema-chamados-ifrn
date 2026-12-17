package br.edu.ifrn.chamados.dto;

import br.edu.ifrn.chamados.model.Prioridade;
import br.edu.ifrn.chamados.model.StatusChamado;
import java.time.OffsetDateTime;

// Usado nas listagens: mesmo conteúdo do detalhe, sem carregar o histórico de interações.
public record ChamadoResumoResponse(Long id, String titulo, String descricao, String local,
                                    Prioridade prioridade, StatusChamado status,
                                    OffsetDateTime dataAbertura, OffsetDateTime dataFechamento, String solucao,
                                    Long categoriaId, String categoriaNome, Long setorId, String setorSigla,
                                    Long solicitanteId, String solicitanteNome,
                                    Long tecnicoId, String tecnicoNome) {
}
