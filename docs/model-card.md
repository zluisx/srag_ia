# Model card · internação em UTI durante a hospitalização por SRAG

A versão `uti-c06e8898b6b9`, treinada em 27/11/2026, estima a ocorrência registrada de UTI durante a hospitalização, incluindo o dia da admissão. A central de regulação usa fichas fictícias na demonstração acadêmica. A unidade de análise é uma notificação.

## Coorte, desfecho e momento da decisão

Das 52.932 notificações do Nordeste, 17.786 atenderam às regras. O treino tem 14.228 notificações (3.957 positivas) e o teste tem 3.558 (990 positivas). O filtro que exige início dos sintomas até a notificação e notificação até a admissão reduziu 41.408 registros de 2025 a 17.961. Essa perda limita a representatividade da coorte. O perfil das exclusões ainda precisa de avaliação. [Contagens por regra](qualidade.json)

O positivo exige `UTI=1` e data de entrada entre o dia da admissão e 23/11/2026, inclusive. O negativo exige `UTI=2` e data de entrada vazia. O tempo é registrado em dias. Nos casos de entrada em UTI no mesmo dia, a decisão sobre o leito pode ter ocorrido antes do registro dos sinais. O SIVEP-Gripe também permite correções retrospectivas. A avaliação mede a associação com o uso de UTI registrado e não estabelece antecedência para um alerta clínico.

### Comparação com a versão anterior

| Definição | Coorte | Positivos na coorte | AP da referência na validação | AP da logística na validação | VP / FN / FP / VN no teste |
|---|---:|---:|---:|---:|---|
| Após o dia da admissão (`uti-36737af7c12c`) | 13.405 | 566 (4,22%) | 0,0422 | 0,0708 | 59 / 54 / 788 / 1.780 |
| A partir do dia da admissão (`uti-c06e8898b6b9`) | 17.786 | 4.947 (27,81%) | 0,2781 | 0,4324 | 919 / 71 / 2.018 / 550 |

A ampliação incluiu 4.381 notificações positivas. Tanto a prevalência quanto a composição do teste mudaram. A diferença entre as métricas das versões não mede ganho preditivo para uma população comum. O treino com `--alvo posterior` em uma cópia separada reproduziu a versão, o pipeline e a tabela de escores anteriores. O treino padrão reproduziu a versão ampliada a partir do mesmo extrato.

### Destino das 194 colunas

Cada coluna removida tem um motivo por grupo em `docs/destino-colunas.tsv`, gerado por regras determinísticas de nome em `scripts/colunas.py`. Os grupos são: geográficas e de unidade, sociodemográficas, exposição, sintomas fora do escopo mínimo, comorbidades, vacinação, tratamento, exames e resultados, proxies de gravidade, investigação e vigilância genômica, administrativas e de notificação, e campos de vazamento do desfecho (ex.: `DT_SAIDUTI`, `EVOLUCAO`, `CLASSI_FIN`). Dez campos têm motivo próprio por serem rótulo, identificador ou revelarem o desfecho. As entradas do modelo são `NU_IDADE_N`, `TP_IDADE` e seis sinais; seis colunas servem à seleção da coorte ou à checagem de cronologia.

## Treinamento, limiar e teste

A divisão estratificada 80/20 usa semente 42. Cada candidato reúne categorização, codificação one-hot e classificador no mesmo pipeline. A seleção usa a precisão média (AP) em cinco dobras estratificadas do treino. A referência por prevalência obteve 0,2781, a regressão logística obteve 0,4324 e a árvore de profundidade 5 com folha mínima de 60 obteve 0,4096. A regressão logística com parâmetros padrão e até 500 iterações foi treinada sem reamostragem ou pesos de classe. A análise complementar compara configurações nas mesmas dobras. [Busca de hiperparâmetros](busca-hiperparametros.md)

O falso negativo deixa uma internação registrada sem alerta. O falso positivo gera uma revisão adicional. Para dar mais peso à sensibilidade, a equipe escolheu o limiar que maximiza F2 nas probabilidades fora da dobra. O alerta começa em 0,155908 e a faixa alta em 0,393218 (limites arredondados). O segundo corte é o percentil 75 dos escores de alerta no treino fora da dobra. A capacidade de revisão da central ainda precisa ser validada.

| Indicador no teste reservado | Resultado |
|---|---:|
| Verdadeiros positivos / falsos negativos | 919 / 71 |
| Falsos positivos / verdadeiros negativos | 2.018 / 550 |
| Sensibilidade / precisão dos alertas | 92,83% / 31,29% |
| F2 / AP / AUROC | 0,6662 / 0,4349 / 0,6791 |
| Brier | 0,1848 |

O sistema sinalizou 2.937 das 3.558 notificações de teste (82,55%). Entre os 621 casos abaixo do limiar, 71 tiveram internação em UTI. O relatório apresenta erros por faixa etária, completude dos sinais, intervalos de incerteza e calibração por faixa de escore. [Análise de erros](analise-de-erros.md)

## Limitações e uso

O teste é interno ao Nordeste e ao período de 2025. Faltam validação externa, avaliação prospectiva e calibração por hospital. Contagens pequenas em subgrupos aumentam a incerteza. Oferta de leitos, preenchimento das fichas e disponibilidade dos sinais podem variar por unidade. A faixa etária e os seis sinais capturam apenas parte das diferenças entre pacientes.

O protótipo tem finalidade acadêmica. Indicar ou negar um leito, reduzir vigilância, avaliar hospitais ou restringir cuidados com base na idade ficam fora do uso pretendido. A decisão de cuidado cabe à equipe assistencial.

## Explicações e integração

**Importância global.** A maior queda média de AP em cinco permutações no treino ocorreu para saturação abaixo de 95% (0,0863), fadiga (0,0362) e faixa etária (0,0276). Correlação entre sinais e uso dos próprios dados de treino limitam a interpretação. A tela Transparência exibe as importâncias calculadas.

**Explicação local.** Para explicar um caso, o Java substitui cada entrada, uma por vez, pela categoria mais frequente no treino e calcula a diferença na probabilidade. Não é SHAP nem LIME. A interface mostra até três diferenças em pontos percentuais, ordenadas pelo valor absoluto. Os efeitos descrevem o comportamento do modelo e dependem da referência escolhida.

**Artefato canônico.** O `pipeline.joblib` é o artefato canônico do modelo: um único Pipeline do scikit-learn (transformação da idade e dos sinais, ColumnTransformer com one-hot e classificador) que recebe as colunas no formato original. Ao ser carregado, ele depende de `scripts/atributos.py`.

**Tabela derivada.** Sete faixas etárias e seis sinais de três categorias geram 5.103 combinações. No treino, o Python executa o Pipeline em todas e exporta uma tabela JSON (`escores.json`) para o Spring. A tabela é derivada do joblib, e não uma segunda fonte de verdade. O treino verifica a paridade: as probabilidades do Pipeline sobre o teste reservado são comparadas, com `np.allclose`, às lidas na tabela, e o treino falha se divergirem. Essa verificação ocorre só no treino e cobre as combinações presentes no teste, não as 5.103. A aplicação Java não carrega o joblib: executa inferência local sobre a tabela e dispensa um segundo servidor. O formulário rejeita as sete combinações com todos os sinais ignorados. Cada nova versão do modelo deve regenerar tabela e metadados e preservar o histórico das versões anteriores.

Artefatos: [pipeline serializado](../modelo/pipeline.joblib), [metadados e métricas](../backend/src/main/resources/modelo/metadados.json), [fluxo de seleção](qualidade.json) e [destino de todas as colunas](destino-colunas.tsv).
