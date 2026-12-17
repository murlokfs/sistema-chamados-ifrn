package br.edu.ifrn.chamados.security;

import org.springframework.security.access.AccessDeniedException;

// Lançada pelos services quando o usuário logado não é dono do recurso -> 403.
public class AcessoNegadoException extends AccessDeniedException {

    public AcessoNegadoException(String mensagem) {
        super(mensagem);
    }
}
