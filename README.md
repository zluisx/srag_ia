# Regulação SRAG

Projeto final integrado da UNIFSA · Variante A. Aplicação acadêmica para a central de regulação consultar a probabilidade de um paciente internado por SRAG precisar de UTI. A unidade de análise é uma notificação. O formulário usa faixa etária, seis sinais e doze doenças prévias; o estado não é usado.

O [manual técnico e de operação](docs/manual-do-projeto.md) acompanha uma ficha fictícia desde a admissão até a auditoria e reúne a arquitetura, o contrato da API e as evidências para a apresentação.

## Executar no VS Code

Abra a pasta do projeto (a raiz do repositório). No terminal PowerShell integrado, execute:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\iniciar.ps1
```

O inicializador usa o JDK 25 indicado em `JAVA_HOME`, o que estiver no PATH ou, se existir, um JDK em `%USERPROFILE%\.jdk`. Instale o JDK 25 antes desse passo. O Maven Wrapper baixa o Maven e as dependências na primeira execução. O ambiente Python e o CSV são necessários somente para reproduzir o treinamento.

No primeiro uso do banco padrão, o terminal pede duas senhas de pelo menos 12 caracteres. As contas iniciais são `operador@demo.local` e `gestor@demo.local`. Abra [a aplicação](http://127.0.0.1:8080/) quando o terminal informar que o Spring iniciou. Interrompa o processo com Ctrl+C. Ao reiniciar, utilize as mesmas senhas. O H2 mantém os dados em `backend/data/`.

No Linux ou macOS, configure `SRAG_OPERADOR_SENHA` e `SRAG_GESTOR_SENHA` no ambiente, entre em `backend` e execute `sh mvnw spring-boot:run`. O JDK é o mesmo. O [Swagger UI local](http://127.0.0.1:8080/swagger-ui.html) e a [especificação OpenAPI](http://127.0.0.1:8080/v3/api-docs) são servidos pelo Spring.

## Demonstrar o sistema

1. Entre como operador e abra **Nova análise**. Escolha uma faixa etária, informe ao menos um dos seis sinais e marque as doenças prévias de um caso fictício.
2. Clique em **Salvar e analisar**. Confira probabilidade, faixa, fatores locais e versão. Use **Solicitar revisão humana**.
3. Em **Meus registros**, edite a ficha e analise novamente. As duas execuções ficam disponíveis em **Histórico**, cada uma com a própria entrada.
4. Saia e entre como gestor. Em **Auditoria**, filtre por e-mail, período ou faixa e confira o pedido de revisão. As páginas **Transparência** e **Privacidade** explicam o desempenho e o tratamento dos dados.

[Vídeo da demonstração de ponta a ponta](https://drive.google.com/drive/folders/1MVIgIxZIxfwwz5fpalqz4_ZevwCsfbK3?usp=sharing)

Demonstração rápida do sistema (1 min 20 s, sem áudio): [docs/demonstracao-sistema.mp4](docs/demonstracao-sistema.mp4).

## Arquitetura e segurança

A interface HTML, CSS e JavaScript é servida pelo Spring Boot. O back-end é uma API REST em camadas, cada uma em seu pacote de `br.edu.srag`:

| Pacote | Responsabilidade |
|---|---|
| `controller` | Rotas HTTP, validação da entrada, códigos de status e documentação Swagger. Não tem regra de negócio nem acesso a banco. |
| `service` | Regras de negócio e transações: análise e predição, autenticação e bloqueio de tentativas, gestão de usuários, emissão de tokens. |
| `repository` | Acesso a dados: gravação, consultas com filtro, paginação e agregados do painel, sempre com parâmetros nomeados. |
| `entidade` | Entidades, uma por tabela (`UsuarioEntity`, `CasoEntity`, `PredicaoEntity`, `OperacaoEntity`, `RefreshTokenEntity`), com os relacionamentos `@ManyToOne`. |
| `modelo` | Records de domínio compartilhados (caso, predição, ficha, resultado, filtros). |
| `config`, `excecao`, `util` | Segurança e Swagger; erros de domínio traduzidos para HTTP no formato RFC 7807; paginação e regressão. |

Um teste de arquitetura (`ArquiteturaTest`) impede que o controller chame o repository e que as camadas de baixo dependam das de cima. Os controllers recebem o JWT e encaminham a requisição ao serviço. A camada de dados persiste usuários, casos e predições em H2; o esquema fica em `schema.sql`. Cada predição grava um retrato da ficha, versão, resultado, principais fatores, autor e instante. Uma transação impede que a edição concorrente de um caso altere a entrada usada na execução.

O scikit-learn faz o treino offline. O script salva o Pipeline completo e exporta para Java o intercepto e os pesos da regressão logística (`coeficientes.json`). A aplicação lê esse artefato ao iniciar e calcula a probabilidade localmente. Assim, a demonstração roda em um único processo Java e também funciona sem o CSV. A explicação local compara a saída com a obtida ao substituir um atributo de cada vez por sua referência no treino.

| Configuração | Comportamento |
|---|---|
| `SRAG_BIND`, `SERVER_PORT` | Endereço e porta HTTP. Padrão local em 127.0.0.1 e 8080. |
| `SRAG_DB`, `SRAG_DB_PASSWORD` | URL JDBC H2 e senha. Para demonstração descartável, pode-se usar `jdbc:h2:mem:srag;DB_CLOSE_DELAY=-1` (sem esse parâmetro o H2 apaga o banco em memória quando a última conexão fecha) e fornecer as senhas iniciais por ambiente. |
| `SRAG_OPERADOR_EMAIL`, `SRAG_GESTOR_EMAIL` | E-mails para provisionamento inicial. |
| `SRAG_OPERADOR_SENHA`, `SRAG_GESTOR_SENHA` | Definem a senha ao criar cada conta. Contas existentes mantêm seu hash BCrypt. |
| `SRAG_JWT_SECRET` | Segredo opcional de pelo menos 32 bytes. Na ausência, o processo gera uma chave aleatória e reiniciar encerra sessões. |

**Banco de dados.** H2 relacional em arquivo (`backend/data/`), com as tabelas `usuarios`, `casos`, `predicoes`, `operacoes_auditoria` e `refresh_tokens`, chaves estrangeiras e índices definidos em [`schema.sql`](backend/src/main/resources/schema.sql). O esquema é criado na inicialização e conferido contra o mapeamento das entidades. Para começar do zero, pare a aplicação e apague `backend/data/`.

**Autenticação na API.**

1. `POST /api/login` com `{"email": "...", "senha": "..."}` devolve `token` (JWT HS256, 30 minutos), `refreshToken` (uso único, 7 dias), `perfil` e `email`.
2. Nas rotas protegidas, envie `Authorization: Bearer <token>`. Sem token válido a resposta é 401, e com perfil insuficiente é 403.
3. `POST /api/refresh` com `{"refreshToken": "..."}` devolve um novo par e invalida o anterior. `POST /api/logout` revoga o refresh token.

No Swagger UI, use **Authorize** e cole o `token` para executar as rotas protegidas. As senhas ficam no banco apenas como hash BCrypt (custo 12).

Após 5 falhas de login seguidas para o mesmo e-mail a partir do mesmo IP (ou 30 para o e-mail, somando todos os IPs), a API responde 429 por 5 minutos (controle em memória, reiniciado com o processo). As respostas incluem `Referrer-Policy: no-referrer` e `X-Content-Type-Options: nosniff`, a política `Content-Security-Policy` restringe scripts, estilos e fontes à própria origem (o Swagger UI fica de fora por precisar de recursos inline), e as listagens sem paginação retornam até 500 registros. A interface pagina histórico e auditoria em blocos de 20.

O operador consulta suas próprias análises. O gestor consulta também o histórico geral. A interface mantém os tokens em memória, renova o acesso enquanto a sessão estiver válida e revoga o refresh token ao sair. O gestor também pode consultar o painel, exportar a auditoria em CSV e administrar contas. O histórico de predições é preservado: entrada, resultado, faixa, versão e instante nunca são alterados, e o único campo que muda é o indicador `revisao`, que registra o pedido de revisão humana (LGPD, art. 20). O Swagger UI e a especificação OpenAPI ficam abertos na demonstração; em hospedagem, devem exigir autenticação. A documentação de governança descreve minimização, acesso, retenção e as medidas adicionais previstas para hospedagem.

## Dados e reprodução

A edição oficial de 2026 contém **252.989 notificações e 194 colunas**. Usamos a UF de notificação apenas para recortar o Nordeste, onde havia 42.453 notificações e 39.837 hospitalizações confirmadas. Após as regras de seleção, 14.035 notificações compõem a coorte. A UF não é atributo do modelo, porque funcionaria como proxy do serviço de saúde. O dicionário usado foi `dicionario-de-dados-2019-a-2025.pdf`. [Extrato oficial de 23/11/2026](https://dadosabertos.saude.gov.br/dataset/srag-2019-a-2026/resource/20c49de3-ddc3-4b76-a942-1518eaae9c91)

**Fontes da base.** SIVEP-Gripe (SRAG 2019 a 2026), Ministério da Saúde, portal de dados abertos: [conjunto de dados](https://dadosabertos.saude.gov.br/dataset/srag-2019-a-2026), extrato de 23/11/2026 (arquivo `INFLUD26-23-11-2026.csv`), com o dicionário `dicionario-de-dados-2019-a-2025.pdf`. O uso da base INFLUD26 foi confirmado como aceito pela professora. Quanto à licença, consultar os termos de uso na página do conjunto de dados. As bibliotecas e frameworks estão listados em Verificação.

Para reproduzir com Python 3.12 a partir da raiz do projeto:

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe scripts/baixar_base.py data
.\.venv\Scripts\python.exe -m scripts.treinar data/INFLUD26-23-11-2026.csv
.\.venv\Scripts\python.exe -m scripts.gerar_catalogo
.\.venv\Scripts\python.exe -m scripts.gerar_equivalencia
```

O `baixar_base.py` confere o SHA-256 do arquivo. `gerar_catalogo` regera o dicionário, a classificação e a linhagem a partir de `qualidade.json` e `metadados.json`, e `gerar_equivalencia` regera a referência do teste Python x Java. As versões das bibliotecas estão fixadas em `requirements.txt`: o `pipeline.joblib` só carrega corretamente com o scikit-learn dessa versão.

O script de treino lê o CSV em blocos, gera os relatórios e atualiza os artefatos. O artefato canônico do modelo é o Pipeline do scikit-learn salvo em `modelo/pipeline.joblib`. O Java não carrega o joblib: ele lê `backend/src/main/resources/modelo/coeficientes.json` (intercepto e pesos da regressão logística) e calcula a probabilidade localmente. O teste `EquivalenciaPythonTest` confere o Java contra o Pipeline em 549 fichas (diferença máxima da ordem de 1e-16); depois de retreinar, regere a referência com `python -m scripts.gerar_equivalencia`. Reinicie o Spring depois de retreinar. Carregue o joblib somente de uma origem confiável e execute o Python a partir da raiz para resolver o módulo de transformação.

## Conformidade com a LGPD

Resumo. O detalhamento está em [docs/governanca.md](docs/governanca.md).

- **Finalidade.** Estudo acadêmico da internação em UTI durante a hospitalização e demonstração de uma ferramenta de apoio à regulação. A ficha da demonstração recebe somente casos fictícios.
- **Minimização.** A API recebe apenas faixa etária, seis sinais e doze doenças prévias (dado de saúde sensível, com ganho de desempenho pequeno e medido: ver a governança), sem nome, data de nascimento, número de notificação ou texto livre. A combinação dessas entradas ainda pode contribuir para identificação (22,3% das fichas da coorte estão em grupos com menos de cinco), por isso os arquivos de desenvolvimento e o histórico têm acesso controlado.
- **Base legal.** Adotada pela equipe: execução de estudo acadêmico por instituição de ensino, com a base pública do Ministério da Saúde. Num uso real, a base legal formal seria definida pelo controlador.
- **Medidas.** Senhas com BCrypt, JWT com expiração de 30 minutos, escopo por usuário na consulta SQL, limite de tentativas de login e logs de acesso. Para hospedagem, TLS, criptografia de disco, backups e gestão de segredos são controles propostos para outro ambiente.
- **Retenção.** Até 30 dias após a avaliação final, com eliminação manual da cópia local e dos backups, registrada pelo custodiante.
- **Direitos do titular e revisão humana.** O botão **Solicitar revisão humana** marca a predição, e o gestor a identifica na auditoria. O parecer em até dois dias úteis é procedimento adotado pela equipe, e o encarregado seria o canal para dúvidas e solicitações (Thayanne Oliveira, oliveirathayanne438@gmail.com).

**Compromisso de não reidentificação.** O grupo declara que não tenta nem tentará reidentificar pessoas na base e usa os dados exclusivamente para este trabalho. O `NU_NOTIFIC` é lido só para conferir presença e unicidade das notificações e descartado em seguida, sem entrar nas variáveis do modelo (`scripts/treinar.py`).

## Resultados e documentação

A regressão logística alcançou AP média de **0,448** na validação cruzada, frente a **0,277** da referência e **0,425** da árvore. No teste final (2.807 notificações), identificou **703 de 777** pacientes que precisaram de UTI (sensibilidade 90,5%) com **1.442 falsos alertas** (precisão 32,8%; AUROC 0,70). As faixas Baixo, Médio e Alto tiveram 11,2%, 27,5% e 47,2% de UTI no teste. O filtro que exige notificação até a admissão retira 59% dos registros do ano, e os retirados têm mais UTI (37,1% contra 27,7%): o model card descreve essa e as demais limitações. A discriminação é modesta: os sinais mais importantes são saturação e idade, e as doenças prévias acrescentam pouco. Isso limita o projeto à demonstração acadêmica e à priorização, não à decisão individual. O estudo cobre notificações do Nordeste em 2026. As estimativas dependem das práticas de notificação e da disponibilidade de leitos.

- [Model card com coorte, limiares, limitações e explicabilidade](docs/model-card.md)
- [Governança, catálogo, matriz de acesso e retenção](docs/governanca.md)
- [Análise de erros por subgrupo](docs/analise-erros.md) · [Contagens de k-anonimato](docs/k-anonimato.json) · [Ganho das doenças prévias](docs/ganho-comorbidades.json) · [Viés da coorte e ano parcial](docs/vies-coorte.json)
- [Dicionário de dados](docs/dicionario-de-dados.md) · [Linhagem dos dados](docs/linhagem.md)
- [Relatório de qualidade antes e depois](docs/qualidade.json)
- [Destino das 194 colunas](docs/destino-colunas.tsv)
- [Esquema de entrada da API](docs/esquema-entrada.json)
- [Metadados da versão e importância global dos atributos](backend/src/main/resources/modelo/metadados.json)

## Verificação

Com JDK 25 configurado, execute `backend\mvnw.cmd -f backend/pom.xml test` a partir da raiz. Os testes de integração abrem um servidor real em porta aleatória e usam H2 em memória. Cobrem autenticação, validação de ficha, isolamento entre perfis e entre operadores, alteração, arquivamento, histórico, revisão, paginação, painel, exportação, refresh token, limites de requisição e gestão de usuários. O `EquivalenciaPythonTest` prova que o Java reproduz o pipeline do scikit-learn.

Os scripts Python têm testes próprios, que conferem as regras de atributos, o k-anonimato, o download verificado, o catálogo de dados e a consistência dos documentos com os metadados:

```powershell
.\.venv\Scripts\python.exe -m unittest discover -s tests -t .
```

As fontes técnicas incluem [Spring Boot](https://docs.spring.io/spring-boot/), [Spring Security](https://docs.spring.io/spring-security/reference/), [Springdoc OpenAPI](https://springdoc.org/), [H2](https://h2database.com/), [Apache Maven](https://maven.apache.org/), [scikit-learn](https://scikit-learn.org/stable/), [pandas](https://pandas.pydata.org/), [NumPy](https://numpy.org/), [SciPy](https://scipy.org/) e [joblib](https://joblib.readthedocs.io/). A fonte da interface é a [Figtree](https://fonts.google.com/specimen/Figtree) (SIL Open Font License 1.1), servida localmente. A auditoria de acessibilidade usou, fora do repositório e sem entrar no código entregue, o [axe-core](https://github.com/dequelabs/axe-core) (MPL-2.0) e o [puppeteer-core](https://pptr.dev/) (Apache-2.0). Guias de boas práticas consultados como referência, sem cópia de código: [Web Interface Guidelines](https://github.com/vercel-labs/web-interface-guidelines) (Vercel), [agent-skills](https://github.com/addyosmani/agent-skills) (Addy Osmani), [claude-skills](https://github.com/Jeffallan/claude-skills) (Jeffallan) e [ui-ux-pro-max-skill](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill). Documentação da base: [Ministério da Saúde](https://dadosabertos.saude.gov.br/dataset/srag-2019-a-2026).

## Entrega acadêmica e uso de IA

O enunciado prevê entrega em 03/12/2026 e entrevistas em 04/12/2026, com submissão pela Plataforma A. O CSV bruto, o banco local e as credenciais ficam fora do versionamento. [Repositório público da equipe](https://github.com/zluisx/srag_ia).

**Declaração de uso de IA generativa**, conforme a Resolução nº 005/2026 (CONSUP) da UNIFSA. Foram usadas duas ferramentas:

- **Codex (OpenAI):** leitura do enunciado e do dicionário, diagnóstico da base, implementação e execução do treinamento, desenvolvimento da API e da interface, testes, documentação e demonstração.
- **Claude Code (Anthropic):** redesenho da interface e revisão de acessibilidade (auditoria automática com axe-core), endurecimento de segurança (política de conteúdo, limites de login e de requisições), testes de backend e de scripts, integração do trabalho de José Luis (modelo com doenças prévias), geração por código do catálogo, da linhagem e das medições citadas na governança, e auditoria dos requisitos contra o enunciado.
- **Claude (Anthropic, claude.ai), usado por João Victor Vilarinho:** escrita do teste das regras do funil da coorte (`tests/test_coorte.py`), conferência dos documentos contra o repositório e orientação para registrar as decisões de governança. O teste foi lido, executado e revisado pelo integrante.

O grupo revisou todo o material produzido com apoio dessas ferramentas e é capaz de explicar e defender cada decisão técnica, os números e o código na entrevista.

### Integrantes e contribuições

O histórico de commits (`git shortlog -sne --all`) registra os cinco integrantes. Alguns aparecem com mais de uma identidade de e-mail. Os commits assinados por ferramentas de IA estão declarados acima.

| Integrante | Contribuição |
|---|---|
| Enzo Morais | Integrou o modelo à aplicação Spring Boot: API REST em camadas (controller, service, repository), autenticação JWT com refresh token, BCrypt, perfis de acesso, histórico de predições, auditoria, paginação e filtros, painel, exportação CSV, limites de requisição e gestão de usuários. Escreveu os testes de integração e de arquitetura, a geração por código do catálogo e da linhagem e a documentação de execução. |
| José Luis Meneses | Tratou a base SIVEP-Gripe (252.989 → 14.035 fichas) e excluiu colunas com vazamento. Treinou e comparou 5 modelos e escolheu a regressão logística por ser explicável. Definiu o limiar (sensibilidade de 90,5% no teste) e as faixas de risco. Exportou os pesos usados pelo back-end (Regressao.java) e criou o teste de equivalência Python-Java. Mediu erros, incerteza, k-anonimato e viés da coorte. |
| João Victor Vilarinho | Teste automático das regras de qualidade da coorte (tests/test_coorte.py); correção da data de treino no model card; governança de dados |
| Thayanne Oliveira | Desenvolvimento e implementação das telas e componentes da interface Front-end. |
| Yasmin Moreira | Estruturação dos layouts, estilização, responsividade e ajustes visuais da aplicação. |

## Fluxo de contribuição

As alterações do projeto devem ser registradas em commits
com mensagens que descrevam cada contribuição.

Antes de enviar alterações, execute:

- `git status` para verificar os arquivos modificados;
- `git diff` para revisar as alterações;
- `git add` para preparar os arquivos;
- `git commit` para registrar a contribuição.

## Tecnologias Utilizadas

- **Linguagens:** Java 25 (back-end), Python 3.12 (dados e modelo), HTML, CSS e JavaScript (interface)
- **Back-end:** Spring Boot 4, Spring Security (OAuth2 Resource Server com JWT), Springdoc OpenAPI (Swagger), banco relacional H2, Maven
- **Análise de dados e IA:** pandas, NumPy, SciPy, scikit-learn, joblib
- **Testes:** JUnit 5 e testes de integração do Spring Boot; `unittest` nos scripts Python
- **Versionamento:** Git e GitHub
