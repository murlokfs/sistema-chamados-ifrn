package br.edu.ifrn.chamados.mapper;

import br.edu.ifrn.chamados.dto.CategoriaRequest;
import br.edu.ifrn.chamados.dto.CategoriaResponse;
import br.edu.ifrn.chamados.model.Categoria;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.util.List;

@Mapper(componentModel = "spring")
public interface CategoriaMapper {

    // Campos achatados: categoria.setor.nome -> setorNome.
    @Mapping(target = "setorId", source = "setor.id")
    @Mapping(target = "setorNome", source = "setor.nome")
    @Mapping(target = "setorSigla", source = "setor.sigla")
    CategoriaResponse toResponse(Categoria categoria);

    List<CategoriaResponse> toResponseList(List<Categoria> categorias);

    // O setor é buscado no service a partir do setorId, por isso é ignorado aqui.
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "setor", ignore = true)
    Categoria toEntity(CategoriaRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "setor", ignore = true)
    void atualizar(CategoriaRequest request, @MappingTarget Categoria categoria);
}
