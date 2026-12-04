# Governança dos dados

Este documento descreve como o projeto trata os dados do extrato SIVEP-Gripe e da aplicação. O que está implementado no código aparece como **implementado**. O que é sugestão da equipe aparece como **proposta, a confirmar pela equipe**. Nada marcado como proposta funciona hoje.

## Índice

1. [Escopo](#escopo)
2. [Papéis e responsabilidades](#papéis-e-responsabilidades)
3. [Catálogo e classificação dos campos](#catálogo-e-classificação-dos-campos)
4. [Proteção de dados pessoais e quase-identificadores](#proteção-de-dados-pessoais-e-quase-identificadores)
5. [Qualidade](#qualidade)
6. [Linhagem](#linhagem)
7. [Acesso, controles de segurança e retenção](#acesso-controles-de-segurança-e-retenção)
8. [Direitos do titular e revisão de decisão automatizada](#direitos-do-titular-e-revisão-de-decisão-automatizada)

Documentos relacionados: [dicionário de dados](dicionario-de-dados.md), [linhagem](linhagem.md), [destino das 194 colunas](destino-colunas.tsv) e [relatório de qualidade](qualidade.json).

## Escopo

A equipe usa o extrato público SIVEP-Gripe para a finalidade acadêmica de estudar a necessidade de UTI durante a internação por SRAG. A ficha de demonstração recebe casos fictícios. O projeto evita datas de nascimento, nomes, números de notificação e texto livre na API. Faixas etárias, sintomas e doenças prévias ainda podem contribuir para identificação por combinação, especialmente em unidades pequenas (análise na seção 4). Os arquivos de desenvolvimento e o histórico precisam de acesso controlado.

## Papéis e responsabilidades

Na simulação institucional, os papéis abaixo são atribuídos a funções de um hospital. Na simulação, cada papel foi atribuído a um integrante da equipe, por decisão do grupo em 03/12/2026.

| Papel | Responsabilidades | Função no hospital | Integrante responsável |
|---|---|---|---|
| Data Owner | Define a finalidade do uso, autoriza quem acessa e aprova a classificação dos dados | | Função no hospital | Integrante responsDireção hospitalar | José Luis Meneses (joseluisbr011@gmail.com) |
| Data Steward | Mantém o dicionário, as regras de qualidade e a linhagem. Analisa os pedidos de revisão de predição | Vigilância epidemiológica | João Victor Vilarinho (jvvilarinho09@gmail.com) |
| Data Custodian | Mantém ambiente, backups, recuperação, controle de acesso ao servidor e eliminação ao fim da retenção | TI | Enzo Morais (enzomorais367@gmail.com) |
| Controlador | Decide as finalidades e os meios do tratamento e responde perante o titular e a autoridade | Instituição que define o tratamento | José Luis Meneses (joseluisbr011@gmail.com) |
| Operador (LGPD) | Trata dados em nome do controlador, conforme contrato | Eventual prestador de hospedagem | Yasmin Moreira (moreirayasmin267@gmail.com) |
| Encarregado | Recebe solicitações de titulares e comunicações da autoridade, orienta a equipe e acompanha pedidos de revisão | Pessoa a ser indicada pelo controlador | Thayanne Oliveira (oliveirathayanne438@gmail.com) |

O perfil de aplicativo "operador" identifica quem cadastra casos. Esse nome de perfil é distinto da função jurídica de operador. Na aplicação existem só dois perfis, OPERADOR e GESTOR. Os demais papéis atuam fora da aplicação.

## Catálogo e classificação dos campos

O [dicionário de dados](dicionario-de-dados.md) traz, para cada um dos 28 campos, descrição, tipo, origem, valores válidos, responsável e percentual em branco antes e depois das regras (lidos de [qualidade.json](qualidade.json)). A tabela abaixo classifica cada campo em duas dimensões independentes.

- **LGPD:** pessoal, pessoal sensível ou não pessoal. Dado de saúde é dado pessoal sensível (art. 5, II, da Lei 13.709/2018).
- **Confidencialidade:** público, interno, confidencial ou restrito.

<!-- catalogo:inicio -->
| Campo | LGPD | Confidencialidade | Justificativa quando não é óbvio |
|---|---|---|---|
| NU_NOTIFIC | Pessoal | Restrito | Liga a ficha a uma notificação e, por ela, a uma pessoa. Só é usado para checar unicidade |
| SG_UF_NOT | Não pessoal (isolada) | Público | Informação territorial ampla. Em combinação com outros campos entra na análise de quase-identificadores |
| HOSPITAL | Pessoal sensível | Restrito | Dado de saúde associado à ficha |
| UTI | Pessoal sensível | Restrito | Dado de saúde e alvo do modelo |
| DT_INTERNA | Pessoal sensível | Restrito | Data de evento de saúde. Datas completas aumentam muito a chance de reidentificação |
| DT_ENTUTI | Pessoal sensível | Restrito | Data de evento de saúde ligada ao desfecho. Usada só para checar a cronologia |
| DT_NOTIFIC | Pessoal | Confidencial | Data administrativa. Vira informação de saúde quando está junto da ficha |
| DT_SIN_PRI | Pessoal sensível | Restrito | Data de início de sintomas, dado de saúde |
| NU_IDADE_N | Pessoal | Restrito | Idade exata é identificador indireto; entra no modelo só como faixa |
| TP_IDADE | Pessoal | Restrito | Só tem sentido junto de NU_IDADE_N |
| DISPNEIA, DESC_RESP, SATURACAO, FEBRE, TOSSE, FADIGA | Pessoal sensível | Restrito | Sinal clínico de cada pessoa. Entrada do modelo |
| CARDIOPATI, HEMATOLOGI, HEPATICA, ASMA, DIABETES, NEUROLOGIC, PNEUMOPATI, IMUNODEPRE, RENAL, OBESIDADE | Pessoal sensível | Restrito | Dado de saúde (história clínica). Entrada do modelo; a ausência de registro não é negação da doença |
| PUERPERA | Pessoal sensível | Restrito | Condição restrita a um grupo pequeno; combinada com a faixa etária pode apontar uma pessoa |
| SIND_DOWN | Pessoal sensível | Restrito | Condição rara; combinada com a faixa etária pode apontar uma pessoa |
| idade (faixa, atributo derivado enviado à API) | Pessoal | Confidencial | A generalização em 7 faixas reduz o poder de identificação, mas a faixa ainda descreve uma pessoa |
| Coeficientes da regressão (`coeficientes.json`) e metadados | Não pessoal | Interno | Agregado do modelo, sem registro individual. Não contém linha da base |
<!-- catalogo:fim -->

A coluna de confidencialidade é uma proposta de classificação, a ser aprovada pelo Data Owner.

## Proteção de dados pessoais e quase-identificadores

**Identificação isolada.** O extrato público já não traz nome, CPF nem endereço. NU_NOTIFIC e a data de nascimento (DT_NASC) são os identificadores diretos ou quase diretos. DT_NASC não é lida pelo pipeline (consta no inventário como excluída). NU_NOTIFIC é lido só para deduplicar e não chega ao modelo nem à API.

**Identificação combinada.** Uma pessoa pode ser reconhecida pela combinação de atributos que, isolados, parecem inofensivos. A tabela lista cada atributo ou combinação, o motivo, a medida aplicada e a justificativa de manter.

| Atributo ou combinação | Por que pode identificar | Medida aplicada | Justificativa de manter |
|---|---|---|---|
| NU_NOTIFIC | Identificador da notificação | Lido só para deduplicar, excluído antes do modelo, ausente da API (implementado) | Sem ele não há como garantir uma ficha por notificação |
| DT_NASC | Combinada com UF, identifica | Não lida pelo pipeline (implementado) | Não é mantida. A idade agrupada basta |
| NU_IDADE_N e TP_IDADE | Idade exata reduz o conjunto de candidatos | Generalizadas em 7 faixas antes do modelo e da API (implementado) | A idade é o principal fator de risco observado e a faixa preserva essa diferença |
| DT_INTERNA, DT_ENTUTI, DT_NOTIFIC, DT_SIN_PRI | Datas completas combinadas com UF apontam um evento | Usadas só para montar a coorte e checar cronologia. Fora do modelo e da API (implementado) | Necessárias para evitar vazamento de informação futura no treino |
| SG_UF_NOT | Unidades pequenas têm poucos casos | Usada só no recorte do Nordeste. Fora do modelo e da API (implementado) | Define a população do estudo |
| Seis sinais | Combinações raras de sinais descrevem um quadro clínico específico | Domínio restrito a 1, 2 ou 9. Sem texto livre. Exigido ao menos um sinal conhecido (implementado) | São as entradas do modelo e a finalidade do trabalho |
| Doze doenças prévias | Condições raras (por exemplo, síndrome de Down e puérpera) combinadas com a faixa etária apontam um grupo pequeno | Domínio 1, 2 ou 9 sem texto livre; só o código 1 conta como presença. Sem localização na entrada (implementado) | Dado de saúde sensível. Ver "Necessidade das doenças prévias" abaixo: o ganho medido é pequeno |
| Faixa etária, seis sinais e doze doenças prévias | A combinação pode ser rara. Há 20.901.888 combinações efetivas (7 faixas, 3 códigos para cada um dos 6 sinais e 2 estados para cada uma das 12 doenças) | A API aceita só a faixa, os sinais e as doenças prévias e rejeita campo extra. O repositório publica somente os coeficientes do modelo, sem linhas da base (implementado) | É a menor entrada que o modelo oficial usa |
| Faixa, sinais, UF e datas, se alguém cruzar com fonte externa | Reidentificação por cruzamento | O CSV bruto não é versionado (`.gitignore`). O acesso aos arquivos de desenvolvimento é controlado pelo custodiante (proposta) | A base é pública, e o cuidado vale para o que a equipe gera a partir dela |

**Pseudonimização.** Não se aplica: o sistema não guarda identificador de paciente. `NU_NOTIFIC` é lido só para deduplicar e descartado antes do modelo; a API não recebe nem grava nome, documento ou data de nascimento. Como não há identificador mantido para pseudonimizar, a proteção vem de remoção, generalização (faixas etárias) e agrupamento.

**K-anonimato na coorte.** As 14.035 fichas formam 2.513 combinações observadas de faixa etária, seis sinais e doze doenças prévias (as entradas do modelo). **1.573 fichas (11,2%) são únicas (k = 1)** e 3.130 (22,301%) estão em grupos com menos de cinco. Sem as doenças prévias (faixa e seis sinais), esse valor é 6,569%: as doenças prévias são o que mais aumenta a raridade. O resultado mede raridade dentro do extrato público, que já é anônimo e não é republicado: o repositório não contém linhas da base, só agregados e coeficientes, e a demonstração usa fichas fictícias. Isso não elimina o risco de cruzamento com fonte externa, e por isso a medida fica registrada como limitação. O relatório contém apenas contagens agregadas. [Distribuições de k](k-anonimato.json) · [Script de reprodução](../scripts/calcular_k.py)

**Necessidade das doenças prévias (LGPD, art. 6º, III).** O script `scripts/ganho_comorbidades.py` treina a regressão logística com e sem as doze doenças prévias, na mesma coorte e na mesma divisão ([ganho-comorbidades.json](ganho-comorbidades.json)). Na validação cruzada, a AUROC passa de 0,6952 para 0,7020 (+0,0068) e a AP de 0,4413 para 0,4479 (+0,0066). No teste, a AUROC vai de 0,6935 para 0,6989 (+0,0054) e a AP praticamente não muda (0,4337 para 0,4343). O ganho é **pequeno**. A equipe manteve as doenças prévias por relevância clínica (são fatores de risco conhecidos para gravidade e aparecem como explicação local compreensível, como cardiopatia ou diabetes), mas reconhece que o princípio da necessidade fica sob tensão: um modelo só com idade e sinais é quase equivalente e coleta menos dado sensível. A retirada das doenças prévias é a alternativa de minimização e deve ser uma decisão do Data Owner. **Decisão (03/12/2026):** o grupo, no papel de Data Owner, manteve as doze doenças prévias pela relevância clínica e pela explicação local compreensível, ciente de que o ganho é pequeno. A retirada fica registrada como alternativa de minimização para um uso real.

## Qualidade

As regras abaixo estão no código. O relatório antes e depois está em [qualidade.json](qualidade.json), gerado por `python -m scripts.treinar`.

| Regra | Dimensão | Onde é aplicada |
|---|---|---|
| NU_NOTIFIC presente e sem repetição | Consistência | Script de treino (`treinar.py`) |
| Hospitalização igual a 1 | Completude | Script de treino |
| UTI igual a 1 ou 2 (alvo conhecido) | Completude | Script de treino |
| Admissão no ano do estudo (2026) | Tempestividade | Script de treino |
| Sintomas até a notificação e notificação até a admissão | Consistência e tempestividade | Script de treino |
| UTI 2 sem data de entrada; UTI 1 com data de entrada, quando informada, não anterior à admissão | Consistência | Script de treino |
| Idade inteira dentro do limite da unidade (30 dias, 11 meses, 150 anos) | Acurácia | Script de treino (`atributos.categorizar` também lança erro) |
| Sinais com código 1, 2 ou 9 e ao menos um conhecido | Acurácia e completude | Script de treino e API (`Modelo.validar`) |
| Faixa de idade entre 0 e 6 | Acurácia | API |

- **Acurácia de domínio.** Verificar unidade e valor de idade, códigos de sinais e alvo. Os limites verificam plausibilidade. A confirmação clínica dependeria de fonte independente.
- **Completude.** Exigir alvo conhecido, idade válida, sinal conhecido e datas necessárias à coorte. Preservar desconhecimento nos campos opcionais.
- **Consistência.** Conferir unicidade por notificação e concordância entre UTI e a data de entrada. Uma pessoa pode gerar mais de uma notificação. A base aberta não permite demonstrar independência por pessoa.
- **Tempestividade.** Aceitar ficha notificada até o dia da admissão e sintomas iniciados até a notificação. O alvo é UTI em qualquer momento da internação; a cronologia confere apenas se a data de entrada em UTI é coerente. A aplicação coleta a faixa, os sinais e as doenças prévias no momento de preencher a ficha fictícia; não coleta datas individuais.

As regras do funil da coorte têm teste automático em `tests/test_coorte.py`: cada regra recebe uma ficha fictícia que a quebra e o teste confere que só a ficha válida chega ao fim. Os testes de Java cobrem as entradas inválidas da API.

## Linhagem

O [diagrama de linhagem](linhagem.md) mostra as cinco etapas, do CSV bruto até a predição gravada, com o identificador de cada uma: SHA-256 da base, contagens por regra em `qualidade.json`, versão `uti-dcbf6670de2e` do modelo e a coluna `versao` da tabela `predicoes`. O arquivo tratado não é gravado nem tem hash próprio, e o commit do script não entra na versão. Esses dois pontos estão marcados como propostos no documento.

## Acesso, controles de segurança e retenção

### Matriz de papéis por recurso

Os quatro papéis de governança estão nas colunas. Operador e Gestor correspondem aos perfis da aplicação. Equipe de dados e Custodiante não têm perfil na aplicação, então a coluna mostra o que fazem fora dela.

| Recurso | Operador | Gestor | Equipe de dados | Custodiante |
|---|---|---|---|---|
| Predição (criar, editar, arquivar ficha e executar o modelo) | Próprios registros | Próprios registros | Sem acesso à aplicação em uso real. Treina e testa com a base pública | Sem uso funcional |
| Histórico próprio | Sim | Sim | Não | Não |
| Histórico geral | Não (a API devolve 403) | Sim, pela auditoria, com filtros e limite de 500 registros | Não | Acesso técnico ao banco, se tiver acesso ao servidor. A aplicação não controla esse acesso |
| Auditoria e pedidos de revisão | Não | Sim | Não | Não |
| Model card e transparência | Consulta | Consulta | Mantém o conteúdo no repositório | Consulta |
| Documentação da API (Swagger) | Rotas fora de `/api` não exigem token pela regra de acesso atual | Idem | Idem | Idem |

### Controles

| Controle | Status | O que existe de fato |
|---|---|---|
| Criptografia em trânsito (TLS) | **Proposto** | A aplicação não termina HTTPS. Não há configuração de TLS em `application.properties`. Por padrão escuta só em 127.0.0.1 (`SRAG_BIND`). Para hospedagem seria preciso proxy reverso ou configuração de TLS |
| Criptografia em repouso | **Proposto** | O banco H2 fica em arquivo local (`./data/srag`) com usuário `sa` e senha vazia por padrão (`SRAG_DB_PASSWORD`). O arquivo não é cifrado. Propostas: criptografia de disco, senha obrigatória no banco e backups cifrados |
| Proteção de credenciais | Implementado | Senhas com BCrypt (custo 12). JWT assinado com HS256 e validade de 30 minutos. O JWT é assinado, não cifrado: o conteúdo é legível. Se `SRAG_JWT_SECRET` não for definido, o segredo é aleatório a cada partida |
| Bloqueio de tentativas de login | Implementado | 5 falhas do mesmo e-mail a partir do mesmo IP bloqueiam esse par por 5 minutos (resposta 429). Somando todos os IPs, 30 falhas bloqueiam o e-mail pelo mesmo tempo. Assim, errar a senha de outra pessoa só tranca o próprio IP, e a tentativa distribuída por muitos IPs ainda esbarra no teto por conta. O controle é em memória, limitado a 10.000 registros por tabela, e some ao reiniciar |
| Escopo por usuário | Implementado | A consulta SQL filtra por usuário. A auditoria só aceita o perfil GESTOR |
| Registro de acessos | Implementado, com limites | O log `srag.acesso` grava usuário (identificador interno), método, rota e status de cada chamada a `/api`. A tabela `predicoes` guarda quem executou, quando e a entrada. O log não grava qual registro foi consultado, nem filtros, nem IP. Destino e retenção dos logs não estão definidos (proposta: o custodiante define) |
| DLP (prevenção de vazamento de dados) | **Proposto** | Não há ferramenta de DLP. Medidas preventivas que existem: entrada mínima e sem texto livre, escopo por usuário, limite de 500 registros nas listagens e exportação auditada de até 10.000 predições por solicitação, exclusiva do gestor. Propostas: alerta para consultas amplas na auditoria, revisão periódica dos logs e varredura de identificadores nos arquivos gerados |

A demonstração escuta no endereço local. Para hospedagem, a instituição precisaria configurar TLS, criptografia de disco e backups, restrições de acesso ao servidor, gestão de segredos e monitoramento de exportações. São controles propostos para outro ambiente. Arquivar uma ficha preserva as predições já feitas.

### Retenção das predições

A retenção escolhida para a demonstração vai até 30 dias após a avaliação final do trabalho. A justificativa é que os dados são fictícios e a finalidade é acadêmica, então não há motivo para guardar além da avaliação. Nesse prazo o custodiante elimina a cópia local do banco e os backups e registra a conclusão. A eliminação é manual, não há rotina automática, e arquivar uma ficha não apaga as predições.

Para uso real, o prazo é **proposta, a confirmar pela equipe**: o Data Owner define, conforme a tabela de temporalidade da instituição, por quanto tempo as predições servem à auditoria e à revisão. Depois disso elas seriam eliminadas ou anonimizadas.

## Direitos do titular e revisão de decisão automatizada

**Limite importante.** A ficha da aplicação não guarda nome nem identificador do paciente. Localizar os dados de um titular depende de quem cadastrou o caso e de um identificador mantido fora do sistema. Por isso o atendimento passa pelo encarregado e pelo responsável do caso.

Prazos abaixo foram **adotados pela equipe** em 03/12/2026. A lei prevê resposta imediata em formato simplificado ou declaração completa em até 15 dias para confirmação e acesso (art. 19 da Lei 13.709/2018). A equipe adotou 15 dias para todos os pedidos.

| Direito do titular | Como o sistema atende hoje | Canal (proposta) | Responsável (proposta) | Prazo (adotado) |
|---|---|---|---|---|
| Confirmação e acesso | O operador consulta as próprias predições e fichas. Não há rota para o titular | Encarregado (Thayanne Oliveira, oliveirathayanne438@gmail.com) | Encarregado, com apoio da vigilância | 15 dias |
| Correção | O operador edita a ficha (`PUT /api/casos/{id}`) e executa nova predição. As predições antigas ficam preservadas | Encarregado | Operador do caso | 15 dias |
| Eliminação, anonimização ou bloqueio | O operador arquiva a ficha (exclusão lógica). Não há rota de eliminação física. O custodiante elimina o banco ao fim da retenção | Encarregado | Custodiante | 15 dias |
| Portabilidade | Não implementada. Não há exportação | Encarregado | Data Steward | 15 dias, formato a definir |
| Informação sobre tratamento e compartilhamento | A página Privacidade da aplicação descreve o tratamento. Não há compartilhamento com terceiros no código | Encarregado | Controlador | 15 dias |
| Revisão de decisão automatizada (art. 20) | Botão "Solicitar revisão humana" (detalhes abaixo) | Botão na aplicação e encarregado | Data Steward | 2 dias úteis |

### Revisão de decisão automatizada (art. 20)

O modelo apoia a decisão e não decide sozinho. Mesmo assim, o sistema oferece a revisão humana de cada predição.

- **Como funciona hoje (implementado).** O operador dono da predição clica em "Solicitar revisão humana". A API (`PUT /api/predicoes/{id}/revisao`) marca a coluna `revisao` da tabela `predicoes` como verdadeira. O gestor vê as predições marcadas na auditoria. **A predição guarda o indicador.** A trilha registra o instante, a predição e o solicitante. O parecer e a identificação do revisor ficam fora do sistema. O pedido parte do operador, não do titular.
- **Quem analisa (proposta).** Um profissional da vigilância epidemiológica (Data Steward), designado pela instituição. O gestor da aplicação encaminha o pedido, e o encarregado acompanha o prazo e informa o titular.
- **Prazo (adotado pela equipe).** Parecer em até 2 dias úteis.
- **Como registrar (proposta, não implementada).** Criar uma tabela de revisões com a predição, o solicitante, a data e hora do pedido, o analista, o parecer, o resultado (mantida ou alterada) e a data da decisão. Até lá, o parecer é registrado em protocolo institucional externo à aplicação.

Referência normativa do trabalho: [Lei Geral de Proteção de Dados Pessoais](https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2018/lei/l13709.htm).
