# Model card · necessidade de UTI na internação por SRAG

**Versão avaliada** `uti-e1945bc691bd`. Regressão logística treinada em 27/11/2026 com o extrato oficial de 2026 (SHA-256 nos metadados). Usuário previsto para a demonstração: profissional da central de regulação. A pergunta é se um paciente internado por SRAG precisará de UTI em algum momento da internação (`UTI = 1`).

## População e atributos

Das 42.453 notificações do Nordeste, 14.035 atenderam aos critérios (contagem por etapa em [qualidade.json](qualidade.json)). O treino contém 11.228 notificações, 3.109 com UTI. O teste contém 2.807, 777 com UTI (prevalência 27,7%). Critérios: identificador único, hospitalização confirmada, alvo conhecido (1 ou 2), admissão em 2026, sintomas ≤ notificação ≤ admissão, cronologia de UTI coerente, idade válida, sinais válidos com ao menos um conhecido e códigos de doenças prévias válidos.

Atributos: faixa etária (7), seis sinais (dispneia, desconforto respiratório, saturação < 95%, febre, tosse, fadiga) e doze doenças prévias. **O estado não é atributo.** Testamos UF e ela elevava o desempenho por funcionar como proxy do serviço de saúde (por exemplo, a taxa de UTI varia muito entre estados), o que seria difícil de justificar. Nas doenças prévias, só o código "sim" conta como presença; "não" e "ignorado" são tratados como ausência, porque cerca de 78% dos registros vêm sem preenchimento.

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

A calibração por quintis é boa (probabilidade média próxima da taxa observada em todos). A discriminação, porém, é modesta (AUROC ≈ 0,70): o modelo ordena grupos de risco, mas não separa bem pacientes individuais. Ele serve como apoio à priorização, não à decisão de indicar, negar ou reservar um leito. O teste é interno, do mesmo período e região; faltam validação externa e prospectiva. O desfecho também reflete oferta de leitos e práticas locais. A [análise de erros](analise-erros.md) detalha desempenho por faixa etária, saturação e número de sinais conhecidos (por exemplo, a sensibilidade cai quando a saturação é ignorada e entre 80 anos ou mais).

## Explicações e integração

Importância por permutação no teste (queda de AP): saturação (0,101), faixa etária (0,038) e desconforto respiratório (0,006). Todas as doenças prévias ficaram abaixo de 0,003, isto é, acrescentam pouco ao modelo. A importância mede associação, não causa.

Para explicar um caso, o Java troca cada entrada, uma por vez, pela categoria de referência (a mais frequente no treino) e mostra até cinco diferenças em pontos percentuais.

O Python exporta intercepto e pesos (`coeficientes.json`); o Java calcula sigmoide(intercepto + soma dos pesos) localmente, sem segundo servidor. Um teste confere que Java e Python coincidem (erro máximo da ordem de 1e-16). Cada nova versão regenera coeficientes e metadados.

Artefatos: [pipeline serializado](../modelo/pipeline.joblib), [metadados e métricas](../backend/src/main/resources/modelo/metadados.json), [coeficientes](../backend/src/main/resources/modelo/coeficientes.json), [fluxo de seleção](qualidade.json), [destino das colunas](destino-colunas.tsv) e [análise de erros](analise-erros.md).
