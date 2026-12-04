# Model card · necessidade de UTI na internação por SRAG

**Finalidade.** Apoio à priorização de pacientes pela central de regulação de leitos, nunca decisão automática: toda predição aceita pedido de revisão humana (LGPD, art. 20). Uso acadêmico, com fichas fictícias.

**Versão avaliada** `uti-dcbf6670de2e`. Regressão logística treinada em 01/12/2026 com o extrato oficial de 2026 (SHA-256 nos metadados). Usuário previsto para a demonstração: profissional da central de regulação. A pergunta é se um paciente internado por SRAG precisará de UTI em algum momento da internação (`UTI = 1`).

## Problema, usuário e erro mais custoso

- **Alvo.** O paciente internado por SRAG precisou de UTI em algum momento da internação (`UTI = 1`, inclusive no dia da admissão). A unidade de análise é a notificação.
- **Usuário.** A central de regulação de leitos e a gestão hospitalar, que em períodos de alta demanda precisam antecipar quem tende a precisar de leito de UTI.
- **Erro mais custoso: o falso negativo.** Um paciente que vai precisar de UTI e não recebe alerta é um leito que a central não antecipou, com risco de atraso no cuidado. O falso positivo custa um alerta a mais e uma revisão, um custo menor, mas não nulo: quando quase todos são alertados, a priorização deixa de ajudar.
- **Métrica principal.** A sensibilidade é uma **restrição**: o limiar de alerta é o maior que mantém sensibilidade de pelo menos 90% nas probabilidades fora da dobra (limiar 15,73%). Para comparar modelos e escolher hiperparâmetros usa-se a **precisão média (AP)**, porque ela olha só a classe de interesse e não se deixa enganar pela classe majoritária. AUROC e Brier são complementares. O custo desse limiar aparece no teste: 90,5% de sensibilidade com 32,8% de precisão.
- **Desbalanceamento.** A prevalência de UTI é de 27,7%, moderada. Foram comparados o modelo com e sem pesos balanceados nas classes: a AP na validação cruzada é a mesma (0,448 sem pesos e 0,448 com pesos). Por isso o modelo final não usa pesos e o desbalanceamento é tratado pela divisão estratificada, pela AP e pelo limiar escolhido por sensibilidade. As três faixas de risco (baixo, médio e alto) vêm de dois cortes: o de alerta e o ponto em que a precisão fora da dobra chega a 50%.

## População e atributos

Das 42.453 notificações do Nordeste, 14.035 atenderam aos critérios (contagem por etapa em [qualidade.json](qualidade.json)). O treino contém 11.228 notificações, 3.109 com UTI. O teste contém 2.807, 777 com UTI (prevalência 27,7%). Critérios: identificador único, hospitalização confirmada, alvo conhecido (1 ou 2), admissão em 2026, sintomas ≤ notificação ≤ admissão, cronologia de UTI coerente, idade válida, sinais válidos com ao menos um conhecido e códigos de doenças prévias válidos.

Atributos: faixa etária (7), seis sinais (dispneia, desconforto respiratório, saturação < 95%, febre, tosse, fadiga) e doze doenças prévias. **O estado não é atributo.** Testamos UF e ela elevava o desempenho por funcionar como proxy do serviço de saúde (por exemplo, a taxa de UTI varia muito entre estados), o que seria difícil de justificar. Nas doenças prévias, só o código "sim" conta como presença; "não" e "ignorado" são tratados como ausência, porque cerca de 78% dos registros vêm sem preenchimento.

<!-- vazamento:inicio -->
## Vazamento e destino das colunas

O extrato tem 194 colunas e todas têm destino e motivo em [destino-colunas.tsv](destino-colunas.tsv), gerado por regras de nome em `scripts/colunas.py`. 20 entram no pipeline, 7 só definem a coorte ou o rótulo, **84 são removidas por vazamento ou por não existirem no momento da decisão** e 83 por minimização (finalidade e necessidade, LGPD).

Removidas por vazamento ou indisponibilidade na admissão (revelam o desfecho, ocorrem depois da admissão ou são proxy de gravidade):

| Colunas | Exemplos | Motivo |
|---:|---|---|
| 50 | `DT_RAIOX`, `AMOSTRA`, `DT_COLETA`, `TP_AMOSTRA`, `OUT_AMOST` ... | Coleta, exame ou resultado laboratorial e de imagem. Posterior à admissão: o resultado não existe no momento da decisão. |
| 14 | `CLASSI_OUT`, `HISTO_VGM`, `DT_VGM`, `DT_RT_VGM`, `VG_OMS` ... | Classificação, investigação ou vigilância genômica. Posterior à admissão e retrospectiva, preenchida na investigação do caso. |
| 8 | `DT_ENTUTI`, `DT_SAIDUTI`, `SUPORT_VEN`, `CLASSI_FIN`, `CRITERIO` ... | **`DT_ENTUTI`**: Data do próprio desfecho, usada apenas na definição da coorte. **`DT_SAIDUTI`**: Só existe após o desfecho. **`SUPORT_VEN`**: Suporte pode iniciar após a admissão. **`CLASSI_FIN`**: Classificação final retrospectiva. **`CRITERIO`**: Critério de confirmação retrospectiva. **`EVOLUCAO`**: Resultado da internação. **`DT_EVOLUCA`**: Data do desfecho clínico. **`DT_ENCERRA`**: Encerramento da investigação. |
| 8 | `ANTIVIRAL`, `TP_ANTIVIR`, `OUT_ANTIV`, `DT_ANTIVIR`, `TRAT_COV` ... | Tratamento ou conduta. Posterior ou concomitante à admissão, portanto indisponível no momento da decisão. |
| 4 | `RAIOX_RES`, `RAIOX_OUT`, `TOMO_RES`, `TOMO_OUT` | Resultado de exame de imagem pedido após a avaliação clínica. Posterior à admissão e proxy da gravidade e da conduta, o que pode revelar o desfecho. |

Removidas por minimização (disponíveis na admissão, mas desnecessárias para a finalidade ou sensíveis):

| Colunas | Exemplos | Motivo |
|---:|---|---|
| 28 | `VACINA`, `DT_UT_DOSE`, `MAE_VAC`, `DT_VAC_MAE`, `M_AMAMENTA` ... | Histórico de vacinação. Fora do escopo mínimo: depende de conferência de cartão ou registro, costuma ser incompleto ou preenchido depois da admissão, e inclui datas, fabricantes e lotes sem valor preditivo claro. |
| 21 | `ID_REGIONA`, `CO_REGIONA`, `ID_MUNICIP`, `CO_MUN_NOT`, `ID_PAIS` ... | Geográfica ou de unidade de saúde. Conhecida na admissão, mas fora do escopo mínimo: o protótipo não usa localização, para limitar reidentificação e viés regional. |
| 12 | `CS_SEXO`, `COD_IDADE`, `CS_GESTANT`, `CS_RACA`, `CS_ETINIA` ... | Característica sociodemográfica conhecida na admissão, mas fora do escopo mínimo. Atributo sensível ou socioeconômico, sem justificativa clínica já validada para o alerta; evita proxy de discriminação. |
| 8 | `GARGANTA`, `DIARREIA`, `VOMITO`, `OUTRO_SIN`, `OUTRO_DES` ... | Sinal ou sintoma observável na admissão, mas fora do escopo mínimo de seis sinais. Candidato a versão futura, após avaliar disponibilidade à beira do leito. |
| 5 | `FATOR_RISC`, `OBES_IMC`, `OUT_MORBI`, `MORB_DESC`, `TABAG` | Comorbidade ou fator de risco fora das doze doenças prévias do modelo (resumo, texto livre, IMC, tabagismo ou 'outros'). Disponível na admissão, mas fora do escopo mínimo; o preenchimento pode ser retrospectivo. |
| 4 | `NOSOCOMIAL`, `AVE_SUINO`, `OUT_ANIM`, `SURTO_SG` | Contexto epidemiológico ou de exposição informado na notificação. Possível na admissão, mas fora do escopo mínimo e de preenchimento sujeito a revisão posterior. |
| 3 | `SEM_NOT`, `SEM_PRI`, `DT_DIGITA` | Administrativa ou de notificação. Semana epidemiológica derivada de datas já usadas na cronologia, ou data de digitação posterior à admissão; sem valor clínico para o alerta. |
| 1 | `DT_NASC` | Identificador indireto; idade agrupada basta. |
| 1 | `CO_DETEC` | Campo administrativo ou de vigilância, fora do escopo mínimo de idade e sinais na admissão. |

<!-- vazamento:fim -->

## Treinamento e escolha

Divisão estratificada 80/20 (semente 42) e cinco dobras estratificadas no treino. Cada candidato é um Pipeline (transformação, one-hot, classificador). Comparação pela precisão média (AP) por dobra; a regressão logística teve busca de hiperparâmetro (C) por GridSearchCV, e a grade é praticamente plana.

| Candidato | AP média na validação |
|---|---:|
| Referência (prevalência do treino) | 0,277 |
| Regressão logística (C = 3) | 0,448 |
| Regressão logística com pesos balanceados | 0,448 |
| Árvore de decisão | 0,425 |
| Gradient boosting | 0,451 |

A regressão logística foi escolhida por ficar a menos de 0,02 de AP do melhor modelo e poder ser exportada exatamente para o Java (intercepto e peso por categoria). O limiar de alerta (0,1573) é o maior que mantém sensibilidade ≥ 90% nas probabilidades fora da dobra. A faixa alta começa em 0,4407, onde a precisão fora da dobra chega a 50%.

## Teste final

| Indicador | Resultado |
|---|---:|
| Verdadeiros positivos / falsos negativos | 703 / 74 |
| Falsos positivos / verdadeiros negativos | 1.442 / 588 |
| Sensibilidade / precisão dos alertas | 90,5% / 32,8% |
| AP / AUROC | 0,434 / 0,699 |
| Brier | 0,181 |

| Faixa | Notificações | Com UTI | Taxa de UTI |
|---|---:|---:|---:|
| Baixo | 662 | 74 | 11,2% |
| Médio | 1.573 | 433 | 27,5% |
| Alto | 572 | 270 | 47,2% |

<!-- incerteza:inicio -->
**Incerteza.** Com 777 pacientes com UTI no teste, os intervalos de 95% são: sensibilidade 90,5% (88,2% a 92,3%), precisão 32,8% (30,8% a 34,8%), AUROC 0,6989 (0,6773 a 0,7198) e AP 0,4343 (0,4038 a 0,4724). Wilson para proporções e bootstrap de 1000 reamostragens para AUROC e AP ([incerteza-teste.json](incerteza-teste.json)).
<!-- incerteza:fim -->

A calibração por quintis é boa (probabilidade média próxima da taxa observada em todos). A discriminação, porém, é modesta (AUROC ≈ 0,70): o modelo ordena grupos de risco, mas não separa bem pacientes individuais. Ele serve como apoio à priorização, não à decisão de indicar, negar ou reservar um leito. O teste é interno, do mesmo período e região; faltam validação externa e prospectiva. O desfecho também reflete oferta de leitos e práticas locais. A [análise de erros](analise-erros.md) detalha desempenho por faixa etária, saturação e número de sinais conhecidos (por exemplo, a sensibilidade cai quando a saturação é ignorada e entre 80 anos ou mais).

## Limitações

- **Discriminação modesta.** AUROC 0,6989 no teste. O limiar de alerta marca 2.145 de 2.807 pacientes (76,4%), com precisão de 32,8% e sensibilidade de 90,5%. O modelo ordena grupos de risco, mas não separa bem pacientes individuais.
- **Seleção da coorte.** O filtro "sintomas e notificação até a admissão" retira 20.557 dos 34.643 registros de 2026 (59,3%), todos porque a notificação foi feita depois da internação. Os excluídos têm taxa de UTI maior (37,1% contra 27,7% nos mantidos) e são mais velhos. O modelo vale para fichas notificadas até a admissão e pode subestimar o risco nas demais ([vies-coorte.json](vies-coorte.json); `scripts/analisar_vies_coorte.py`).
- **Ano parcial.** O extrato é de 23/11/2026. A taxa de UTI por mês de admissão não cai nos últimos meses, mas 2 registros da coorte têm admissão em dezembro, depois da data do extrato: erro de preenchimento mantido por não afetar as regras do modelo.
- **Doenças prévias.** Cerca de três quartos da base está em branco nessas colunas e o treino trata ausência como "não". O ganho medido sobre o modelo sem elas é pequeno (AUROC +0,0054 no teste e +0,0068 na validação cruzada; [ganho-comorbidades.json](ganho-comorbidades.json)).
- **Validação.** Só teste interno ao Nordeste e a 2026. Faltam validação externa, avaliação prospectiva e calibração por hospital. Duas notificações da mesma pessoa não podem ser detectadas (não há CPF nem CNS no extrato).
- **Sinais sem horário.** A base não informa quando cada sinal foi registrado em relação à decisão de UTI.
- **Reprodutibilidade.** O treino é determinístico com as versões fixadas em `requirements.txt` (scikit-learn 1.7.2). O identificador da versão é um hash dos valores completos: em outra máquina pode mudar sem que o modelo mude na prática. O teste `EquivalenciaPythonTest` confere o Java contra o `pipeline.joblib`.

## Usos indevidos

Indicar ou negar um leito, reduzir a vigilância de um paciente, avaliar o desempenho de hospitais ou restringir cuidados com base na idade ficam **fora do uso pretendido**. Também são indevidos: usar a estimativa como decisão automática sem a equipe assistencial; aplicar o modelo a outra região, outro ano ou outra doença sem revalidar; tentar reidentificar pessoas da base; e apresentar a probabilidade como diagnóstico. A decisão de cuidado cabe à equipe assistencial.

## Explicações e integração

Importância por permutação no teste (queda de AP): saturação (0,101), faixa etária (0,038) e desconforto respiratório (0,006). Todas as doenças prévias ficaram abaixo de 0,003, isto é, acrescentam pouco ao modelo. A importância mede associação, não causa.

Para explicar um caso, o Java troca cada entrada, uma por vez, pela categoria de referência (a mais frequente no treino) e mostra até cinco diferenças em pontos percentuais.

O Python exporta intercepto e pesos (`coeficientes.json`); o Java calcula sigmoide(intercepto + soma dos pesos) localmente, sem segundo servidor. Um teste confere que Java e Python coincidem (erro máximo da ordem de 1e-16). Cada nova versão regenera coeficientes e metadados.

Artefatos: [pipeline serializado](../modelo/pipeline.joblib), [metadados e métricas](../backend/src/main/resources/modelo/metadados.json), [coeficientes](../backend/src/main/resources/modelo/coeficientes.json), [fluxo de seleção](qualidade.json), [destino das colunas](destino-colunas.tsv) e [análise de erros](analise-erros.md).
