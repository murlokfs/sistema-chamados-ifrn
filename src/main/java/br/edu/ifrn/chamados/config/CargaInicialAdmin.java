package br.edu.ifrn.chamados.config;

import br.edu.ifrn.chamados.model.TipoUsuario;
import br.edu.ifrn.chamados.model.Usuario;
import br.edu.ifrn.chamados.repository.UsuarioRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Seed do ADMIN: roda uma vez quando a aplicação termina de subir (CommandLineRunner).
 * Email e senha vêm das variáveis ADMIN_EMAIL e ADMIN_SENHA do docker-compose.yml.
 */
@Slf4j
@Component
public class CargaInicialAdmin implements CommandLineRunner {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final String nome;
    private final String email;
    private final String senha;

    public CargaInicialAdmin(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder,
                             @Value("${admin.nome}") String nome,
                             @Value("${admin.email}") String email,
                             @Value("${admin.senha}") String senha) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.nome = nome;
        this.email = email.strip().toLowerCase(Locale.ROOT);
        this.senha = senha;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (email.isBlank() || senha.isBlank()) {
            log.warn("ADMIN_EMAIL/ADMIN_SENHA não definidos: nenhum administrador foi criado.");
            return;
        }
        if (usuarioRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        Usuario admin = new Usuario();
        admin.setNome(nome);
        admin.setEmail(email);
        admin.setSenha(passwordEncoder.encode(senha));
        admin.setMatricula("ADMIN");
        admin.setTipo(TipoUsuario.ADMIN);
        usuarioRepository.save(admin);
        log.info("Usuário ADMIN {} criado.", email);
    }
}
