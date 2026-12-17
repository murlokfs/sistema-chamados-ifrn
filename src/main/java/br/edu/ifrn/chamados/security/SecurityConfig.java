package br.edu.ifrn.chamados.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity // habilita o @PreAuthorize nos controllers
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filtros(HttpSecurity http, TokenService tokenService,
                                       UserDetailsService userDetailsService,
                                       RespostaErroSeguranca respostaErro) throws Exception {
        http
                // API REST com token: não usa cookie de sessão, então não há CSRF para proteger.
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                // Stateless: o servidor não guarda sessão; cada requisição traz o próprio token.
                .sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Regras por URL, avaliadas de cima para baixo (a primeira que casar vale).
                .authorizeHttpRequests(regras -> regras
                        .requestMatchers(HttpMethod.POST, "/auth/login", "/auth/registrar").permitAll()
                        .requestMatchers("/actuator/health", "/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/setores/**", "/categorias/**").authenticated()
                        .requestMatchers("/setores/**", "/categorias/**", "/usuarios/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/chamados").hasRole("SOLICITANTE")
                        .anyRequest().authenticated())
                .exceptionHandling(erros -> erros
                        .authenticationEntryPoint(respostaErro)   // 401
                        .accessDeniedHandler(respostaErro))       // 403
                // Nosso filtro roda antes do filtro padrão de login do Spring.
                .addFilterBefore(new JwtAuthenticationFilter(tokenService, userDetailsService),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // Usado no login: confere email e senha com o UserDetailsService e o PasswordEncoder acima.
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuracao) throws Exception {
        return configuracao.getAuthenticationManager();
    }
}
