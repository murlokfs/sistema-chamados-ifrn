package br.edu.ifrn.chamados.mapper;

import br.edu.ifrn.chamados.dto.AbrirChamadoRequest;
import br.edu.ifrn.chamados.dto.ChamadoResponse;
import br.edu.ifrn.chamados.dto.ChamadoResumoResponse;
import br.edu.ifrn.chamados.model.Chamado;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

// uses = InteracaoMapper: a lista de interações do chamado é convertida pelo InteracaoMapper.
@Mapper(componentModel = "spring", uses = InteracaoMapper.class, injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface ChamadoMapper {

    @Mapping(target = "categoriaId", source = "categoria.id")
    @Mapping(target = "categoriaNome", source = "categoria.nome")
    @Mapping(target = "setorId", source = "categoria.setor.id")
    @Mapping(target = "setorSigla", source = "categoria.setor.sigla")
    @Mapping(target = "solicitanteId", source = "solicitante.id")
    @Mapping(target = "solicitanteNome", source = "solicitante.nome")
    @Mapping(target = "tecnicoId", source = "tecnico.id")
    @Mapping(target = "tecnicoNome", source = "tecnico.nome")
    ChamadoResponse toResponse(Chamado chamado);

    @Mapping(target = "categoriaId", source = "categoria.id")
    @Mapping(target = "categoriaNome", source = "categoria.nome")
    @Mapping(target = "setorId", source = "categoria.setor.id")
    @Mapping(target = "setorSigla", source = "categoria.setor.sigla")
    @Mapping(target = "solicitanteId", source = "solicitante.id")
    @Mapping(target = "solicitanteNome", source = "solicitante.nome")
    @Mapping(target = "tecnicoId", source = "tecnico.id")
    @Mapping(target = "tecnicoNome", source = "tecnico.nome")
    ChamadoResumoResponse toResumo(Chamado chamado);

    List<ChamadoResumoResponse> toResumoList(List<Chamado> chamados);

    // Campos que o cliente não pode definir: o service preenche status, data, solicitante etc.
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "dataAbertura", ignore = true)
    @Mapping(target = "dataFechamento", ignore = true)
    @Mapping(target = "solucao", ignore = true)
    @Mapping(target = "solicitante", ignore = true)
    @Mapping(target = "categoria", ignore = true)
    @Mapping(target = "tecnico", ignore = true)
    @Mapping(target = "interacoes", ignore = true)
    Chamado toEntity(AbrirChamadoRequest request);
}
