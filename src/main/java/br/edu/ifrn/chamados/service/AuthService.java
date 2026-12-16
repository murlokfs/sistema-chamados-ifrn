package br.edu.ifrn.chamados.service;

import br.edu.ifrn.chamados.dto.LoginRequest;
import br.edu.ifrn.chamados.dto.LoginResponse;
import br.edu.ifrn.chamados.model.Usuario;
import br.edu.ifrn.chamados.security.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final TokenService tokenService;

    /**
     * O AuthenticationManager busca o usuário pelo email (UsuarioDetailsService) e compara a senha
     * com o hash BCrypt. Se estiver errada, lança BadCredentialsException (vira 401 no TratadorDeExcecoes).
     */
    public LoginResponse login(LoginRequest dados) {
        Authentication autenticacao = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(dados.email().strip().toLowerCase(Locale.ROOT), dados.senha()));
        Usuario usuario = (Usuario) autenticacao.getPrincipal();
        return tokenService.gerar(usuario);
    }
}
