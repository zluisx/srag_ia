# Busca de hiperparâmetros (IA-9)

Gerado por `scripts/buscar_hiperparametros.py` em 2026-11-27T20:04:34+00:00 (UTC). Este documento é produzido pelo próprio script: todos os números abaixo vêm dessa execução.

## Objetivo e salvaguardas

- Verificar se ajustar hiperparâmetros melhora a configuração entregue, sem trocá-la.
- A busca usa **somente o conjunto de treino**, com a mesma divisão (`test_size=0,2`, semente 42, estratificada) e as mesmas 5 dobras estratificadas do treino oficial.
- Métrica de seleção: `average_precision` (a mesma do treino). O pipeline é o mesmo (categorização, `OneHotEncoder` e classificador).
- O conjunto de teste não participa da busca. Foi avaliado uma única vez ao final, apenas como informação.
- Nenhum artefato entregue (`modelo/pipeline.joblib`, `backend/src/main/resources/modelo/*`) foi alterado.

Base: 14228 registros de treino (3957 positivos) e 3558 de teste (990 positivos). Arquivo: `INFLUD25-23-11-2026.csv`. Modelo entregue: Regressão logística (versão `uti-c06e8898b6b9`).

## Espaço de busca

| Modelo | Parâmetro | Valores |
|---|---|---|
| Regressão logística | `C` | 0.001, 0.01, 0.03, 0.1, 0.3, 1.0, 3.0, 10.0, 100.0 |
| Regressão logística | `class_weight` | None, balanced |
| Árvore de decisão | `max_depth` | 2, 3, 4, 5, 6, 8, 10, None |
| Árvore de decisão | `min_samples_leaf` | 20, 60, 120, 250, 500 |
| Árvore de decisão | `ccp_alpha` | 0.0, 0.0001, 0.0005, 0.001, 0.002 |

Fixos: regressão logística com `penalty=l2`, solver `lbfgs`, `max_iter=2000`; árvore com `random_state=42`.

- Regressão logística: 18 combinações x 5 dobras.
- Árvore de decisão: 200 combinações x 5 dobras.

## Resultado da busca (validação cruzada no treino)

| Modelo | Melhores parâmetros | AP média | DP entre dobras | Entregue: AP média | Entregue: DP | Ganho médio | DP do ganho pareado | Dobras melhores |
|---|---|---|---|---|---|---|---|---|
| Regressão logística | `{"C": 0.1, "class_weight": "None"}` | 0,4325 | 0,0131 | 0,4324 | 0,0130 | 0,0001 | 0,0004 | 3 de 5 |
| Árvore de decisão | `{"ccp_alpha": 0.0, "max_depth": "None", "min_samples_leaf": 20}` | 0,4268 | 0,0179 | 0,4096 | 0,0104 | 0,0171 | 0,0087 | 5 de 5 |

Configuração entregue: regressão logística com `LogisticRegression(max_iter=500)` (padrões do scikit-learn, C=1, sem pesos) e árvore com `max_depth=5, min_samples_leaf=60`. O ganho é a AP do melhor candidato menos a da configuração entregue, dobra a dobra, nas mesmas dobras.

### AP por dobra

| Modelo | Configuração | Dobra 1 | Dobra 2 | Dobra 3 | Dobra 4 | Dobra 5 |
|---|---|---|---|---|---|---|
| Regressão logística | entregue | 0,4165 | 0,4409 | 0,4494 | 0,4253 | 0,4297 |
| Regressão logística | melhor da busca | 0,4162 | 0,4407 | 0,4499 | 0,4255 | 0,4301 |
| Árvore de decisão | entregue | 0,3930 | 0,4115 | 0,4216 | 0,4121 | 0,4099 |
| Árvore de decisão | melhor da busca | 0,4029 | 0,4244 | 0,4532 | 0,4245 | 0,4288 |

### Cinco melhores combinações de cada espaço

**Regressão logística** (pior combinação do espaço: AP média 0,4170)

| Parâmetros | AP média | DP |
|---|---|---|
| `{"C": 0.1, "class_weight": "None"}` | 0,4325 | 0,0131 |
| `{"C": 0.3, "class_weight": "None"}` | 0,4324 | 0,0129 |
| `{"C": 10.0, "class_weight": "None"}` | 0,4324 | 0,0130 |
| `{"C": 100.0, "class_weight": "None"}` | 0,4324 | 0,0130 |
| `{"C": 3.0, "class_weight": "None"}` | 0,4324 | 0,0130 |

**Árvore de decisão** (pior combinação do espaço: AP média 0,3595)

| Parâmetros | AP média | DP |
|---|---|---|
| `{"ccp_alpha": 0.0, "max_depth": "None", "min_samples_leaf": 20}` | 0,4268 | 0,0179 |
| `{"ccp_alpha": 0.0, "max_depth": 10, "min_samples_leaf": 20}` | 0,4261 | 0,0162 |
| `{"ccp_alpha": 0.0, "max_depth": 8, "min_samples_leaf": 20}` | 0,4256 | 0,0162 |
| `{"ccp_alpha": 0.0, "max_depth": "None", "min_samples_leaf": 60}` | 0,4225 | 0,0099 |
| `{"ccp_alpha": 0.0, "max_depth": 10, "min_samples_leaf": 60}` | 0,4223 | 0,0096 |

## Variância da diferença entre logística e árvore (modelos entregues)

| Modelo | Dobra 1 | Dobra 2 | Dobra 3 | Dobra 4 | Dobra 5 | Média | DP |
|---|---|---|---|---|---|---|---|
| Regressão logística | 0,4165 | 0,4409 | 0,4494 | 0,4253 | 0,4297 | 0,4324 | 0,0130 |
| Árvore de decisão | 0,3930 | 0,4115 | 0,4216 | 0,4121 | 0,4099 | 0,4096 | 0,0104 |

Diferença pareada (logística menos árvore): média 0,0227, desvio padrão entre dobras 0,0065; a logística foi melhor em 5 de 5 dobras. Com cinco dobras o desvio é uma estimativa grosseira, e as dobras compartilham dados de treino, então o desvio subestima a incerteza real.

## Avaliação única no teste (apenas informativa)

Não foi usada para escolher nada. O limiar de decisão **não foi recalculado**: `scripts/treinar.py` o calcula dentro de `treinar()`, sem função exposta, e o script não o edita. Por isso só métricas independentes de limiar são reportadas.

| Modelo / configuração | AP no teste | ROC AUC no teste |
|---|---|---|
| Regressão logística / entregue | 0,4349 | 0,6791 |
| Regressão logística / melhor_da_busca | 0,4350 | 0,6791 |
| Árvore de decisão / entregue | 0,4070 | 0,6750 |
| Árvore de decisão / melhor_da_busca | 0,4425 | 0,6872 |

## Conclusão

- **Regressão logística**: o ganho médio de 0,0001 é menor que o desvio padrão da AP entre dobras (0,0130) e que o desvio do ganho pareado (0,0004): está dentro do ruído. A configuração entregue permanece.
- **Árvore de decisão**: o ganho médio de 0,0171 supera os desvios de referência (AP entre dobras 0,0104; ganho pareado 0,0087). É relevante para a equipe avaliar; este documento recomenda considerar a troca, mas ela não foi feita, pois muda todas as métricas, o limiar e os documentos.

Em todos os casos o modelo entregue não foi substituído. Eventual troca é decisão da equipe e exigiria reexecutar `scripts/treinar.py` e atualizar model card, métricas e documentos.

## Reprodução e ambiente

```
.venv\Scripts\python.exe -I scripts/buscar_hiperparametros.py data/INFLUD25-23-11-2026.csv
```

- Data (UTC): 2026-11-27T20:04:34+00:00
- Duração: 44.7 s
- Python 3.12.14, scikit-learn 1.7.2, pandas 2.3.3, numpy 2.5.5
- Sistema: Windows-11-10.0.26300-SP0
- A extração reutiliza `scripts.treinar.extrair`, com a pasta de documentos redirecionada para um diretório temporário, de modo que `docs/qualidade.json` e `docs/destino-colunas.tsv` não são regravados.
