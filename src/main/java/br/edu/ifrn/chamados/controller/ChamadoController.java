package br.edu.ifrn.chamados.controller;

import br.edu.ifrn.chamados.dto.*;
import br.edu.ifrn.chamados.model.Prioridade;
import br.edu.ifrn.chamados.model.StatusChamado;
import br.edu.ifrn.chamados.model.Usuario;
import br.edu.ifrn.chamados.service.ChamadoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;

/**
 * @AuthenticationPrincipal injeta o usuário que o JwtAuthenticationFilter colocou no SecurityContext.
 * @PreAuthorize é a segurança em nível de método: confere o perfil antes de executar o método.
 */
@RestController
@RequestMapping("/chamados")
@RequiredArgsConstructor
public class ChamadoController {

    private final ChamadoService chamadoService;

    @PostMapping
    @PreAuthorize("hasRole('SOLICITANTE')")
    public ResponseEntity<ChamadoResponse> abrir(@Valid @RequestBody AbrirChamadoRequest dados,
                                                 @AuthenticationPrincipal Usuario usuario) {
        ChamadoResponse chamado = chamadoService.abrir(dados, usuario);
        return ResponseEntity.created(URI.create("/chamados/" + chamado.id())).body(chamado);
    }

    @GetMapping
    public PaginaResponse<ChamadoResumoResponse> listar(
            @RequestParam(required = false) StatusChamado status,
            @RequestParam(required = false) Prioridade prioridade,
            @RequestParam(required = false) Long setorId,
            @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) Long solicitanteId,
            @RequestParam(required = false) Long tecnicoId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
            Pageable pageable,
            @AuthenticationPrincipal Usuario usuario) {
        return chamadoService.listar(status, prioridade, setorId, categoriaId, solicitanteId,
                tecnicoId, dataInicio, dataFim, pageable, usuario);
    }

    @GetMapping("/{id}")
    public ChamadoResponse buscar(@PathVariable Long id, @AuthenticationPrincipal Usuario usuario) {
        return chamadoService.buscar(id, usuario);
    }

    @PatchMapping("/{id}/assumir")
    @PreAuthorize("hasRole('TECNICO')")
    public ChamadoResponse assumir(@PathVariable Long id, @AuthenticationPrincipal Usuario usuario) {
        return chamadoService.assumir(id, usuario);
    }

    @PatchMapping("/{id}/resolver")
    @PreAuthorize("hasRole('TECNICO')")
    public ChamadoResponse resolver(@PathVariable Long id, @Valid @RequestBody ResolverChamadoRequest dados,
                                    @AuthenticationPrincipal Usuario usuario) {
        return chamadoService.resolver(id, dados, usuario);
    }

    @PatchMapping("/{id}/cancelar")
    @PreAuthorize("hasRole('SOLICITANTE')")
    public ChamadoResponse cancelar(@PathVariable Long id, @AuthenticationPrincipal Usuario usuario) {
        return chamadoService.cancelar(id, usuario);
    }

    @PostMapping("/{id}/interacoes")
    @PreAuthorize("hasAnyRole('SOLICITANTE', 'TECNICO')")
    public ResponseEntity<InteracaoResponse> interagir(@PathVariable Long id, @Valid @RequestBody InteracaoRequest dados,
                                                       @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.status(201).body(chamadoService.interagir(id, dados, usuario));
    }
}
