package br.edu.ifrn.chamados.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Os erros de segurança acontecem no filtro, antes de chegar ao controller, então o
 * @RestControllerAdvice não os veria sozinho. Aqui repassamos a exceção para ele,
 * e assim 401 e 403 saem no mesmo JSON padronizado dos outros erros.
 */
@Component
public class RespostaErroSeguranca implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final HandlerExceptionResolver resolver;

    public RespostaErroSeguranca(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        this.resolver = resolver;
    }

    // Sem token ou token inválido -> 401
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException excecao) {
        resolver.resolveException(request, response, null, excecao);
    }

    // Autenticado, mas sem o perfil exigido -> 403
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException excecao) {
        resolver.resolveException(request, response, null, excecao);
    }
}
