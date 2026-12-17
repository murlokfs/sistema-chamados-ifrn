package br.edu.ifrn.chamados;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

import javax.sql.DataSource;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "jwt.secret=chave-usada-somente-nos-testes-automatizados-123",
        "jwt.expiracao-minutos=30",
        "admin.email=admin@ifrn.edu.br",
        "admin.senha=senha123"
})
@AutoConfigureMockMvc
class ChamadosApiTest {

    // Sem TEST_DB_URL, o Testcontainers sobe um PostgreSQL descartável no Docker.
    // Com TEST_DB_URL (e TEST_DB_USERNAME/TEST_DB_PASSWORD), os testes usam esse banco.
    private static final String URL_EXTERNA = System.getenv("TEST_DB_URL");
    private static final PostgreSQLContainer POSTGRES =
            URL_EXTERNA == null ? new PostgreSQLContainer("postgres:17-alpine") : null;

    static {
        if (POSTGRES != null) {
            POSTGRES.start();
        }
    }

    @DynamicPropertySource
    static void bancoDeTeste(DynamicPropertyRegistry registry) {
        if (POSTGRES != null) {
            registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
            registry.add("spring.datasource.username", POSTGRES::getUsername);
            registry.add("spring.datasource.password", POSTGRES::getPassword);
        } else {
            registry.add("spring.datasource.url", () -> URL_EXTERNA);
            registry.add("spring.datasource.username", () -> System.getenv("TEST_DB_USERNAME"));
            registry.add("spring.datasource.password", () -> System.getenv("TEST_DB_PASSWORD"));
        }
    }

    // Usuários de dados-teste.sql (senha de todos: senha123)
    private static final String ANA = "ana.beatriz@escolar.ifrn.edu.br";       // id 1, solicitante
    private static final String LUCAS = "lucas.ferreira@escolar.ifrn.edu.br";  // id 2, solicitante
    private static final String MARCOS = "marcos.silva@ifrn.edu.br";           // id 3, técnico COTIC (setor 1)
    private static final String JULIANA = "juliana.costa@ifrn.edu.br";         // id 4, técnica MANUT (setor 2)
    private static final String ADMIN = "admin@ifrn.edu.br";                   // id 5, admin
    private static final String SENHA_HASH = "$2a$10$XnBedx9brQh5m6yA1OUjnOwoIyJRPcsrCsRTP.0T4jW1/FfcJYwGS";

    private static final Map<String, String> TOKENS = new ConcurrentHashMap<>();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void prepararDados() {
        jdbc.execute("TRUNCATE interacoes, chamados, usuarios, categorias, setores RESTART IDENTITY CASCADE");
        new ResourceDatabasePopulator(new ClassPathResource("dados-teste.sql")).execute(dataSource);
    }

    // ---------- Autenticação (JWT) ----------

    @Test
    void loginDevolveTokenJwt() throws Exception {
        postJson("/auth/login", "{\"email\":\"" + ANA + "\",\"senha\":\"senha123\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.perfil").value("SOLICITANTE"))
                .andExpect(jsonPath("$.expiraEm").isNotEmpty());
    }

    @Test
    void loginComSenhaErradaRetorna401() throws Exception {
        postJson("/auth/login", "{\"email\":\"" + ANA + "\",\"senha\":\"errada\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.mensagem").value("Email ou senha inválidos."));
        postJson("/auth/login", "{\"email\":\"ninguem@ifrn.edu.br\",\"senha\":\"senha123\"}")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void semTokenOuComTokenInvalidoRetorna401ComJson() throws Exception {
        mvc.perform(get("/chamados"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.caminho").value("/chamados"));
        mvc.perform(get("/chamados").header(HttpHeaders.AUTHORIZATION, "Bearer token.falso.123"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Token inválido ou expirado."));
    }

    @Test
    void registrarCriaSempreSolicitanteSemExporSenha() throws Exception {
        postJson("/auth/registrar", """
                {"nome":"Novo Aluno","email":"Novo@Escolar.ifrn.edu.br","senha":"minhasenha","matricula":"20269000"}
                """).andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("SOLICITANTE"))
                .andExpect(jsonPath("$.email").value("novo@escolar.ifrn.edu.br"))
                .andExpect(jsonPath("$.senha").doesNotExist());
        postJson("/auth/login", "{\"email\":\"novo@escolar.ifrn.edu.br\",\"senha\":\"minhasenha\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.perfil").value("SOLICITANTE"));
        // O cliente não pode escolher o perfil no registro.
        postJson("/auth/registrar", """
                {"nome":"Esperto","email":"esperto@ifrn.edu.br","senha":"minhasenha","matricula":"1","tipo":"ADMIN"}
                """).andExpect(status().isBadRequest());
        postJson("/auth/registrar", """
                {"nome":"Repetido","email":"ana.beatriz@escolar.ifrn.edu.br","senha":"minhasenha","matricula":"1"}
                """).andExpect(status().isConflict());
        String senhaGravada = jdbc.queryForObject(
                "SELECT senha FROM usuarios WHERE email = 'novo@escolar.ifrn.edu.br'", String.class);
        assertThat(senhaGravada).startsWith("$2a$").isNotEqualTo("minhasenha");
    }

    @Test
    void meMostraUsuarioDoToken() throws Exception {
        mvc.perform(como(MARCOS, get("/auth/me")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.tipo").value("TECNICO"))
                .andExpect(jsonPath("$.setorNome").isNotEmpty())
                .andExpect(jsonPath("$.senha").doesNotExist());
    }

    @Test
    void usuarioDesativadoNaoLogaNemUsaTokenAntigo() throws Exception {
        String tokenAntigo = token(LUCAS);
        mvc.perform(como(ADMIN, patch("/usuarios/2/desativar")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ativo").value(false));
        postJson("/auth/login", "{\"email\":\"" + LUCAS + "\",\"senha\":\"senha123\"}")
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/chamados").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAntigo))
                .andExpect(status().isUnauthorized());
        mvc.perform(como(ADMIN, patch("/usuarios/5/desativar"))).andExpect(status().isConflict());
        mvc.perform(como(ADMIN, patch("/usuarios/2/ativar"))).andExpect(jsonPath("$.ativo").value(true));
    }

    // ---------- Autorização por perfil (403) ----------

    @Test
    void perfilSemPermissaoRetorna403ComJson() throws Exception {
        mvc.perform(como(ANA, post("/setores")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Teste\",\"sigla\":\"TST\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.caminho").value("/setores"));
        mvc.perform(como(MARCOS, get("/usuarios"))).andExpect(status().isForbidden());
        enviarChamado(MARCOS, 1, null).andExpect(status().isForbidden());
        enviarChamado(ADMIN, 1, null).andExpect(status().isForbidden());
        assumir(abrir(ANA, 1, null), ANA).andExpect(status().isForbidden());
        // Todos os autenticados podem consultar setores e categorias.
        mvc.perform(como(ANA, get("/categorias"))).andExpect(status().isOk());
    }

    @Test
    void solicitanteSoVeOsProprioChamados() throws Exception {
        long id = abrir(ANA, 1, null);
        mvc.perform(como(ANA, get("/chamados/{id}", id))).andExpect(status().isOk());
        mvc.perform(como(LUCAS, get("/chamados/{id}", id)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").value("Você não tem permissão para ver este chamado."));
        mvc.perform(como(ADMIN, get("/chamados/{id}", id))).andExpect(status().isOk());
        mvc.perform(como(MARCOS, get("/chamados/{id}", id))).andExpect(status().isOk());
        mvc.perform(como(JULIANA, get("/chamados/{id}", id))).andExpect(status().isForbidden());
    }

    @Test
    void listagemDeChamadosRespeitaOPerfil() throws Exception {
        abrir(ANA, 1, null);   // COTIC
        abrir(LUCAS, 3, null); // MANUT
        // Mesmo pedindo os chamados do Lucas, a Ana só recebe os dela.
        mvc.perform(como(ANA, get("/chamados")).param("solicitanteId", "2"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].solicitanteId").value(1));
        mvc.perform(como(MARCOS, get("/chamados")))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].setorSigla").value("COTIC"));
        mvc.perform(como(JULIANA, get("/chamados")).param("setorId", "1"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].setorSigla").value("MANUT"));
        mvc.perform(como(ADMIN, get("/chamados"))).andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void senhaNuncaApareceNasRespostas() throws Exception {
        mvc.perform(como(ADMIN, get("/usuarios")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].senha").doesNotExist())
                .andExpect(jsonPath("$.content[0].password").doesNotExist());
    }

    // ---------- Fluxo do chamado ----------

    @Test
    void abreComValoresPadraoEDevolveLocation() throws Exception {
        enviarChamado(ANA, 1, null)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/chamados/1"))
                .andExpect(jsonPath("$.status").value("ABERTO"))
                .andExpect(jsonPath("$.prioridade").value("MEDIA"))
                .andExpect(jsonPath("$.dataAbertura").isNotEmpty())
                .andExpect(jsonPath("$.dataFechamento").isEmpty())
                .andExpect(jsonPath("$.solicitanteId").value(1))
                .andExpect(jsonPath("$.solicitanteNome").value("Ana Beatriz"))
                .andExpect(jsonPath("$.categoriaNome").value("Rede e internet"))
                .andExpect(jsonPath("$.setorSigla").value("COTIC"))
                .andExpect(jsonPath("$.tecnicoId").isEmpty());
    }

    @Test
    void percorreAtendimentoComHistorico() throws Exception {
        long id = abrir(ANA, 1, "ALTA");
        interagir(id, ANA, "O problema começou na primeira aula.").andExpect(status().isCreated());
        assumir(id, MARCOS).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EM_ATENDIMENTO"))
                .andExpect(jsonPath("$.tecnicoId").value(3))
                .andExpect(jsonPath("$.tecnicoNome").value("Marcos Silva"));
        interagir(id, MARCOS, "Estou verificando o ponto de acesso.").andExpect(status().isCreated())
                .andExpect(jsonPath("$.autorNome").value("Marcos Silva"));
        resolver(id, MARCOS, "Ponto de acesso reiniciado e conexão testada.").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVIDO"))
                .andExpect(jsonPath("$.dataFechamento").isNotEmpty())
                .andExpect(jsonPath("$.solucao").isNotEmpty())
                .andExpect(jsonPath("$.interacoes.length()").value(2));
        mvc.perform(como(ANA, get("/chamados/{id}", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.interacoes[0].autorId").value(1))
                .andExpect(jsonPath("$.interacoes[1].autorId").value(3));
    }

    @Test
    void tecnicoDeOutroSetorNaoPodeAssumirNemEncerrar() throws Exception {
        long id = abrir(ANA, 1, null);
        assumir(id, JULIANA).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").value("Você só pode assumir chamados do seu setor."));
        mvc.perform(como(ADMIN, get("/chamados/{id}", id))).andExpect(jsonPath("$.status").value("ABERTO"));
        assumir(id, MARCOS).andExpect(status().isOk());
        resolver(id, JULIANA, "Ajustado.").andExpect(status().isForbidden());
    }

    @Test
    void naoPermiteAssumirNovamenteNemResolverSemAssumir() throws Exception {
        long id = abrir(ANA, 1, null);
        resolver(id, MARCOS, "Ajustado.").andExpect(status().isConflict());
        assumir(id, MARCOS).andExpect(status().isOk());
        assumir(id, MARCOS).andExpect(status().isConflict());
    }

    @Test
    void somenteTecnicoAtribuidoPodeResolver() throws Exception {
        jdbc.update("INSERT INTO usuarios (nome, email, senha, matricula, tipo, setor_id) VALUES "
                + "('Pedro Lima', 'pedro.lima@ifrn.edu.br', ?, '999', 'TECNICO', 1)", SENHA_HASH);
        long id = abrir(ANA, 1, null);
        assumir(id, MARCOS).andExpect(status().isOk());
        resolver(id, "pedro.lima@ifrn.edu.br", "Ajustado.").andExpect(status().isForbidden());
    }

    @Test
    void solucaoEmBrancoRetorna400() throws Exception {
        long id = abrir(ANA, 1, null);
        assumir(id, MARCOS).andExpect(status().isOk());
        resolver(id, MARCOS, "   ").andExpect(status().isBadRequest());
    }

    @Test
    void somenteProprioSolicitantePodeCancelarEnquantoAberto() throws Exception {
        long id = abrir(ANA, 1, null);
        cancelar(id, LUCAS).andExpect(status().isForbidden());
        cancelar(id, ANA).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADO"))
                .andExpect(jsonPath("$.dataFechamento").isNotEmpty());
        long outro = abrir(ANA, 1, null);
        assumir(outro, MARCOS).andExpect(status().isOk());
        cancelar(outro, ANA).andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(strings = {"RESOLVIDO", "CANCELADO"})
    void encerradosRecusamTodasAsAcoes(String estado) throws Exception {
        long id = abrir(ANA, 1, null);
        if (estado.equals("RESOLVIDO")) {
            assumir(id, MARCOS).andExpect(status().isOk());
            resolver(id, MARCOS, "Conexão restabelecida.").andExpect(status().isOk());
        } else {
            cancelar(id, ANA).andExpect(status().isOk());
        }
        assumir(id, MARCOS).andExpect(status().isConflict());
        resolver(id, MARCOS, "Ajustado.").andExpect(status().isConflict());
        cancelar(id, ANA).andExpect(status().isConflict());
        interagir(id, ANA, "Mais detalhes.").andExpect(status().isConflict());
    }

    @Test
    void interacaoExigeParticipacaoNoChamado() throws Exception {
        long id = abrir(ANA, 1, null);
        interagir(id, LUCAS, "Teste").andExpect(status().isForbidden());
        interagir(id, MARCOS, "Teste").andExpect(status().isForbidden());
        interagir(id, ANA, "Detalhes").andExpect(status().isCreated());
    }

    @Test
    void apenasUmaRequisicaoConcorrenteConsegueAssumir() throws Exception {
        long id = abrir(ANA, 1, null);
        token(MARCOS);
        CountDownLatch inicio = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var primeira = executor.submit(() -> {
                inicio.await();
                return assumir(id, MARCOS).andReturn().getResponse().getStatus();
            });
            var segunda = executor.submit(() -> {
                inicio.await();
                return assumir(id, MARCOS).andReturn().getResponse().getStatus();
            });
            inicio.countDown();
            assertThat(new Integer[]{primeira.get(15, TimeUnit.SECONDS), segunda.get(15, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(200, 409);
        }
    }

    // ---------- Filtros e paginação ----------

    @Test
    void filtrosDeChamadosSaoCombinaveisEPaginados() throws Exception {
        long id = abrir(ANA, 1, "ALTA");
        abrir(LUCAS, 3, "BAIXA");
        assumir(id, MARCOS).andExpect(status().isOk());
        String hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo")).toString();
        mvc.perform(como(ADMIN, get("/chamados")).param("status", "EM_ATENDIMENTO")
                        .param("prioridade", "ALTA").param("setorId", "1").param("categoriaId", "1")
                        .param("solicitanteId", "1").param("tecnicoId", "3")
                        .param("dataInicio", hoje).param("dataFim", hoje)
                        .param("size", "1").param("sort", "dataAbertura,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(id))
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
        mvc.perform(como(ADMIN, get("/chamados"))).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(como(ADMIN, get("/chamados")).param("dataFim", "2000-01-01"))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(como(ADMIN, get("/chamados")).param("dataInicio", "2099-01-01"))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void periodoIncluiTodoUltimoDiaNoFusoDoCampus() throws Exception {
        long primeiro = abrir(ANA, 1, null);
        long segundo = abrir(ANA, 1, null);
        jdbc.update("UPDATE chamados SET data_abertura = '2026-10-30T23:59:59-03:00' WHERE id = ?", primeiro);
        jdbc.update("UPDATE chamados SET data_abertura = '2026-10-31T00:00:00-03:00' WHERE id = ?", segundo);
        mvc.perform(como(ADMIN, get("/chamados")).param("dataInicio", "2026-10-30").param("dataFim", "2026-10-30"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(primeiro));
    }

    @ParameterizedTest
    @CsvSource({
            "status,ABERTO,2", "status,EM_ATENDIMENTO,1", "status,RESOLVIDO,1",
            "prioridade,ALTA,2", "prioridade,MEDIA,1", "prioridade,BAIXA,1",
            "setorId,1,2", "setorId,2,2", "categoriaId,2,1", "categoriaId,4,1",
            "solicitanteId,1,2", "solicitanteId,2,2", "tecnicoId,3,1", "tecnicoId,4,1"
    })
    void cadaFiltroDeChamadoFuncionaSeparadamente(String campo, String valor, int quantidade) throws Exception {
        long primeiro = abrir(ANA, 1, "ALTA");
        abrir(LUCAS, 2, "BAIXA");
        long terceiro = abrir(LUCAS, 3, "MEDIA");
        abrir(ANA, 4, "ALTA");
        assumir(primeiro, MARCOS).andExpect(status().isOk());
        assumir(terceiro, JULIANA).andExpect(status().isOk());
        resolver(terceiro, JULIANA, "Iluminação corrigida.").andExpect(status().isOk());
        mvc.perform(como(ADMIN, get("/chamados")).param(campo, valor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(quantidade));
    }

    @Test
    void listaChamadosDeUmUsuario() throws Exception {
        long id = abrir(ANA, 1, null);
        abrir(LUCAS, 1, null);
        assumir(id, MARCOS).andExpect(status().isOk());
        mvc.perform(como(ADMIN, get("/usuarios/1/chamados"))).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(como(ADMIN, get("/usuarios/3/chamados")).param("status", "EM_ATENDIMENTO"))
                .andExpect(jsonPath("$.content[0].id").value(id));
        mvc.perform(como(ADMIN, get("/usuarios/3/chamados")).param("status", "ABERTO"))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(como(ADMIN, get("/usuarios/999/chamados"))).andExpect(status().isNotFound());
    }

    @Test
    void cadastrosAceitamFiltrosSemDiferenciarMaiusculas() throws Exception {
        mvc.perform(como(ANA, get("/setores")).param("nome", "tecnologia"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(como(ANA, get("/categorias")).param("nome", "REDE").param("setorId", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(como(ADMIN, get("/usuarios")).param("nome", "MARCOS").param("tipo", "TECNICO").param("setorId", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(como(ANA, get("/setores/1/categorias")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(como(ANA, get("/setores/999/categorias"))).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/setores", "/categorias", "/usuarios", "/chamados", "/setores/1/categorias", "/usuarios/1/chamados"})
    void todaListaTemTamanhoPadraoELimite(String rota) throws Exception {
        mvc.perform(como(ADMIN, get(rota))).andExpect(status().isOk()).andExpect(jsonPath("$.size").value(10));
        mvc.perform(como(ADMIN, get(rota)).param("size", "999"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.size").value(50));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/setores", "/categorias", "/usuarios", "/chamados", "/setores/1/categorias", "/usuarios/1/chamados"})
    void paginaAcimaDoLimiteRetorna400(String rota) throws Exception {
        mvc.perform(como(ADMIN, get(rota)).param("page", "2147483647").param("size", "50"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.caminho").value(rota));
    }

    @Test
    void paginaEOrdenacaoFuncionam() throws Exception {
        mvc.perform(como(ADMIN, get("/usuarios")).param("size", "2").param("page", "1").param("sort", "id,desc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.number").value(1))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.content[0].id").value(3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"setor.nome,asc", "setor.id,desc"})
    void ordenarPeloSetorNaoEscondeUsuariosSemSetor(String ordenacao) throws Exception {
        mvc.perform(como(ADMIN, get("/usuarios")).param("sort", ordenacao))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.content.length()").value(5));
    }

    @ParameterizedTest
    @ValueSource(strings = {"%", "_", "\\"})
    void filtroDeNomeProcuraCaracteresLiterais(String nome) throws Exception {
        for (String rota : new String[]{"/setores", "/categorias", "/usuarios", "/setores/1/categorias"}) {
            mvc.perform(como(ADMIN, get(rota)).param("nome", nome))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0));
        }
    }

    @Test
    void paginacaoLimitaQuantidadeRealDeRegistros() throws Exception {
        jdbc.update("""
                INSERT INTO chamados (titulo, descricao, local, prioridade, status, data_abertura, solicitante_id, categoria_id)
                SELECT 'Chamado ' || n, 'Problema de teste', 'Sala 1', 'MEDIA', 'ABERTO', CURRENT_TIMESTAMP, 1, 1
                FROM generate_series(1, 61) AS n
                """);
        mvc.perform(como(ADMIN, get("/chamados")).param("size", "100").param("sort", "id,asc"))
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.content.length()").value(50))
                .andExpect(jsonPath("$.totalElements").value(61))
                .andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(como(ADMIN, get("/chamados")).param("size", "50").param("page", "1").param("sort", "id,asc"))
                .andExpect(jsonPath("$.content.length()").value(11))
                .andExpect(jsonPath("$.content[0].id").value(51));
    }

    // ---------- Cadastros (ADMIN) ----------

    @Test
    void crudDosCadastros() throws Exception {
        long setor = id(postJson(ADMIN, "/setores", "{\"nome\":\"Biblioteca\",\"sigla\":\"bib\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.sigla").value("BIB")));
        mvc.perform(como(ADMIN, put("/setores/{id}", setor)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Biblioteca do campus\",\"sigla\":\"BIB\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nome").value("Biblioteca do campus"));
        long categoria = id(postJson(ADMIN, "/categorias", """
                {"nome":"Acervo","descricao":"Atendimento ao acervo","setorId":%d}
                """.formatted(setor)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.setorSigla").value("BIB")));
        mvc.perform(como(ADMIN, put("/categorias/{id}", categoria)).contentType(MediaType.APPLICATION_JSON).content("""
                {"nome":"Consulta ao acervo","descricao":"Suporte ao acervo","setorId":%d}
                """.formatted(setor))).andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Consulta ao acervo"));
        mvc.perform(como(ADMIN, delete("/setores/{id}", setor))).andExpect(status().isConflict());
        mvc.perform(como(ADMIN, delete("/categorias/{id}", categoria))).andExpect(status().isNoContent());
        mvc.perform(como(ADMIN, delete("/setores/{id}", setor))).andExpect(status().isNoContent());
        mvc.perform(como(ADMIN, get("/setores/{id}", setor))).andExpect(status().isNotFound());
    }

    @Test
    void adminCadastraTecnicoQueConsegueLogar() throws Exception {
        postJson(ADMIN, "/usuarios", """
                {"nome":"Nova Técnica","email":"nova.tecnica@ifrn.edu.br","senha":"tecnica123",
                 "matricula":"5555","tipo":"TECNICO","setorId":1}
                """).andExpect(status().isCreated())
                .andExpect(jsonPath("$.setorId").value(1))
                .andExpect(jsonPath("$.senha").doesNotExist());
        postJson("/auth/login", "{\"email\":\"nova.tecnica@ifrn.edu.br\",\"senha\":\"tecnica123\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.perfil").value("TECNICO"));
    }

    @Test
    void atualizacaoParcialDeUsuarioMantemCamposNaoEnviados() throws Exception {
        mvc.perform(como(ADMIN, patch("/usuarios/3")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Marcos S. Silva\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Marcos S. Silva"))
                .andExpect(jsonPath("$.email").value(MARCOS))
                .andExpect(jsonPath("$.tipo").value("TECNICO"))
                .andExpect(jsonPath("$.setorId").value(1));
        mvc.perform(como(ADMIN, put("/usuarios/2")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senha\":\"novaSenha1\"}"))
                .andExpect(status().isOk());
        postJson("/auth/login", "{\"email\":\"" + LUCAS + "\",\"senha\":\"novaSenha1\"}")
                .andExpect(status().isOk());
    }

    @Test
    void protegeEmailESiglaContraDuplicacao() throws Exception {
        postJson(ADMIN, "/usuarios", usuario("ANA.BEATRIZ@ESCOLAR.IFRN.EDU.BR", "SOLICITANTE", "null"))
                .andExpect(status().isConflict());
        postJson(ADMIN, "/setores", "{\"nome\":\"Outro setor\",\"sigla\":\"cotic\"}")
                .andExpect(status().isConflict());
        mvc.perform(como(ADMIN, put("/usuarios/2")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ana.beatriz@escolar.ifrn.edu.br\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void tecnicoDeveTerSetorESolicitanteNaoPodeTerSetor() throws Exception {
        postJson(ADMIN, "/usuarios", usuario("teste@ifrn.edu.br", "TECNICO", "null")).andExpect(status().isConflict());
        postJson(ADMIN, "/usuarios", usuario("teste@ifrn.edu.br", "SOLICITANTE", "1")).andExpect(status().isConflict());
    }

    @Test
    void naoExcluiSetorOuCategoriaComChamadosMesmoEncerrados() throws Exception {
        long id = abrir(ANA, 1, null);
        cancelar(id, ANA).andExpect(status().isOk());
        mvc.perform(como(ADMIN, delete("/categorias/1"))).andExpect(status().isConflict());
        mvc.perform(como(ADMIN, delete("/setores/1"))).andExpect(status().isConflict());
    }

    @Test
    void atualizacaoNaoPodeDesfazerVinculosDeAtendimento() throws Exception {
        long id = abrir(ANA, 1, null);
        assumir(id, MARCOS).andExpect(status().isOk());
        mvc.perform(como(ADMIN, put("/categorias/1")).contentType(MediaType.APPLICATION_JSON).content("""
                {"nome":"Rede","descricao":"Rede do campus","setorId":2}
                """)).andExpect(status().isConflict());
        mvc.perform(como(ADMIN, put("/usuarios/3")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"setorId\":2}")).andExpect(status().isConflict());
        mvc.perform(como(ADMIN, put("/usuarios/1")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"TECNICO\",\"setorId\":1}")).andExpect(status().isConflict());
    }

    // ---------- Erros padronizados ----------

    @Test
    void errosTemFormatoPadronizado() throws Exception {
        mvc.perform(como(ADMIN, get("/chamados/999"))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.mensagem").isNotEmpty())
                .andExpect(jsonPath("$.caminho").value("/chamados/999"));
        postJson(ADMIN, "/usuarios", usuario("email-invalido", "SOLICITANTE", "null"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        postJson(ADMIN, "/setores", "{\"nome\":\"  \",\"sigla\":\"X\"}").andExpect(status().isBadRequest());
        mvc.perform(como(ADMIN, get("/chamados")).param("status", "INEXISTENTE")).andExpect(status().isBadRequest());
        mvc.perform(como(ADMIN, get("/chamados")).param("sort", "campoInexistente,asc")).andExpect(status().isBadRequest());
        mvc.perform(como(ADMIN, get("/chamados")).param("dataInicio", "2026-10-31").param("dataFim", "2026-10-01"))
                .andExpect(status().isBadRequest());
        mvc.perform(como(ADMIN, get("/rota-inexistente"))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.caminho").value("/rota-inexistente"));
        mvc.perform(como(ADMIN, delete("/usuarios/1"))).andExpect(status().isMethodNotAllowed());
        mvc.perform(como(ADMIN, post("/setores")).contentType(MediaType.TEXT_PLAIN).content("texto"))
                .andExpect(status().isUnsupportedMediaType());
        postJson(ADMIN, "/setores", "{json inválido}").andExpect(status().isBadRequest());
    }

    @Test
    void referenciasInexistentesRetornam404() throws Exception {
        enviarChamado(ANA, 999, null).andExpect(status().isNotFound());
        assumir(999, MARCOS).andExpect(status().isNotFound());
    }

    @Test
    void clienteNaoPodeDefinirCamposControladosPeloSistema() throws Exception {
        for (String campo : new String[]{"status", "dataAbertura", "dataFechamento", "tecnicoId", "solucao", "solicitanteId"}) {
            postJson(ANA, "/chamados", """
                    {"titulo":"Teste","descricao":"Descrição","local":"Sala 1","categoriaId":1,"%s":"valor"}
                    """.formatted(campo)).andExpect(status().isBadRequest());
        }
        postJson(ANA, "/chamados", """
                {"titulo":"Teste","descricao":"Descrição","local":"Sala 1","categoriaId":1,"prioridade":"URGENTE"}
                """).andExpect(status().isBadRequest());
        postJson(ANA, "/chamados", """
                {"titulo":"Teste","descricao":"Descrição","local":"Sala 1"}
                """).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM chamados", Long.class)).isZero();
    }

    // ---------- Auxiliares ----------

    private String token(String email) throws Exception {
        String existente = TOKENS.get(email);
        if (existente != null) {
            return existente;
        }
        String corpo = postJson("/auth/login", "{\"email\":\"" + email + "\",\"senha\":\"senha123\"}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String novo = JsonPath.parse(corpo).read("$.token", String.class);
        TOKENS.put(email, novo);
        return novo;
    }

    private MockHttpServletRequestBuilder como(String email, MockHttpServletRequestBuilder requisicao) throws Exception {
        return requisicao.header(HttpHeaders.AUTHORIZATION, "Bearer " + token(email));
    }

    private ResultActions enviarChamado(String email, long categoria, String prioridade) throws Exception {
        return postJson(email, "/chamados", """
                {"titulo":"Wi-Fi sem conexão","descricao":"A rede caiu durante a aula.",
                 "local":"Laboratório 2","categoriaId":%d,"prioridade":%s}
                """.formatted(categoria, prioridade == null ? "null" : "\"" + prioridade + "\""));
    }

    private long abrir(String email, long categoria, String prioridade) throws Exception {
        return id(enviarChamado(email, categoria, prioridade).andExpect(status().isCreated()));
    }

    private long id(ResultActions resultado) throws Exception {
        return JsonPath.parse(resultado.andReturn().getResponse().getContentAsString()).read("$.id", Long.class);
    }

    private ResultActions assumir(long id, String email) throws Exception {
        return mvc.perform(como(email, patch("/chamados/" + id + "/assumir")));
    }

    private ResultActions resolver(long id, String email, String solucao) throws Exception {
        return mvc.perform(como(email, patch("/chamados/" + id + "/resolver"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"solucao\":\"" + solucao + "\"}"));
    }

    private ResultActions cancelar(long id, String email) throws Exception {
        return mvc.perform(como(email, patch("/chamados/" + id + "/cancelar")));
    }

    private ResultActions interagir(long id, String email, String texto) throws Exception {
        return postJson(email, "/chamados/" + id + "/interacoes", "{\"texto\":\"" + texto + "\"}");
    }

    private ResultActions postJson(String rota, String corpo) throws Exception {
        return mvc.perform(post(rota).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private ResultActions postJson(String email, String rota, String corpo) throws Exception {
        return mvc.perform(como(email, post(rota)).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private String usuario(String email, String tipo, String setorId) {
        return """
                {"nome":"Usuário de teste","email":"%s","senha":"senha123","matricula":"20269999","tipo":"%s","setorId":%s}
                """.formatted(email, tipo, setorId);
    }
}
