package br.edu.ifrn.chamados.service;

import br.edu.ifrn.chamados.dto.*;
import br.edu.ifrn.chamados.exception.DadosInvalidosException;
import br.edu.ifrn.chamados.exception.RecursoNaoEncontradoException;
import br.edu.ifrn.chamados.exception.RegraNegocioException;
import br.edu.ifrn.chamados.mapper.ChamadoMapper;
import br.edu.ifrn.chamados.mapper.InteracaoMapper;
import br.edu.ifrn.chamados.model.*;
import br.edu.ifrn.chamados.repository.ChamadoRepository;
import br.edu.ifrn.chamados.repository.InteracaoRepository;
import br.edu.ifrn.chamados.security.AcessoNegadoException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;

/**
 * Regras de negócio dos chamados. Em toda ação, "logado" é o usuário do token JWT
 * (vem do @AuthenticationPrincipal no controller), nunca um id enviado pelo cliente.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChamadoService {

    private static final ZoneId FUSO_CAMPUS = ZoneId.of("America/Sao_Paulo");
    private static final Set<String> CAMPOS_ORDENACAO = Set.of("id", "titulo", "local", "prioridade",
            "status", "dataAbertura", "dataFechamento", "categoria.id", "solicitante.id", "tecnico.id");

    private final ChamadoRepository chamadoRepository;
    private final InteracaoRepository interacaoRepository;
    private final UsuarioService usuarioService;
    private final CategoriaService categoriaService;
    private final ChamadoMapper chamadoMapper;
    private final InteracaoMapper interacaoMapper;

    @Transactional
    public ChamadoResponse abrir(AbrirChamadoRequest dados, Usuario logado) {
        Usuario solicitante = usuarioService.buscarEntidade(logado.getId());
        if (solicitante.getTipo() != TipoUsuario.SOLICITANTE) {
            throw new AcessoNegadoException("Apenas solicitantes podem abrir chamados.");
        }
        Categoria categoria = categoriaService.buscarEntidade(dados.categoriaId());
        Chamado chamado = chamadoMapper.toEntity(dados);
        if (chamado.getPrioridade() == null) {
            chamado.setPrioridade(Prioridade.MEDIA);
        }
        chamado.setStatus(StatusChamado.ABERTO);
        chamado.setDataAbertura(OffsetDateTime.now(ZoneOffset.UTC));
        chamado.setSolicitante(solicitante);
        chamado.setCategoria(categoria);
        return chamadoMapper.toResponse(chamadoRepository.save(chamado));
    }

    /**
     * ADMIN vê todos os chamados. SOLICITANTE vê só os próprios. TECNICO vê só os do seu setor.
     * O filtro do perfil substitui o que vier na URL, então ninguém "escapa" mudando o parâmetro.
     */
    public PaginaResponse<ChamadoResumoResponse> listar(StatusChamado status, Prioridade prioridade,
            Long setorId, Long categoriaId, Long solicitanteId, Long tecnicoId,
            LocalDate dataInicio, LocalDate dataFim, Pageable pageable, Usuario logado) {
        Usuario usuario = usuarioService.buscarEntidade(logado.getId());
        switch (usuario.getTipo()) {
            case SOLICITANTE -> solicitanteId = usuario.getId();
            case TECNICO -> setorId = usuario.getSetor().getId();
            case ADMIN -> { }
        }
        pageable = Paginacao.validar(pageable, CAMPOS_ORDENACAO);
        if (dataInicio != null && dataFim != null && dataInicio.isAfter(dataFim)) {
            throw new DadosInvalidosException("dataInicio deve ser anterior ou igual a dataFim.");
        }
        OffsetDateTime inicio = dataInicio == null ? null : dataInicio.atStartOfDay(FUSO_CAMPUS).toOffsetDateTime();
        // O limite exclusivo inclui todo o último dia, sem depender da precisão do banco.
        OffsetDateTime fim = dataFim == null ? OffsetDateTime.now(ZoneOffset.UTC)
                : dataFim.plusDays(1).atStartOfDay(FUSO_CAMPUS).toOffsetDateTime();
        return PaginaResponse.de(chamadoRepository.filtrar(status, prioridade, setorId, categoriaId,
                solicitanteId, tecnicoId, inicio, fim, dataFim == null, pageable).map(chamadoMapper::toResumo));
    }

    public ChamadoResponse buscar(Long id, Usuario logado) {
        Chamado chamado = chamadoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Chamado", id));
        verificarPodeVisualizar(chamado, usuarioService.buscarEntidade(logado.getId()));
        return chamadoMapper.toResponse(chamado);
    }

    public PaginaResponse<ChamadoResumoResponse> listarPorUsuario(Long usuarioId, StatusChamado status, Pageable pageable) {
        Usuario usuario = usuarioService.buscarEntidade(usuarioId);
        pageable = Paginacao.validar(pageable, CAMPOS_ORDENACAO);
        Page<Chamado> pagina;
        if (usuario.getTipo() == TipoUsuario.TECNICO) {
            pagina = status == null ? chamadoRepository.findByTecnicoId(usuarioId, pageable)
                    : chamadoRepository.findByTecnicoIdAndStatus(usuarioId, status, pageable);
        } else {
            pagina = status == null ? chamadoRepository.findBySolicitanteId(usuarioId, pageable)
                    : chamadoRepository.findBySolicitanteIdAndStatus(usuarioId, status, pageable);
        }
        return PaginaResponse.de(pagina.map(chamadoMapper::toResumo));
    }

    /** Regra: o técnico só assume chamado ABERTO de uma categoria do seu setor. */
    @Transactional
    public ChamadoResponse assumir(Long id, Usuario logado) {
        Chamado chamado = buscarParaAtualizar(id);
        Usuario tecnico = usuarioService.buscarEntidade(logado.getId());
        if (!ehDoSetorDoChamado(tecnico, chamado)) {
            throw new AcessoNegadoException("Você só pode assumir chamados do seu setor.");
        }
        exigirStatus(chamado, StatusChamado.ABERTO);
        chamado.setTecnico(tecnico);
        chamado.setStatus(StatusChamado.EM_ATENDIMENTO);
        return chamadoMapper.toResponse(chamado);
    }

    /** Regra: só o técnico atribuído encerra, e a solução é obrigatória. */
    @Transactional
    public ChamadoResponse resolver(Long id, ResolverChamadoRequest dados, Usuario logado) {
        Chamado chamado = buscarParaAtualizar(id);
        Usuario tecnico = usuarioService.buscarEntidade(logado.getId());
        if (!ehDoSetorDoChamado(tecnico, chamado)) {
            throw new AcessoNegadoException("Você só pode encerrar chamados do seu setor.");
        }
        exigirStatus(chamado, StatusChamado.EM_ATENDIMENTO);
        if (!chamado.getTecnico().getId().equals(tecnico.getId())) {
            throw new AcessoNegadoException("Somente o técnico atribuído pode encerrar o chamado.");
        }
        chamado.setSolucao(dados.solucao().strip());
        chamado.setStatus(StatusChamado.RESOLVIDO);
        chamado.setDataFechamento(OffsetDateTime.now(ZoneOffset.UTC));
        return chamadoMapper.toResponse(chamado);
    }

    /** Regra: só o próprio solicitante cancela, e apenas enquanto o chamado está ABERTO. */
    @Transactional
    public ChamadoResponse cancelar(Long id, Usuario logado) {
        Chamado chamado = buscarParaAtualizar(id);
        if (!chamado.getSolicitante().getId().equals(logado.getId())) {
            throw new AcessoNegadoException("Somente o próprio solicitante pode cancelar o chamado.");
        }
        exigirStatus(chamado, StatusChamado.ABERTO);
        chamado.setStatus(StatusChamado.CANCELADO);
        chamado.setDataFechamento(OffsetDateTime.now(ZoneOffset.UTC));
        return chamadoMapper.toResponse(chamado);
    }

    /** Regra: só o solicitante dono e o técnico atribuído registram interações. */
    @Transactional
    public InteracaoResponse interagir(Long id, InteracaoRequest dados, Usuario logado) {
        Chamado chamado = buscarParaAtualizar(id);
        Usuario autor = usuarioService.buscarEntidade(logado.getId());
        boolean ehSolicitante = chamado.getSolicitante().getId().equals(autor.getId());
        boolean ehTecnico = chamado.getTecnico() != null && chamado.getTecnico().getId().equals(autor.getId());
        if (!ehSolicitante && !ehTecnico) {
            throw new AcessoNegadoException("Apenas o solicitante e o técnico atribuído podem registrar interações.");
        }
        if (chamado.getStatus() == StatusChamado.RESOLVIDO || chamado.getStatus() == StatusChamado.CANCELADO) {
            throw new RegraNegocioException("Chamados encerrados não aceitam novas interações.");
        }
        Interacao interacao = interacaoMapper.toEntity(dados);
        interacao.setTexto(dados.texto().strip());
        interacao.setChamado(chamado);
        interacao.setAutor(autor);
        interacao.setDataHora(OffsetDateTime.now(ZoneOffset.UTC));
        return interacaoMapper.toResponse(interacaoRepository.save(interacao));
    }

    private void verificarPodeVisualizar(Chamado chamado, Usuario usuario) {
        boolean pode = switch (usuario.getTipo()) {
            case ADMIN -> true;
            case SOLICITANTE -> chamado.getSolicitante().getId().equals(usuario.getId());
            case TECNICO -> ehDoSetorDoChamado(usuario, chamado);
        };
        if (!pode) {
            throw new AcessoNegadoException("Você não tem permissão para ver este chamado.");
        }
    }

    // O setor do chamado é o setor da sua categoria.
    private boolean ehDoSetorDoChamado(Usuario usuario, Chamado chamado) {
        return usuario.getTipo() == TipoUsuario.TECNICO
                && usuario.getSetor() != null
                && usuario.getSetor().getId().equals(chamado.getCategoria().getSetor().getId());
    }

    private Chamado buscarParaAtualizar(Long id) {
        return chamadoRepository.buscarParaAtualizar(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Chamado", id));
    }

    private void exigirStatus(Chamado chamado, StatusChamado esperado) {
        if (chamado.getStatus() != esperado) {
            throw new RegraNegocioException("Esta ação exige um chamado " + esperado
                    + ". O status atual é " + chamado.getStatus() + ".");
        }
    }
}
