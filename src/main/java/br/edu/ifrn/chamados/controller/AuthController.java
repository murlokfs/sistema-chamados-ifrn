package br.edu.ifrn.chamados.controller;

import br.edu.ifrn.chamados.dto.LoginRequest;
import br.edu.ifrn.chamados.dto.LoginResponse;
import br.edu.ifrn.chamados.dto.RegistroRequest;
import br.edu.ifrn.chamados.dto.UsuarioResponse;
import br.edu.ifrn.chamados.model.Usuario;
import br.edu.ifrn.chamados.service.AuthService;
import br.edu.ifrn.chamados.service.UsuarioService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UsuarioService usuarioService;

    // Público: recebe email e senha, devolve o token JWT.
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest dados) {
        return authService.login(dados);
    }

    // Público: cria sempre um SOLICITANTE.
    @PostMapping("/registrar")
    public ResponseEntity<UsuarioResponse> registrar(@Valid @RequestBody RegistroRequest dados) {
        return ResponseEntity.status(HttpStatus.CREATED).body(usuarioService.registrarSolicitante(dados));
    }

    // Exige token: mostra quem está logado.
    @GetMapping("/me")
    public UsuarioResponse eu(@AuthenticationPrincipal Usuario usuario) {
        return usuarioService.dadosDoUsuarioLogado(usuario);
    }
}
