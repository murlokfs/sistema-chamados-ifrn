package br.edu.ifrn.chamados.security;

import br.edu.ifrn.chamados.dto.LoginResponse;
import br.edu.ifrn.chamados.model.Usuario;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * Emite e valida os tokens JWT. O token é assinado com HMAC-SHA256 usando a chave
 * da variável de ambiente JWT_SECRET; quem não conhece a chave não consegue forjar um token.
 */
@Service
public class TokenService {

    private static final String EMISSOR = "sistema-chamados-ifrn";

    private final SecretKey chave;
    private final Duration validade;

    public TokenService(@Value("${jwt.secret}") String segredo,
                        @Value("${jwt.expiracao-minutos}") long minutos) {
        byte[] bytes = segredo.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET deve ter pelo menos 32 caracteres.");
        }
        this.chave = Keys.hmacShaKeyFor(bytes);
        this.validade = Duration.ofMinutes(minutos);
    }

    public LoginResponse gerar(Usuario usuario) {
        Instant agora = Instant.now();
        Instant expiraEm = agora.plus(validade);
        String token = Jwts.builder()
                .issuer(EMISSOR)
                .subject(usuario.getEmail())                 // quem é o usuário
                .claim("perfil", usuario.getTipo().name())   // qual é o perfil
                .issuedAt(Date.from(agora))
                .expiration(Date.from(expiraEm))             // até quando vale
                .signWith(chave, Jwts.SIG.HS256)  // HMAC-SHA256 fixo, independente do tamanho da chave
                .compact();
        return new LoginResponse(token, "Bearer", expiraEm, usuario.getTipo());
    }

    /**
     * Confere assinatura, emissor e expiração. Se algo estiver errado, o jjwt lança JwtException.
     * @return o email (subject) do dono do token
     */
    public String validarERetornarEmail(String token) throws JwtException {
        return Jwts.parser()
                .verifyWith(chave)
                .requireIssuer(EMISSOR)
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }
}
