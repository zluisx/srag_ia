# Governança dos dados

## Escopo e responsáveis

A equipe usa o extrato público SIVEP-Gripe para a finalidade acadêmica de estudar a necessidade de UTI durante a internação por SRAG. A ficha de demonstração recebe casos fictícios. O projeto evita datas de nascimento, nomes, números de notificação e texto livre na API. Faixas etárias e sintomas ainda podem contribuir para identificação por combinação, especialmente em unidades pequenas. Os arquivos de desenvolvimento e o histórico precisam de acesso controlado.

Na simulação institucional, a direção hospitalar seria o Data Owner e responderia pela finalidade e pelo acesso. A vigilância epidemiológica seria Data Steward e manteria dicionário, regras e qualidade. A TI seria Data Custodian e manteria o ambiente, os backups e a recuperação. A instituição que define o tratamento seria a controladora, eventual prestador de hospedagem atuaria como operador conforme contrato, e o encarregado receberia dúvidas e solicitações. O perfil de aplicativo “operador” identifica quem cadastra casos; esse nome de perfil é distinto da função jurídica de operador.

## Catálogo dos campos utilizados

Origem comum: extrato nacional SIVEP-Gripe, edição de 23/11/2026, e dicionário oficial de 2019 a 2025 (a ficha de 2026 mantém os mesmos campos) entregues com o trabalho. A vigilância é responsável pela definição de todos os campos desta tabela. A última coluna mede percentual em branco nas 42.453 notificações do Nordeste antes do tratamento. Campo de saúde associado à pessoa na ficha é **pessoal sensível / restrito**. Idade, identificador e datas com potencial de vinculação são **pessoais / restritos** no contexto do registro. A UF serve apenas para recortar a região e **não é atributo do modelo**; isolada, é informação territorial **não pessoal / pública**. O vínculo com uma notificação permanece restrito.

| Campo | Descrição, tipo e domínio usado | Finalidade | Classe | % branco |
|---|---|---|---|---:|
| NU_NOTIFIC | Identificador textual da notificação | Conferir presença e unicidade antes de excluir o campo | Pessoal | 0,0 |
| SG_UF_NOT | Sigla da UF notificadora | Recorte das nove UFs nordestinas | Territorial | 0,0 |
| HOSPITAL | Categoria 1 sim, 2 não, 9 ignorado | Selecionar hospitalizações | Saúde | 3,8 |
| UTI | Categoria 1 sim, 2 não, 9 ignorado | Definir alvo observado com data de entrada | Saúde | 13,9 |
| DT_INTERNA | Data da admissão | Delimitar população de 2026 e momento da decisão | Pessoal | 8,9 |
| DT_ENTUTI | Data de entrada em UTI | Confirmar temporalidade do desfecho | Pessoal | 72,5 |
| DT_NOTIFIC | Data de notificação | Verificar disponibilidade da ficha | Pessoal | 0,0 |
| DT_SIN_PRI | Data dos primeiros sintomas | Verificar cronologia | Pessoal | 0,0 |
| NU_IDADE_N | Idade inteira, domínio aplicado por unidade | Gerar faixa etária para capturar diferenças observadas entre estágios da vida | Pessoal | 0,0 |
| TP_IDADE | Dias (1, 0–30), meses (2, 0–11), anos (3, 0–150) | Interpretar corretamente a idade informada | Pessoal | 0,0 |
| DISPNEIA | Categoria de sinal | Dificuldade respiratória referida | Saúde | 7,2 |
| DESC_RESP | Categoria de sinal | Desconforto respiratório registrado | Saúde | 8,2 |
| SATURACAO | Categoria de sinal | Indicação de saturação de oxigênio abaixo de 95% | Saúde | 15,2 |
| FEBRE | Categoria de sinal | Caracterizar manifestação febril na apresentação | Saúde | 7,9 |
| TOSSE | Categoria de sinal | Caracterizar manifestação respiratória na apresentação | Saúde | 5,6 |
| FADIGA | Categoria de sinal | Caracterizar comprometimento funcional relatado | Saúde | 22,2 |
| PUERPERA | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Puérpera | Saúde | 78,5 |
| CARDIOPATI | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Doença cardiovascular crônica | Saúde | 75,8 |
| HEMATOLOGI | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Doença hematológica crônica | Saúde | 78,3 |
| SIND_DOWN | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Síndrome de Down | Saúde | 78,2 |
| HEPATICA | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Doença hepática crônica | Saúde | 78,4 |
| ASMA | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Asma | Saúde | 76,9 |
| DIABETES | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Diabetes | Saúde | 76,8 |
| NEUROLOGIC | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Doença neurológica crônica | Saúde | 77,4 |
| PNEUMOPATI | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Outra pneumopatia crônica | Saúde | 77,7 |
| IMUNODEPRE | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Imunodeficiência ou imunodepressão | Saúde | 78,0 |
| RENAL | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Doença renal crônica | Saúde | 78,2 |
| OBESIDADE | Categoria 1 sim, 2 não, 9 ignorado. Só 1 conta como presença | Doença prévia: Obesidade | Saúde | 78,5 |

Para os seis sinais e as doze doenças prévias, a ficha usa 1 para sim, 2 para não e 9 para ignorado. O pipeline também converte vazio em ignorado. A API recebe a faixa etária já generalizada, os códigos dos sinais e os das doenças prévias. Nas doenças prévias, **ignorado e vazio contam como ausência**: cerca de 78% dos registros vêm em branco, o que reflete mais o preenchimento da ficha do que a saúde do paciente. Ela exige ao menos um sinal conhecido. A origem de uma resposta ignorada pode refletir a prática de preenchimento do serviço. O modelo pode explorar essa associação. Os percentuais após as regras e a proporção de ignorados estão no [relatório reproduzível](qualidade.json).

## Qualidade e rastreabilidade

- **Acurácia de domínio.** Verificar unidade e valor de idade, códigos de sinais e alvo. Os limites verificam plausibilidade. A confirmação clínica dependeria de fonte independente.
- **Completude.** Exigir alvo conhecido, idade válida, sinal conhecido e datas necessárias à coorte. Preservar desconhecimento nos campos opcionais.
- **Consistência.** Conferir unicidade por notificação e concordância entre UTI e a data de entrada. Uma pessoa pode gerar mais de uma notificação. A base aberta não permite demonstrar independência por pessoa.
- **Tempestividade.** Aceitar ficha notificada até o dia da admissão e sintomas iniciados até a notificação. O alvo é UTI em qualquer momento da internação; a cronologia confere apenas se a data de entrada em UTI é coerente. A aplicação coleta a faixa, os sinais e as doenças prévias no momento de preencher a ficha fictícia; não coleta datas individuais.
- **Linhagem.** CSV identificado por SHA-256 → seleção do Nordeste e regras do script → treino estratificado e pipeline → tabela de probabilidades e metadados → predição com versão, entrada, resultado, pessoa solicitante e hora. A versão do modelo deriva da origem e do conteúdo da tabela e dos limiares. A lista das 194 colunas e seu destino acompanha o [inventário](destino-colunas.tsv).

## Acesso, segurança e retenção

| Recurso | Operador | Gestor/auditor |
|---|---|---|
| Criar, editar, arquivar, prever e solicitar revisão | Próprios registros | Próprios registros |
| Histórico e detalhes | Próprias predições | Todas pela auditoria |
| Filtros gerais e pedidos de revisão | Sem acesso | Consulta |
| Criar usuários, alterar perfil e ativar ou desativar contas | Sem acesso | Permitido, exceto sobre a própria conta |
| Model card, transparência e privacidade na aplicação | Consulta | Consulta |

A API aplica escopo de usuário na consulta SQL, senhas com BCrypt e JWT assinado com expiração de 30 minutos. O token fica na memória da página. O banco é relacional, com chaves estrangeiras e transação para fixar entrada e resultado a cada execução. Arquivar uma ficha preserva as predições já feitas. A desativação de uma conta e a troca de perfil invalidam imediatamente o token já emitido, pois cada requisição confere a conta no banco. Os logs de acesso da aplicação registram rota, método, identificador interno e status. A demonstração escuta no endereço local. Para hospedagem, a instituição precisaria configurar TLS, criptografia de disco e backups, restrições de acesso ao servidor, gestão de segredos e monitoramento de exportações. São controles propostos para outro ambiente.

A retenção escolhida para a demonstração vai até 30 dias após a avaliação final. O custodiante deve eliminar a cópia local e os backups nesse prazo, registrando a conclusão. A eliminação é operacional e manual. Durante a demonstração, clicar em “Solicitar revisão humana” marca a predição. O gestor identifica os pedidos pela auditoria e encaminha à equipe responsável. Como procedimento proposto, o responsável examina a ficha e comunica o parecer ao solicitante em até dois dias úteis, registrando o parecer em protocolo institucional. A interface registra a solicitação; o parecer e o prazo dependem desse procedimento externo.

A finalidade, a necessidade de cada campo e os controles acima orientam o desenho do demonstrador. Referência normativa do trabalho: [Lei Geral de Proteção de Dados Pessoais](https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2018/lei/l13709.htm).
