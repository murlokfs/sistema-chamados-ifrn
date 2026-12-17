# Sistema de Chamados do IFRN

API REST para registrar problemas de suporte no campus e acompanhar o atendimento. Um solicitante abre o chamado, um técnico do setor responsável assume e registra a solução. As interações ficam no histórico para que os dois possam acompanhar o que foi feito.

Projeto da disciplina de Desenvolvimento de Sistemas Corporativos, do curso de Análise e Desenvolvimento de Sistemas do IFRN, Campus Pau dos Ferros.

## Versão 2

A versão 2 mantém tudo da primeira entrega e acrescenta:

- **DTOs com MapStruct**: nenhum controller recebe ou devolve entidade JPA. Cada recurso tem DTOs de entrada e saída (records) e um mapper MapStruct (`@Mapper(componentModel = "spring")`) no pacote `mapper`. Os mappers usam conversão de listas, campos achatados (`categoria.nome → categoriaNome`), `@Mapping(target = ..., ignore = true)` para campos controlados pelo sistema e atualização parcial com `@MappingTarget` (`PUT/PATCH /usuarios/{id}`). A senha nunca aparece em uma resposta.
- **Spring Security com JWT**: login devolve um token assinado (HMAC-SHA256) com o email no `subject`, o perfil na claim `perfil` e a data de expiração. Toda rota, exceto `/auth/login` e `/auth/registrar`, exige `Authorization: Bearer <token>`. A API é stateless, com CSRF desabilitado e um filtro (`JwtAuthenticationFilter`) que valida o token a cada requisição. Sem token ou com token inválido a resposta é `401`; autenticado sem permissão, `403`, ambos no JSON padronizado.
- **Perfis**: `ADMIN`, `SOLICITANTE` e `TECNICO`, com regras por URL no `SecurityFilterChain`, `@PreAuthorize` nos métodos do `ChamadoController` e verificação do dono do recurso nos services, sempre a partir do usuário autenticado.

## Tecnologias

Java 21, Spring Boot 4.0.9, Maven, Spring Web MVC, Spring Data JPA, Bean Validation, Spring Security, JJWT 0.12, MapStruct 1.6, PostgreSQL 17 e Flyway. O Lombok é usado para os acessores das entidades e a injeção por construtor. Os testes usam JUnit, MockMvc e Testcontainers com PostgreSQL real.

## Executar com Docker

Com o Docker e o Docker Compose disponíveis, execute na raiz do projeto:

```sh
docker compose up --build
```

A API responde em `http://localhost:8080`. Na primeira execução, o Maven baixa as dependências, o Flyway cria o banco e insere os dados iniciais, e a aplicação cria o usuário ADMIN. Não precisa instalar Java ou PostgreSQL na máquina.

Para conferir se subiu: `curl http://localhost:8080/actuator/health`.

Para encerrar, use `docker compose down`. Os dados ficam no volume `dados_postgres`. Para recomeçar do zero, use `docker compose down -v`.

O Compose já fornece valores de desenvolvimento para todas as variáveis. Para alterá-los, copie `.env.example` para `.env`.

| Variável | Uso |
| --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Conexão com o PostgreSQL |
| `JWT_SECRET` | Chave de assinatura do token (mínimo 32 caracteres) |
| `JWT_EXPIRACAO_MINUTOS` | Validade do token (padrão 120) |
| `ADMIN_EMAIL`, `ADMIN_SENHA` | Usuário ADMIN criado na inicialização |

Nenhum segredo fica no `application.properties`: ele só referencia as variáveis.

## Executar pela IDE ou pelo Maven

É necessário um **JDK 21**. Suba apenas o banco com `docker compose up -d banco` e configure as variáveis antes de iniciar.

No PowerShell:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/chamados"
$env:DB_USERNAME = "chamados"
$env:DB_PASSWORD = "chamados_local"
$env:JWT_SECRET = "troque-esta-chave-de-desenvolvimento-com-32-caracteres-ou-mais"
$env:ADMIN_EMAIL = "admin@ifrn.edu.br"
$env:ADMIN_SENHA = "admin123"
.\mvnw.cmd spring-boot:run
```

No Linux ou macOS, use `export` com os mesmos nomes e `sh mvnw spring-boot:run`.

## Credenciais

| Perfil | Email | Senha |
| --- | --- | --- |
| ADMIN (seed na inicialização) | `admin@ifrn.edu.br` | `admin123` |
| SOLICITANTE (id 1) | `ana.beatriz@escolar.ifrn.edu.br` | `senha123` |
| SOLICITANTE (id 2) | `lucas.ferreira@escolar.ifrn.edu.br` | `senha123` |
| TECNICO da COTIC (id 3) | `marcos.silva@ifrn.edu.br` | `senha123` |
| TECNICO da MANUT (id 4) | `juliana.costa@ifrn.edu.br` | `senha123` |

O ADMIN é criado pela classe `CargaInicialAdmin` (um `CommandLineRunner`) com os valores de `ADMIN_EMAIL` e `ADMIN_SENHA`. Os demais usuários vêm da migration `V2__inserir_dados_iniciais.sql`, e a `V3__adicionar_autenticacao.sql` define a senha de demonstração (hash BCrypt). Setores: 1 COTIC, 2 MANUT. Categorias: 1 Rede e internet e 2 Computadores e projetores (COTIC); 3 Instalações elétricas e 4 Instalações hidráulicas (MANUT).

## Fluxo de login e atendimento

O arquivo [requisicoes.http](requisicoes.http) tem o fluxo completo (REST Client do VS Code ou cliente HTTP do IntelliJ): ele guarda o token de cada login e usa nas requisições seguintes.

1. Login do solicitante:

```http
POST http://localhost:8080/auth/login
Content-Type: application/json

{"email": "ana.beatriz@escolar.ifrn.edu.br", "senha": "senha123"}
```

Resposta:

```json
{"token": "eyJhbGciOiJIUzI1NiJ9...", "tipo": "Bearer", "expiraEm": "2026-12-16T20:00:00Z", "perfil": "SOLICITANTE"}
```

2. Abrir chamado com o token. O solicitante é o dono do token, não vai no corpo:

```http
POST http://localhost:8080/chamados
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9...
Content-Type: application/json

{"titulo": "Wi-Fi do laboratório sem conexão", "descricao": "Os computadores não acessam a internet.",
 "local": "Laboratório 2", "categoriaId": 1, "prioridade": "ALTA"}
```

3. Login do técnico (`marcos.silva@ifrn.edu.br`) e `PATCH /chamados/1/assumir` sem corpo.
4. `POST /chamados/1/interacoes` com `{"texto": "..."}`, pelo solicitante ou pelo técnico atribuído.
5. `PATCH /chamados/1/resolver` com `{"solucao": "..."}`, pelo técnico atribuído.

Casos de acesso negado para a demonstração: qualquer rota sem token → `401`; a técnica da MANUT (`juliana.costa@...`) tentando assumir o chamado da COTIC → `403`; o solicitante Lucas tentando ver o chamado da Ana → `403`.

## Rotas e perfis

| Método | Rota | Perfil | Resultado |
| --- | --- | --- | --- |
| POST | `/auth/registrar` | público | Cria um SOLICITANTE — 201 |
| POST | `/auth/login` | público | Devolve o token JWT — 200 |
| GET | `/auth/me` | autenticado | Dados do usuário logado — 200 |
| GET | `/setores`, `/setores/{id}`, `/setores/{id}/categorias` | autenticado | Consulta — 200 |
| POST, PUT, DELETE | `/setores`, `/setores/{id}` | ADMIN | CRUD — 201/200/204 |
| GET | `/categorias`, `/categorias/{id}` | autenticado | Consulta — 200 |
| POST, PUT, DELETE | `/categorias`, `/categorias/{id}` | ADMIN | CRUD — 201/200/204 |
| POST | `/usuarios` | ADMIN | Cadastra usuário (técnico com `setorId`) — 201 |
| GET | `/usuarios`, `/usuarios/{id}` | ADMIN | Consulta — 200 |
| PUT, PATCH | `/usuarios/{id}` | ADMIN | Atualização parcial — 200 |
| PATCH | `/usuarios/{id}/desativar`, `/usuarios/{id}/ativar` | ADMIN | Desativa ou reativa — 200 |
| GET | `/usuarios/{id}/chamados` | ADMIN | Chamados do solicitante ou do técnico — 200 |
| POST | `/chamados` | SOLICITANTE | Abre chamado — 201 |
| GET | `/chamados` | autenticado | ADMIN: todos; SOLICITANTE: os próprios; TECNICO: os do seu setor — 200 |
| GET | `/chamados/{id}` | autenticado | Mesmo critério da lista; fora dele, 403 — 200 |
| PATCH | `/chamados/{id}/assumir` | TECNICO do setor | ABERTO → EM_ATENDIMENTO — 200 |
| PATCH | `/chamados/{id}/resolver` | TECNICO atribuído | EM_ATENDIMENTO → RESOLVIDO — 200 |
| PATCH | `/chamados/{id}/cancelar` | SOLICITANTE dono | ABERTO → CANCELADO — 200 |
| POST | `/chamados/{id}/interacoes` | SOLICITANTE dono ou TECNICO atribuído | Registra interação — 201 |

## Paginação e filtros

Todas as listas aceitam `page`, `size` e `sort`. A primeira página é `0`, o tamanho padrão é `10` e o máximo é `50`. Sem `sort`, a ordem é por `id`. Para ordenar por mais de um campo, repita o parâmetro: `sort=dataAbertura,desc&sort=id,asc`.

| Listagem | Filtros opcionais |
| --- | --- |
| `/setores` | `nome` |
| `/categorias` | `nome`, `setorId` |
| `/setores/{id}/categorias` | `nome` |
| `/usuarios` | `nome`, `tipo`, `setorId` |
| `/chamados` | `status`, `prioridade`, `setorId`, `categoriaId`, `solicitanteId`, `tecnicoId`, `dataInicio`, `dataFim` |
| `/usuarios/{id}/chamados` | `status` |

Os filtros de nome procuram parte do texto, sem diferenciar maiúsculas e minúsculas. Os filtros informados são combinados. `dataInicio` e `dataFim` usam `AAAA-MM-DD` e incluem os dois dias no fuso `America/Sao_Paulo`. As datas dos registros são devolvidas em ISO 8601, com offset.

Exemplo: `GET /chamados?status=ABERTO&setorId=1&prioridade=ALTA&page=0&size=10&sort=dataAbertura,desc`.

O formato de página é o mesmo em todas as listas:

```json
{
  "content": [],
  "number": 0,
  "size": 10,
  "totalElements": 0,
  "totalPages": 0
}
```

Os enums devem ser enviados em maiúsculas: tipos `ADMIN`, `SOLICITANTE` e `TECNICO`; prioridades `BAIXA`, `MEDIA` e `ALTA`; status `ABERTO`, `EM_ATENDIMENTO`, `RESOLVIDO` e `CANCELADO`.

## Regras do atendimento

O ciclo permitido é `ABERTO → EM_ATENDIMENTO → RESOLVIDO`, ou `ABERTO → CANCELADO`.

Somente solicitantes abrem chamados. O técnico precisa pertencer ao setor da categoria para assumir e somente o técnico atribuído pode resolver, informando uma solução. O cancelamento cabe ao próprio solicitante e só acontece enquanto o chamado está aberto. A data de fechamento é registrada tanto na resolução quanto no cancelamento.

O solicitante e o técnico atribuído podem registrar interações enquanto o chamado estiver aberto ou em atendimento. Chamados encerrados recusam qualquer nova ação. Setores e categorias com chamados vinculados não podem ser excluídos, mesmo quando os chamados já estiverem encerrados.

Algumas decisões complementam o enunciado: técnicos precisam ter setor e solicitantes não têm setor; email e sigla são únicos sem distinguir maiúsculas; setores com categorias ou técnicos também não podem ser excluídos. Para preservar os vínculos, uma categoria com chamados não muda de setor, um usuário com chamados não muda de tipo e um técnico com chamados atribuídos não muda de setor. Os demais dados do cadastro podem ser corrigidos.

As ações sobre um chamado usam bloqueio de linha dentro de uma transação. Assim, duas tentativas simultâneas de assumir não passam juntas, e uma interação não é registrada depois que outra requisição encerra o chamado.

Na versão 2, o usuário de cada ação é o dono do token (`@AuthenticationPrincipal`). O corpo das requisições não aceita `solicitanteId`, `tecnicoId` ou `autorId`; um campo desconhecido é recusado com `400`.

## Erros

Dados inválidos retornam `400`, falta de autenticação `401`, falta de permissão `403`, recursos inexistentes `404` e conflitos de negócio `409`. Por exemplo, uma solução em branco é um dado inválido; um técnico de outro setor tentando assumir é acesso negado (`403`); assumir um chamado já em atendimento é um conflito de negócio (`409`). Os erros do Spring Security acontecem no filtro, antes do controller; a classe `RespostaErroSeguranca` os repassa ao `@RestControllerAdvice` para manter o mesmo formato. O `@RestControllerAdvice` mantém o mesmo formato:

```json
{
  "timestamp": "2026-10-30T20:00:00Z",
  "status": 403,
  "mensagem": "Você só pode assumir chamados do seu setor.",
  "caminho": "/chamados/1/assumir"
}
```

## Organização

```text
src/main/java/br/edu/ifrn/chamados/
  controller/   rotas e respostas HTTP
  service/      regras de negócio e transações
  repository/   consultas e persistência
  model/        entidades e enums
  dto/          contratos de entrada e saída (records)
  mapper/       mappers MapStruct (implementação gerada na compilação)
  security/     SecurityConfig, filtro JWT, TokenService, UserDetailsService
  config/       carga inicial do ADMIN
  exception/    exceções e tratamento dos erros
src/main/resources/db/migration/
  V1__criar_tabelas.sql
  V2__inserir_dados_iniciais.sql
  V3__adicionar_autenticacao.sql
```

Os controllers dependem dos services, e os services acessam os repositories. As entidades não são expostas no JSON: os services convertem com os mappers, evitando ciclos nos relacionamentos, vazamento da senha e alterações de campos controlados pelo sistema. O código gerado pelo MapStruct fica em `target/generated-sources/annotations/br/edu/ifrn/chamados/mapper/` depois de `mvnw compile`.

## Migrations e validação do banco

O Flyway registra as migrations aplicadas na tabela `flyway_schema_history`, incluindo versão, arquivo, checksum e resultado. Na inicialização, ele valida esse histórico e executa as versões pendentes em ordem. Se o checksum de uma migration já aplicada mudar, a validação falha: o arquivo deixou de corresponder ao que foi executado. Por isso, uma correção entra em uma nova migration, como `V3__ajustar_algum_campo.sql`, preservando as anteriores. Essa é a orientação da [documentação do Flyway sobre migrations versionadas](https://documentation.red-gate.com/flyway/flyway-concepts/migrations/versioned-migrations).

O Hibernate usa `ddl-auto=validate`: confere se o mapeamento corresponde ao esquema, sem criar ou alterar tabelas. `ddl-auto=update` não é usado porque alterações automáticas não oferecem o mesmo histórico de scripts revisáveis e reproduzíveis entre ambientes. Neste projeto, mudanças no banco ficam explícitas nas migrations. A [documentação do Spring Boot sobre inicialização do banco](https://docs.spring.io/spring-boot/4.0/how-to/data-initialization.html) descreve essas opções.

## Testes

Com JDK 21 e Docker em execução:

```powershell
.\mvnw.cmd verify
```

No Linux/macOS, use `sh mvnw verify`. O Testcontainers sobe um PostgreSQL isolado em porta aleatória, aplica as migrations e remove o container ao terminar. Não precisa configurar credenciais de teste, nem usar o banco do Compose.

Sem Docker, aponte para um PostgreSQL existente com `TEST_DB_URL`, `TEST_DB_USERNAME` e `TEST_DB_PASSWORD`.

Os testes verificam login, registro, 401 sem token ou com token inválido, 403 por perfil e por dono do recurso, usuário desativado, ausência da senha nas respostas, atualização parcial, o ciclo completo, as transições recusadas, as permissões de interação, as exclusões protegidas, os filtros combinados, a paginação de todas as listas, a unicidade de email e sigla, a padronização dos erros e a disputa entre duas requisições para assumir o mesmo chamado. Cada teste reinicia apenas os dados do seu banco isolado.
