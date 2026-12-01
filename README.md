# Regulação SRAG

Projeto final integrado da UNIFSA · Variante A. Aplicação acadêmica para a central de regulação consultar a probabilidade de um paciente internado por SRAG precisar de UTI. A unidade de análise é uma notificação. O formulário usa faixa etária, seis sinais e doze doenças prévias; o estado não é usado.

O [manual técnico e de operação](docs/manual-do-projeto.md) acompanha uma ficha fictícia desde a admissão até a auditoria e reúne a arquitetura, o contrato da API e as evidências para a apresentação.

## Executar no VS Code

Abra a pasta **projeto-srag**. No terminal PowerShell integrado, execute:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\iniciar.ps1
```

O inicializador usa o JDK 25 já preparado nesta máquina ou um JDK disponível em `JAVA_HOME` ou no PATH. O Maven Wrapper baixa o Maven e as dependências na primeira execução. Em outro computador, instale o JDK 25 antes desse passo. O ambiente Python e o CSV são necessários somente para reproduzir o treinamento.

No primeiro uso do banco padrão, o terminal pede duas senhas de pelo menos 12 caracteres. As contas iniciais são `operador@demo.local` e `gestor@demo.local`. Abra [a aplicação](http://127.0.0.1:8080/) quando o terminal informar que o Spring iniciou. Interrompa o processo com Ctrl+C. Ao reiniciar, utilize as mesmas senhas. O H2 mantém os dados em `backend/data/`.

No Linux ou macOS, configure `SRAG_OPERADOR_SENHA` e `SRAG_GESTOR_SENHA` no ambiente, entre em `backend` e execute `sh mvnw spring-boot:run`. O JDK é o mesmo. O [Swagger UI local](http://127.0.0.1:8080/swagger-ui.html) e a [especificação OpenAPI](http://127.0.0.1:8080/v3/api-docs) são servidos pelo Spring.

## Demonstrar o sistema

1. Entre como operador e abra **Nova análise**. Escolha uma faixa etária e informe ao menos um dos seis sinais de um caso fictício.
2. Clique em **Salvar e analisar**. Confira probabilidade, faixa, fatores locais e versão. Use **Solicitar revisão humana**.
3. Em **Meus registros**, edite a ficha e analise novamente. As duas execuções ficam disponíveis em **Histórico**, cada uma com a própria entrada.
4. Saia e entre como gestor. Em **Auditoria**, filtre por e-mail, período ou faixa e confira o pedido de revisão. As páginas **Transparência** e **Privacidade** explicam o desempenho e o tratamento dos dados.

[Vídeo da demonstração de ponta a ponta](docs/demonstracao.mp4)

## Arquitetura e segurança

A interface HTML, CSS e JavaScript é servida pelo Spring Boot. Os controllers HTTP recebem o JWT e encaminham a requisição ao serviço de análises. O repositório JDBC persiste usuários, casos e predições em H2. Cada predição grava um retrato da ficha, versão, resultado, principais fatores, autor e instante. Uma transação impede que a edição concorrente de um caso altere a entrada usada na execução.

O scikit-learn faz o treino offline. O script salva o Pipeline completo e exporta para Java o intercepto e os pesos da regressão logística (`coeficientes.json`). A aplicação lê esse artefato ao iniciar e calcula a probabilidade localmente. Assim, a demonstração roda em um único processo Java e também funciona sem o CSV. A explicação local compara a saída com a obtida ao substituir um atributo de cada vez por sua referência no treino.

| Configuração | Comportamento |
|---|---|
| `SRAG_BIND`, `SERVER_PORT` | Endereço e porta HTTP. Padrão local em 127.0.0.1 e 8080. |
| `SRAG_DB`, `SRAG_DB_PASSWORD` | URL JDBC H2 e senha. Para demonstração descartável, pode-se usar `jdbc:h2:mem:srag` e fornecer as senhas iniciais por ambiente. |
| `SRAG_OPERADOR_EMAIL`, `SRAG_GESTOR_EMAIL` | E-mails para provisionamento inicial. |
| `SRAG_OPERADOR_SENHA`, `SRAG_GESTOR_SENHA` | Definem a senha ao criar cada conta. Contas existentes mantêm seu hash BCrypt. |
| `SRAG_JWT_SECRET` | Segredo opcional de pelo menos 32 bytes. Na ausência, o processo gera uma chave aleatória e reiniciar encerra sessões. |

Após 5 falhas de login seguidas para o mesmo e-mail a partir do mesmo IP (ou 30 para o e-mail, somando todos os IPs), a API responde 429 por 5 minutos (controle em memória, reiniciado com o processo). As respostas incluem `Referrer-Policy: no-referrer` e `X-Content-Type-Options: nosniff`, e as listagens sem paginação retornam até 500 registros. A interface pagina histórico e auditoria em blocos de 20.

O operador consulta suas próprias análises. O gestor consulta também o histórico geral. A interface mantém os tokens em memória, renova o acesso enquanto a sessão estiver válida e revoga o refresh token ao sair. O gestor também pode consultar o painel, exportar a auditoria em CSV e administrar contas. A documentação de governança descreve minimização, acesso, retenção e as medidas adicionais previstas para hospedagem.

## Dados e reprodução

A edição oficial de 2026 contém **252.989 notificações e 194 colunas**. Usamos a UF de notificação apenas para recortar o Nordeste, onde havia 42.453 notificações e 39.837 hospitalizações confirmadas. Após as regras de seleção, 14.035 notificações compõem a coorte. A UF não é atributo do modelo, porque funcionaria como proxy do serviço de saúde. O dicionário usado foi `dicionario-de-dados-2019-a-2025.pdf`. [Extrato oficial de 23/11/2026](https://dadosabertos.saude.gov.br/dataset/srag-2019-a-2026/resource/20c49de3-ddc3-4b76-a942-1518eaae9c91)

**Fontes da base.** SIVEP-Gripe (SRAG 2019 a 2026), Ministério da Saúde, portal de dados abertos: [conjunto de dados](https://dadosabertos.saude.gov.br/dataset/srag-2019-a-2026), extrato de 23/11/2026 (arquivo `INFLUD26-23-11-2026.csv`), com o dicionário `dicionario-de-dados-2019-a-2025.pdf`. Quanto à licença, consultar os termos de uso na página do conjunto de dados. As bibliotecas e frameworks estão listados em Verificação.

Para reproduzir com Python 3.12 a partir da raiz do projeto:

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
$csv = Join-Path $env:USERPROFILE 'Downloads/INFLUD26-23-11-2026.csv'
.\.venv\Scripts\python.exe scripts/perfil_base.py $csv
.\.venv\Scripts\python.exe -m scripts.treinar $csv
```

Se precisar do arquivo original, use `python scripts/baixar_base.py data` e passe ao treino o CSV dessa pasta. O download verifica o SHA-256 da edição. O script de treino lê o CSV em blocos, gera os relatórios e atualiza os artefatos. O artefato canônico do modelo é o Pipeline do scikit-learn salvo em `modelo/pipeline.joblib`. O Java não carrega o joblib: ele lê `backend/src/main/resources/modelo/coeficientes.json` (intercepto e pesos da regressão logística) e calcula a probabilidade localmente. O teste `EquivalenciaPythonTest` confere o Java contra o Pipeline em 549 fichas (diferença máxima da ordem de 1e-16); depois de retreinar, regere a referência com `python -m scripts.gerar_equivalencia`. Reinicie o Spring depois de retreinar. Carregue o joblib somente de uma origem confiável e execute o Python a partir da raiz para resolver o módulo de transformação.

## Conformidade com a LGPD

Resumo. O detalhamento está em [docs/governanca.md](docs/governanca.md).

- **Finalidade.** Estudo acadêmico da internação em UTI durante a hospitalização e demonstração de uma ferramenta de apoio à regulação. A ficha da demonstração recebe somente casos fictícios.
- **Minimização.** A API recebe apenas faixa etária e seis sinais, sem nome, data de nascimento, número de notificação ou texto livre. A combinação de faixa e sinais ainda pode contribuir para identificação em unidades pequenas, por isso os arquivos de desenvolvimento e o histórico têm acesso controlado.
- **Base legal.** Proposta, a confirmar pela equipe: execução de estudo por instituição de ensino, com a base pública do Ministério da Saúde. A governança não fixa uma base legal formal.
- **Medidas.** Senhas com BCrypt, JWT com expiração de 30 minutos, escopo por usuário na consulta SQL, limite de tentativas de login e logs de acesso. Para hospedagem, TLS, criptografia de disco, backups e gestão de segredos são controles propostos para outro ambiente.
- **Retenção.** Até 30 dias após a avaliação final, com eliminação manual da cópia local e dos backups, registrada pelo custodiante.
- **Direitos do titular e revisão humana.** O botão **Solicitar revisão humana** marca a predição, e o gestor a identifica na auditoria. O parecer em até dois dias úteis é procedimento proposto, a confirmar pela equipe, e o encarregado seria o canal para dúvidas e solicitações (nome e contato a preencher pela equipe).

**Compromisso de não reidentificação.** O grupo declara que não tenta nem tentará reidentificar pessoas na base e usa os dados exclusivamente para este trabalho. O `NU_NOTIFIC` é lido só para conferir presença e unicidade das notificações e descartado em seguida, sem entrar nas variáveis do modelo (`scripts/treinar.py`).

## Resultados e documentação

A regressão logística alcançou AP média de **0,448** na validação cruzada, frente a **0,277** da referência e **0,425** da árvore. No teste final (2.807 notificações), identificou **703 de 777** pacientes que precisaram de UTI (sensibilidade 90,5%) com **1.442 falsos alertas** (precisão 32,8%; AUROC 0,70). As faixas Baixo, Médio e Alto tiveram 11,2%, 27,5% e 47,2% de UTI no teste. A discriminação é modesta: os sinais mais importantes são saturação e idade, e as doenças prévias acrescentam pouco. Isso limita o projeto à demonstração acadêmica e à priorização, não à decisão individual. O estudo cobre notificações do Nordeste em 2026. As estimativas dependem das práticas de notificação e da disponibilidade de leitos.

- [Model card com coorte, limiares, limitações e explicabilidade](docs/model-card.md)
- [Governança, catálogo, matriz de acesso e retenção](docs/governanca.md)
- [Análise de erros por subgrupo](docs/analise-de-erros.md) · [Busca de hiperparâmetros](docs/busca-hiperparametros.md) · [Contagens de k-anonimato](docs/k-anonimato.json)
- [Relatório de qualidade antes e depois](docs/qualidade.json)
- [Destino das 194 colunas](docs/destino-colunas.tsv)
- [Esquema de entrada da API](docs/esquema-entrada.json)
- [Metadados da versão e importância global dos atributos](backend/src/main/resources/modelo/metadados.json)

## Verificação

Com JDK 25 configurado, execute `backend\mvnw.cmd -f backend/pom.xml test` a partir da raiz. O teste abre um servidor real em porta aleatória e usa H2 em memória. Ele cobre autenticação, validação de ficha, isolamento por perfil e proprietário, alteração, arquivamento, histórico e revisão.

As fontes técnicas incluem [Spring Boot](https://docs.spring.io/spring-boot/), [Spring Security](https://docs.spring.io/spring-security/reference/), [Springdoc OpenAPI](https://springdoc.org/), [H2](https://h2database.com/), [Apache Maven](https://maven.apache.org/), [scikit-learn](https://scikit-learn.org/stable/), [pandas](https://pandas.pydata.org/), [NumPy](https://numpy.org/), [SciPy](https://scipy.org/) e [joblib](https://joblib.readthedocs.io/). Documentação da base: [Ministério da Saúde](https://dadosabertos.saude.gov.br/dataset/srag-2019-a-2026).

## Entrega acadêmica e uso de IA

O enunciado prevê entrega em 03/12/2026 e entrevistas em 04/12/2026, com submissão pela Plataforma A. O CSV bruto, o banco local e as credenciais ficam fora do versionamento. [Repositório público da equipe](https://github.com/zluisx/srag_ia).

**Declaração de uso de IA generativa**, conforme a Resolução nº 005/2026 (CONSUP) da UNIFSA. Foram usadas duas ferramentas:

- **Codex (OpenAI):** leitura do enunciado e do dicionário, diagnóstico da base, implementação e execução do treinamento, desenvolvimento da API e da interface, testes, documentação e demonstração.
- **Claude Code (Anthropic):** redesenho da interface, revisão de acessibilidade e de experiência de uso, auditoria dos requisitos contra o enunciado e correções de documentação e de código desta etapa.

O grupo revisou todo o material produzido com apoio dessas ferramentas e é capaz de explicar e defender cada decisão técnica, os números e o código na entrevista.

### Integrantes e contribuições

O git registra dois autores: Enzo Morais e José Luis Meneses (`git shortlog -sne HEAD`). Os demais integrantes e as contribuições de cada um serão preenchidos pela equipe.

| Integrante | Contribuição |
|---|---|
| Enzo Morais | a preencher pela equipe |
| José Luis Meneses | a preencher pela equipe |
| a preencher pela equipe | a preencher pela equipe |
| a preencher pela equipe | a preencher pela equipe |
| a preencher pela equipe | a preencher pela equipe |
| a preencher pela equipe | a preencher pela equipe |
