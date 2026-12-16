package br.edu.ifrn.chamados.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Roda uma vez em cada requisição, antes dos controllers.
 * 1. Lê o cabeçalho "Authorization: Bearer <token>".
 * 2. Valida o token e extrai o email (subject).
 * 3. Carrega o usuário do banco e o coloca no SecurityContext.
 * Sem token válido, o contexto fica vazio e o Spring Security responde 401 nas rotas protegidas.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ATRIBUTO_MOTIVO = "motivoFalhaAutenticacao";
    private static final String PREFIXO = "Bearer ";

    private final TokenService tokenService;
    private final UserDetailsService userDetailsService;

    public JwtAuthenticationFilter(TokenService tokenService, UserDetailsService userDetailsService) {
        this.tokenService = tokenService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String cabecalho = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (cabecalho != null && cabecalho.startsWith(PREFIXO)) {
            String token = cabecalho.substring(PREFIXO.length()).strip();
            try {
                String email = tokenService.validarERetornarEmail(token);
                UserDetails usuario = userDetailsService.loadUserByUsername(email);
                if (usuario.isEnabled()) {
                    var autenticacao = new UsernamePasswordAuthenticationToken(
                            usuario, null, usuario.getAuthorities());
                    autenticacao.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContext contexto = SecurityContextHolder.createEmptyContext();
                    contexto.setAuthentication(autenticacao);
                    SecurityContextHolder.setContext(contexto);
                } else {
                    request.setAttribute(ATRIBUTO_MOTIVO, "Usuário desativado.");
                }
            } catch (JwtException | IllegalArgumentException | UsernameNotFoundException e) {
                request.setAttribute(ATRIBUTO_MOTIVO, "Token inválido ou expirado.");
            }
        }
        chain.doFilter(request, response);
    }
}
