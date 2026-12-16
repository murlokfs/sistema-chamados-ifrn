package br.edu.ifrn.chamados.mapper;

import br.edu.ifrn.chamados.dto.RegistroRequest;
import br.edu.ifrn.chamados.dto.UsuarioAtualizacaoRequest;
import br.edu.ifrn.chamados.dto.UsuarioRequest;
import br.edu.ifrn.chamados.dto.UsuarioResponse;
import br.edu.ifrn.chamados.model.Usuario;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

import java.util.List;

@Mapper(componentModel = "spring")
public interface UsuarioMapper {

    // UsuarioResponse não tem campo "senha", então a senha nunca é copiada para a resposta.
    @Mapping(target = "setorId", source = "setor.id")
    @Mapping(target = "setorNome", source = "setor.nome")
    UsuarioResponse toResponse(Usuario usuario);

    List<UsuarioResponse> toResponseList(List<Usuario> usuarios);

    // A senha é ignorada porque o service grava a versão criptografada (BCrypt), nunca o texto puro.
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "senha", ignore = true)
    @Mapping(target = "setor", ignore = true)
    @Mapping(target = "ativo", ignore = true)
    @Mapping(target = "authorities", ignore = true) // vem de UserDetails e é calculado a partir do tipo
    Usuario toEntity(UsuarioRequest request);

    // No registro público o cliente não escolhe o tipo: o service define SOLICITANTE.
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "senha", ignore = true)
    @Mapping(target = "tipo", ignore = true)
    @Mapping(target = "setor", ignore = true)
    @Mapping(target = "ativo", ignore = true)
    @Mapping(target = "authorities", ignore = true) // vem de UserDetails e é calculado a partir do tipo
    Usuario fromRegistro(RegistroRequest request);

    // Atualização parcial: com IGNORE, um campo que chegou nulo não apaga o valor atual.
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "senha", ignore = true)
    @Mapping(target = "setor", ignore = true)
    @Mapping(target = "ativo", ignore = true)
    @Mapping(target = "authorities", ignore = true) // vem de UserDetails e é calculado a partir do tipo
    void atualizar(UsuarioAtualizacaoRequest request, @MappingTarget Usuario usuario);
}
