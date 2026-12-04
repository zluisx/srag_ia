# Roteiro de defesa

Material de estudo para a entrevista de 04/12/2026. **Todos os integrantes devem saber responder tudo**, não só a própria parte: a nota é individual e qualquer pessoa pode ser perguntada sobre qualquer parte. Todo número daqui vem de um arquivo do repositório ou de um comando executado (o arquivo de origem está entre parênteses).

## 1. Resumo de uma página por parte

### 1.1 IA (modelo)
- **Pergunta do modelo.** "O paciente internado por SRAG precisará de UTI?" Alvo: `UTI = 1` em algum momento da internação, inclusive no dia da admissão. Usuário: a central de regulação de leitos.
- **Dados.** SIVEP-Gripe, edição de 23/11/2026 (252.989 notificações, 194 colunas). Nordeste: 42.453; hospitalizações confirmadas: 39.837; admitidas em 2026 com alvo conhecido: 34.643. Depois de todas as regras sobram **14.035** (`qualidade.json`).
- **Divisão.** 80% treino (11.228; 3.109 com UTI) e 20% teste (2.807; 777 com UTI, 27,7%). Semente 42, divisão estratificada. O teste só é usado no fim.
- **Variáveis (19).** Faixa etária (7 faixas), seis sinais (dispneia, desconforto respiratório, saturação < 95%, febre, tosse, fadiga) e doze doenças prévias. Nada de nome, data ou localização.
- **Vazamento.** Das 194 colunas, 20 entram, 7 só definem a coorte ou o rótulo, **84 saem por vazamento ou por não existirem no momento da decisão** (desfecho, evolução, classificação final, exames, tratamento, datas de UTI) e 83 saem por minimização (`destino-colunas.tsv`, uma linha e um motivo por coluna).
- **Modelos comparados (AP na validação cruzada de 5 dobras).** Referência 0,277; árvore 0,425; regressão logística 0,448; com pesos balanceados 0,448; gradient boosting 0,451. Escolhida: **regressão logística (C = 3)**, a menos de 0,01 do melhor e exportável exatamente para o Java.
- **Limiar e faixas.** O erro mais custoso é o falso negativo. O alerta começa em 15,73%, o maior limiar que mantém sensibilidade ≥ 90% fora da dobra. A faixa alta começa em 44,07% (precisão de 50% fora da dobra).
- **Resultado no teste.** VP 703, FN 74, FP 1.442, VN 588. Sensibilidade 90,5% (IC 88,2% a 92,3%), precisão 32,8% (30,8% a 34,8%), AUROC 0,6989 (0,6773 a 0,7198). Taxa de UTI por faixa: baixo 11,2%, médio 27,5%, alto 47,2%.
- **Explicação.** Global: importância por permutação (saturação 0,101; idade 0,038). Local: em toda predição, até 5 fatores, calculados trocando cada resposta pela categoria de referência.
- **Honestidade.** Discriminação modesta: serve para priorizar grupos, não para decidir um paciente.

### 1.2 Governança de dados
- **Catálogo.** 28 campos lidos pelo pipeline, cada um com descrição, tipo, origem (item da ficha), valores válidos, responsável e % em branco antes e depois (`dicionario-de-dados.md`, gerado por `scripts/gerar_catalogo.py` a partir de `qualidade.json`).
- **Classificação em duas dimensões.** LGPD (pessoal, sensível, não pessoal) e confidencialidade (público, interno, confidencial, restrito). Dado de saúde é sensível e restrito (art. 5º, II).
- **Proteção.** Idade vira faixa; datas e UF só montam a coorte e ficam fora do modelo e da API; `NU_NOTIFIC` só deduplica; sem texto livre; a API rejeita campo extra. **Pseudonimização não se aplica** (não há identificador mantido).
- **K-anonimato (medido).** Com as entradas do modelo, 11,2% das fichas são únicas e **22,3% estão em grupos com menos de 5** (sem as doenças prévias seria 6,6%). A base já é pública e o repositório não republica linhas, mas o risco de cruzamento externo existe e está registrado.
- **Qualidade.** Acurácia, completude, consistência e tempestividade em código (`treinar.py`), relatório antes e depois (`qualidade.json`) e as mesmas regras na entrada da API (31 casos inválidos testados, todos 400 com mensagem clara).
- **Papéis.** Data Owner (direção hospitalar), Data Steward (vigilância), Data Custodian (TI), controlador, operador e encarregado, todos como proposta.
- **Segurança.** Matriz papéis × recursos verificada (68 combinações); senha com BCrypt; JWT de 30 minutos; registro de acessos; DLP e TLS como controles **propostos** para hospedagem.
- **Extras.** Linhagem em diagrama com versões (`linhagem.md`); art. 20 (revisão humana, parecer em até 2 dias úteis, procedimento proposto) e retenção de 30 dias com eliminação manual.

### 1.3 Back-end
- **Arquitetura.** Spring Boot 4, Java 25, em camadas e em pacotes separados (`br.edu.srag.*`): `controller` (`CasosController`, `AuditoriaController`, `UsuariosController`, `SessaoController`) só cuida de HTTP, validação e Swagger; `service` (`AnaliseService`, `ConsultaService`, `ModeloService`, `SessaoService`, `UsuarioService`, `TokenService`) concentra as regras de negócio e as transações; `repository` (`CasoRepository`, `UsuarioRepository`, `OperacaoRepository`) faz o acesso a dados com Spring Data JPA (`JpaRepository`) e JPQL parametrizado, sobre as entidades do pacote `entidade` (`UsuarioEntity`, `CasoEntity`, `PredicaoEntity`, `OperacaoEntity`, `RefreshTokenEntity`, ligadas por `@ManyToOne`); `modelo` (records de domínio, como `Caso`, `Predicao`, `Entrada`, `Resultado`, usados por todas as camadas), `config` (segurança, Swagger, cache, limites), `excecao` (erros de domínio e tradução para HTTP) e `util`. H2 em arquivo. Três entidades principais com PK e FK: `usuarios`, `casos`, `predicoes` (mais `operacoes_auditoria` e `refresh_tokens`).
- **Segurança.** Login por e-mail e senha, BCrypt (custo 12), JWT HS256 de 30 minutos, refresh token de uso único com detecção de reuso, conta desativada perde acesso na hora, 5 falhas por e-mail e IP → 429, limite geral de requisições, política de conteúdo (CSP), autorização verificada no back-end por perfil e por dono do registro.
- **Histórico.** Cada execução do modelo gera uma linha nova em `predicoes` (entrada, resultado com probabilidade, faixa e fatores, versão, usuário, instante). Nada é sobrescrito; o único campo que muda é `revisao` (pedido de revisão humana).
- **Extras presentes.** Paginação e filtros, refresh token, auditoria de operações, exclusão lógica, painel gerencial, exportação CSV, limite de requisições, cache (com justificativa do que entra), gestão de usuários e **61 testes automatizados**. Não há exportação em PDF.
- **Erros.** Formato único (RFC 7807), sem rastro de pilha. Swagger/OpenAPI com exemplos e indicação de autenticação.

### 1.4 Front-end
- **Telas.** Login, Nova análise (faixa, seis sinais, doze doenças prévias, com validação), Resultado (faixa em linguagem simples, fatores, taxa observada no teste, aviso de apoio à decisão e botão "Solicitar revisão humana"), Meus registros, Histórico, Auditoria (filtros por período, usuário e faixa; indica pedidos de revisão), Painel, Operações, Usuários, Transparência (model card para o usuário) e Privacidade.
- **Perfis.** O menu e as rotas respeitam o perfil, e o back-end confere de novo.
- **Qualidade.** Navegação por teclado, foco visível (inclusive no modo de alto contraste), link "Pular para o conteúdo". **0 violações** na auditoria automática (axe-core) em 13 telas, em desktop e celular, e nenhum erro de política de conteúdo.
- **Segurança.** Token só na memória da página; fonte servida localmente; nenhum recurso externo.

## 2. Perguntas prováveis e respostas curtas

**IA**
1. **Por que esse alvo?** É a pergunta do enunciado: o paciente internado precisará de UTI? Inclui quem entra na UTI no dia da admissão. Uma versão anterior olhava só "UTI depois da admissão" e deixava de fora quem já entra na UTI.
2. **Qual erro é mais grave?** O falso negativo: quem precisará de UTI e não recebe alerta é um leito não antecipado. O falso positivo é um alerta e uma revisão a mais.
3. **Por que AP e não acurácia?** Com 27,7% de UTI, acertar "não" quase sempre já dá 72% de acurácia. A AP olha a classe de interesse.
4. **Como escolheram o limiar?** O maior que mantém sensibilidade ≥ 90% nas probabilidades fora da dobra do treino. No teste deu 90,5%.
5. **Como definiram baixo, médio e alto?** Baixo abaixo de 15,73%; alto a partir de 44,07% (onde a precisão fora da dobra chega a 50%); médio entre os dois. No teste a taxa de UTI sobe em ordem: 11,2%, 27,5%, 47,2%.
6. **Quais colunas vazam o alvo e por quê?** `DT_ENTUTI` e `DT_SAIDUTI` (datas do próprio desfecho), `EVOLUCAO`, `DT_EVOLUCA`, `CLASSI_FIN`, `CRITERIO`, `DT_ENCERRA` (retrospectivas), `SUPORT_VEN` (pode começar depois da admissão), exames e tratamentos (posteriores). 84 colunas no total.
7. **A `DT_ENTUTI` é usada?** Só para montar a coorte (conferir cronologia). Não é variável.
8. **Houve vazamento por pré-processamento?** Não: tudo está dentro do `Pipeline` e é ajustado só no treino. A validação cruzada refaz o ajuste em cada dobra.
9. **O teste foi usado para escolher algo?** Não. Modelo, C, limiar e faixas saem do treino e da validação cruzada. O teste é avaliado uma vez.
10. **Por que regressão logística e não gradient boosting?** O boosting teve AP 0,451 e a regressão 0,448: diferença de 0,003. A regressão é exportável exatamente para o Java e se explica melhor.
11. **Como tratam o desbalanceamento?** Prevalência de 27,7%, moderada. Testamos pesos balanceados e a AP foi a mesma (0,448). Mantivemos sem pesos e tratamos pela divisão estratificada, pela AP e pelo limiar.
12. **Como a explicação local funciona?** Para cada resposta, o Java troca por uma categoria de referência (a mais frequente no treino) e mostra quanto a probabilidade muda, em pontos percentuais. Mostra até 5.
13. **Isso é SHAP?** Não. É uma explicação por substituição, simples e exata para a regressão logística, e a limitação é que mede uma troca por vez.
14. **O Java dá o mesmo resultado do scikit-learn?** Sim. Teste `EquivalenciaPythonTest`: 549 fichas, diferença máxima 2,2e-16.
15. **Por que o Java não carrega o joblib?** Para rodar em um processo só, sem Python em execução. Ele lê o intercepto e os pesos (`coeficientes.json`).
16. **O modelo é bom?** É modesto: AUROC 0,70. Ordena grupos de risco, não separa bem um paciente. Por isso é apoio, com revisão humana.
17. **Qual a incerteza?** Com 777 positivos no teste: sensibilidade 88,2% a 92,3%; AUROC 0,677 a 0,720.

**Dados e governança**
18. **Por que só o Nordeste?** Recorte regional para manter uma coorte coerente; a UF não é variável (funcionaria como proxy do serviço de saúde).
19. **Por que a coorte caiu para 14.035?** O maior corte é a regra "notificação até a admissão" (de 34.643 para 14.086). Ela evita usar dados que podem ser posteriores à decisão.
20. **Isso enviesa a coorte?** Sim. Esse filtro retira 59,3% dos registros do ano, todos porque a notificação foi feita depois da internação. Os retirados têm mais UTI (37,1% contra 27,7%) e são mais velhos. O modelo vale para fichas notificadas até a admissão. Está no model card.
21. **O que é dado pessoal sensível aqui?** Sinais, doenças prévias, UTI, datas de saúde: dado de saúde (art. 5º, II).
22. **Quais atributos identificam alguém?** Sozinhos: `NU_NOTIFIC` e data de nascimento (esta nem é lida). Combinados: faixa, sinais e doenças prévias raras. Medimos: 22,3% das fichas estão em grupos com menos de 5.
23. **Por que manter as doenças prévias, que são sensíveis?** Honestamente: o ganho é pequeno (AUROC +0,005 no teste, +0,007 na validação cruzada). Mantivemos por relevância clínica e porque aparecem na explicação, mas a retirada seria a alternativa de minimização e deve ser decisão do Data Owner.
24. **Como garantem qualidade na API?** As mesmas regras viram validação: faixa 0 a 6, códigos 1/2/9, os seis sinais e as doze doenças obrigatórios, pelo menos um sinal conhecido, sem campo extra, tipos estritos.
25. **Quem é quem na governança?** Data Owner: direção hospitalar. Steward: vigilância epidemiológica. Custodian: TI. Controlador: a instituição. Operador: eventual hospedagem. Encarregado: a indicar. Tudo como proposta para uso real.
26. **Como atendem o art. 20?** Botão "Solicitar revisão humana": marca a predição e o gestor vê na auditoria. O parecer em até 2 dias úteis é procedimento proposto.
27. **Por quanto tempo guardam os dados?** 30 dias após a avaliação final, com eliminação manual registrada. Não há rotina automática no código.

**Back-end e segurança**
28. **Como guardam senha?** BCrypt, custo 12. O teste confere que o hash começa com `$2`.
29. **Como o JWT funciona aqui?** Assinado (HS256), 30 minutos, com o perfil. A cada requisição o banco confere se a conta está ativa e com o mesmo perfil, então desativar vale na hora.
30. **O que é o refresh token?** Um valor aleatório de uso único; o banco guarda só o hash. Se um token já usado reaparecer, todas as sessões do usuário são revogadas.
31. **Um operador acessa registro de outro?** Não: 404. Há teste dos dois lados (GET, PUT, DELETE, previsão e revisão).
32. **O que impede o operador de abrir a auditoria?** O back-end responde 403, não só o menu. A matriz foi testada em 68 combinações.
33. **O histórico pode ser alterado?** O resultado, a entrada, a faixa e a versão nunca. Só muda o indicador de revisão.
34. **E injeção de SQL?** Todos os filtros usam parâmetros; a ordenação só aceita colunas de uma lista fixa.
35. **Como vocês sabem que nada quebrou na integração?** 79 testes de backend (inclui testes de arquitetura e dos services isolados), 36 de scripts, auditoria de acessibilidade e uma comparação das respostas da API antes e depois (mesmos códigos HTTP nas 27 chamadas).

## 3. Os 10 pontos mais vulneráveis

| # | Ponto | Pergunta provável | Resposta honesta |
|---|---|---|---|
| 1 | **Só duas pessoas têm commits** | "Quem fez o quê?" | O histórico mostra Enzo e José Luis. Os demais devem ter commits próprios antes de 03/12 (README, revisão de documentos, testes, este roteiro) e saber explicar tudo. É o risco mais grave para a nota individual. |
| 2 | **Doenças prévias: ganho pequeno, dado sensível** | "Por que coletar 12 dados de saúde para +0,005 de AUROC?" | Foi decisão de manter por relevância clínica, mas o ganho medido é pequeno e a retirada é a alternativa de minimização. Os números estão em `ganho-comorbidades.json`. |
| 3 | **Filtro de cronologia retira 59% dos registros** | "Seu modelo vale para quem?" | Para fichas notificadas até a admissão. Quem foi notificado depois tem mais UTI (37% × 28%) e o modelo pode subestimar o risco. |
| 4 | **Discriminação modesta** | "O modelo é útil?" | AUROC 0,70, precisão 33% e 76% dos pacientes alertados: ajuda a ordenar a prioridade, não a decidir. Sempre com revisão humana. |
| 5 | **K-anonimato baixo** | "Dá para reidentificar?" | 11,2% das fichas são únicas e 22,3% estão em grupos < 5. A base é pública e o repositório não republica linhas, mas o risco de cruzamento existe. |
| 6 | **Base INFLUD26 em vez da INFLUD25** | "É o extrato que a professora entregou?" | O modelo oficial foi treinado na edição de 2026 (SHA-256 conferido). Confirmar com a professora antes da entrevista que a edição é aceita. **NÃO VERIFICADO.** |
| 7 | **Ano parcial (extrato de 23/11)** | "Desfechos recentes estão completos?" | A taxa de UTI não cai nos últimos meses, mas 2 registros têm admissão em dezembro (depois da data do extrato): erro de preenchimento que mantivemos. |
| 8 | **Versão do modelo muda entre máquinas** | "Por que o `versao` é diferente no meu computador?" | É um hash dos valores completos: coeficientes diferem na 11ª casa decimal conforme a biblioteca. O teste de equivalência mostra que o Java reproduz o joblib com diferença de 1e-16. O joblib só carrega com o scikit-learn fixado (1.7.2). |
| 9 | **Sinais sem horário** | "Os sinais foram registrados antes da decisão de UTI?" | A base não informa. No mesmo dia da admissão isso é indeterminado. Está nas limitações. |
| 10 | **Controles só propostos** | "Tem DLP? TLS? Retenção automática?" | Não. DLP, TLS, criptografia de disco e eliminação automática são propostas para hospedagem; hoje a retenção é manual. O Swagger fica aberto na demonstração. |

## 4. Decisões-chave

| Decisão | Alternativa descartada | Por que |
|---|---|---|
| Alvo: UTI em qualquer momento da internação | UTI só depois da admissão | Responde à pergunta do enunciado e não exclui quem já entra na UTI |
| Regressão logística | Gradient boosting (+0,003 de AP) | Exportável exatamente, explicação direta, diferença desprezível |
| Inferência no Java por coeficientes | Tabela das combinações; microsserviço Python | A tabela não escala com 12 doenças; o microsserviço exigiria um segundo processo |
| Limiar por sensibilidade ≥ 90% | Limiar por F1 ou 0,5 | O falso negativo é o erro mais custoso |
| Sem UF como variável | Incluir a UF | Funcionava como proxy do serviço de saúde |
| Doença prévia ausente = "não" | Tratar ausência como categoria | 78% em branco: o branco reflete preenchimento, não o paciente |
| Sem pesos de classe | `class_weight="balanced"` | AP igual (0,448); prevalência moderada |
| JWT curto + refresh de uso único | Token longo | Reduz o dano de um roubo e permite desativar a conta |
| Exclusão lógica | Apagar linhas | Preserva histórico e auditoria |
| Fonte e recursos locais | Google Fonts/CDN | Dados de saúde: sem requisição de terceiros; política de conteúdo restritiva |
| Catálogo gerado por código | Texto escrito à mão | Os números nunca divergem dos metadados (há testes) |
| Merge da branch do José | Cherry-pick | Preserva a autoria dos commits dele |

## 5. Nota estimada (autoavaliação, não promessa)

Estimativa interna segundo as tabelas da Seção 10 do enunciado; quem dá a nota é o professor.

**Inteligência Artificial**

| Critério | Pontos | Estimativa | Observação |
|---|---:|---:|---|
| Definição do problema e métrica | 0,5 | 0,5 | Model card traz alvo, usuário, erro mais custoso e métrica |
| Vazamento | 1,5 | 1,3 a 1,5 | Motivo por coluna; limitação dos sinais sem horário declarada |
| Pipeline | 1,0 | 1,0 | `Pipeline` + `ColumnTransformer`, joblib recebe o formato original |
| Baseline, CV, teste | 1,0 | 1,0 | Referência + 4 modelos, CV estratificada de 5 dobras |
| Desbalanceamento, limiar, faixas | 0,5 | 0,5 | Pesos testados e justificados |
| Explicabilidade | 1,0 | 1,0 | Global e local em toda predição |
| Model card | 0,5 | 0,5 | Finalidade, dados, métricas, limitações, usos indevidos, versão |
| **Básico** | **6,0** | **5,8 a 6,0** | |
| Análise de erros / hiperparâmetros | +1,0 | +1,0 | `analise-erros.md`; `GridSearchCV` (C e árvore) |
| Entrevista | 4,0 | depende | Individual: ver pontos 1 a 3 acima |

**Governança de dados**

| Critério | Pontos | Estimativa | Observação |
|---|---:|---:|---|
| Catálogo e dicionário | 1,0 | 1,0 | 28 campos, todos os metadados pedidos |
| Classificação | 1,0 | 1,0 | Duas dimensões |
| Proteção | 1,5 | 1,2 a 1,4 | Necessidade das doenças prévias fica sob tensão (medida e declarada) |
| Qualidade | 1,0 | 1,0 | Em código, antes × depois e na API |
| Papéis | 0,5 | 0,5 | |
| Segurança e acesso | 1,0 | 0,9 a 1,0 | DLP e TLS apenas propostos |
| **Básico** | **6,0** | **5,6 a 5,9** | |
| Linhagem / direitos e retenção | +1,0 | +1,0 | |
| Entrevista | 4,0 | depende | |

**Back-end**

| Parte | Pontos | Estimativa | Observação |
|---|---:|---:|---|
| Requisitos obrigatórios (1 a 10) | — | todos atendidos | API, banco, CRUD, consultas, JWT/BCrypt, perfis, histórico, validação, Swagger, Git |
| Extras (11 a 20) | +1,0 | +1,0 | Todos, exceto PDF (o item pede CSV *ou* PDF) |
| Demais entregáveis | 4,0 | 3,5 a 4,0 | Depende do README completo (integrantes), do vídeo e do repositório com todos |
| Entrevista | 6,0 | depende | Individual |

## 6. Antes de 03/12 (ações humanas)

1. Cada integrante fazer commits reais e preencher sua linha na tabela do README.
2. Confirmar com a professora que a edição INFLUD26 é aceita.
3. Regravar o vídeo de até 10 minutos com o sistema final (a demonstração de 2 minutos abaixo serve de roteiro) e conferir a duração.
4. Se alguém usou outra ferramenta de IA generativa, declarar no README.
5. Decidir se mantêm as 12 doenças prévias (ponto 2).

## 7. Demonstração em 2 minutos
1. Login como operador. **Nova análise**: faixa 5 (60 a 79 anos), saturação "Sim", tosse "Sim", marcar diabetes.
2. **Salvar e analisar**: mostrar faixa, probabilidade, fatores, taxa observada no teste e o aviso de apoio à decisão. Clicar em **Solicitar revisão humana**.
3. **Meus registros**: editar a ficha e analisar de novo; em **Histórico** aparecem as duas execuções, cada uma com a própria entrada.
4. Sair, entrar como gestor: **Auditoria** com filtro por faixa e o pedido de revisão; **Painel**; **Usuários**; **Transparência** e **Privacidade**.
5. Tentar abrir a auditoria como operador: 403 (a proteção está no back-end).
