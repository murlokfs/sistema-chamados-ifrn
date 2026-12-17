package br.edu.ifrn.chamados.service;

import br.edu.ifrn.chamados.dto.*;
import br.edu.ifrn.chamados.exception.RecursoNaoEncontradoException;
import br.edu.ifrn.chamados.exception.RegraNegocioException;
import br.edu.ifrn.chamados.mapper.UsuarioMapper;
import br.edu.ifrn.chamados.model.Setor;
import br.edu.ifrn.chamados.model.TipoUsuario;
import br.edu.ifrn.chamados.model.Usuario;
import br.edu.ifrn.chamados.repository.ChamadoRepository;
import br.edu.ifrn.chamados.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final ChamadoRepository chamadoRepository;
    private final SetorService setorService;
    private final UsuarioMapper usuarioMapper;
    private final PasswordEncoder passwordEncoder;

    public PaginaResponse<UsuarioResponse> listar(String nome, TipoUsuario tipo, Long setorId, Pageable pageable) {
        pageable = Paginacao.validar(pageable, Set.of("id", "nome", "email", "matricula", "tipo", "setor.id", "setor.nome"));
        return PaginaResponse.de(usuarioRepository.filtrar(nome.strip(), tipo, setorId, pageable)
                .map(usuarioMapper::toResponse));
    }

    public UsuarioResponse buscar(Long id) {
        return usuarioMapper.toResponse(buscarEntidade(id));
    }

    public Usuario buscarEntidade(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", id));
    }

    /** Cadastro feito pelo ADMIN (por exemplo, um técnico vinculado a um setor). */
    @Transactional
    public UsuarioResponse criar(UsuarioRequest dados) {
        String email = normalizarEmail(dados.email());
        validarEmailUnico(email, 0L);
        Usuario usuario = usuarioMapper.toEntity(dados);
        usuario.setEmail(email);
        usuario.setSenha(passwordEncoder.encode(dados.senha()));
        usuario.setSetor(resolverSetor(dados.tipo(), dados.setorId()));
        return usuarioMapper.toResponse(usuarioRepository.save(usuario));
    }

    /** Cadastro público (POST /auth/registrar): sempre cria um SOLICITANTE. */
    @Transactional
    public UsuarioResponse registrarSolicitante(RegistroRequest dados) {
        String email = normalizarEmail(dados.email());
        validarEmailUnico(email, 0L);
        Usuario usuario = usuarioMapper.fromRegistro(dados);
        usuario.setEmail(email);
        usuario.setTipo(TipoUsuario.SOLICITANTE);
        usuario.setSenha(passwordEncoder.encode(dados.senha()));
        return usuarioMapper.toResponse(usuarioRepository.save(usuario));
    }

    /** Atualização parcial: só muda o que veio preenchido no corpo. */
    @Transactional
    public UsuarioResponse atualizar(Long id, UsuarioAtualizacaoRequest dados) {
        Usuario usuario = buscarEntidade(id);
        TipoUsuario novoTipo = dados.tipo() != null ? dados.tipo() : usuario.getTipo();
        Long setorAtual = usuario.getSetor() == null ? null : usuario.getSetor().getId();
        Long novoSetor = dados.setorId() != null ? dados.setorId()
                : (novoTipo == TipoUsuario.TECNICO ? setorAtual : null);

        if (novoTipo != usuario.getTipo()
                && (chamadoRepository.existsBySolicitanteId(id) || chamadoRepository.existsByTecnicoId(id))) {
            throw new RegraNegocioException("Um usuário com chamados vinculados não pode mudar de tipo.");
        }
        if (!Objects.equals(setorAtual, novoSetor) && chamadoRepository.existsByTecnicoId(id)) {
            throw new RegraNegocioException("Um técnico com chamados atribuídos não pode mudar de setor.");
        }
        String email = dados.email() == null ? null : normalizarEmail(dados.email());
        if (email != null) {
            validarEmailUnico(email, id);
        }
        Setor setor = resolverSetor(novoTipo, novoSetor);

        usuarioMapper.atualizar(dados, usuario); // MapStruct copia apenas os campos não nulos
        if (email != null) {
            usuario.setEmail(email);
        }
        if (dados.senha() != null) {
            usuario.setSenha(passwordEncoder.encode(dados.senha()));
        }
        usuario.setSetor(setor);
        return usuarioMapper.toResponse(usuario);
    }

    @Transactional
    public UsuarioResponse alterarAtivo(Long id, boolean ativo, Usuario logado) {
        if (!ativo && id.equals(logado.getId())) {
            throw new RegraNegocioException("Você não pode desativar o próprio usuário.");
        }
        Usuario usuario = buscarEntidade(id);
        usuario.setAtivo(ativo);
        return usuarioMapper.toResponse(usuario);
    }

    public UsuarioResponse dadosDoUsuarioLogado(Usuario logado) {
        return buscar(logado.getId());
    }

    private Setor resolverSetor(TipoUsuario tipo, Long setorId) {
        if (tipo == TipoUsuario.TECNICO) {
            if (setorId == null) {
                throw new RegraNegocioException("Todo técnico deve pertencer a um setor.");
            }
            return setorService.buscarEntidade(setorId);
        }
        if (setorId != null) {
            throw new RegraNegocioException("Apenas técnicos podem ter um setor vinculado.");
        }
        return null;
    }

    private String normalizarEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private void validarEmailUnico(String email, Long idAtual) {
        if (usuarioRepository.existsByEmailIgnoreCaseAndIdNot(email, idAtual)) {
            throw new RegraNegocioException("Já existe um usuário com esse email.");
        }
    }
}
