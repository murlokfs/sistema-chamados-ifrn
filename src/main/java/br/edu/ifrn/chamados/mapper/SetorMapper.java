package br.edu.ifrn.chamados.mapper;

import br.edu.ifrn.chamados.dto.SetorRequest;
import br.edu.ifrn.chamados.dto.SetorResponse;
import br.edu.ifrn.chamados.model.Setor;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.util.List;

/**
 * O MapStruct gera a implementação desta interface em tempo de compilação
 * (target/generated-sources/annotations/.../SetorMapperImpl.java).
 * Com componentModel = "spring", a classe gerada vira um @Component e pode ser injetada.
 */
@Mapper(componentModel = "spring")
public interface SetorMapper {

    SetorResponse toResponse(Setor setor);

    List<SetorResponse> toResponseList(List<Setor> setores);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "categorias", ignore = true)
    @Mapping(target = "tecnicos", ignore = true)
    Setor toEntity(SetorRequest request);

    // @MappingTarget: em vez de criar um objeto novo, copia os dados para a entidade já carregada.
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "categorias", ignore = true)
    @Mapping(target = "tecnicos", ignore = true)
    void atualizar(SetorRequest request, @MappingTarget Setor setor);
}
