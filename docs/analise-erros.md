# Análise de erros

Gerada por `scripts/treinar.py` no conjunto de teste (2807 notificações, 777 com UTI). Limiar de alerta 0.1573. Sensibilidade é a fração das UTIs que receberam alerta; precisão é a fração dos alertas que corresponderam a uma UTI.

## Por faixa etária

| Grupo | Casos | UTI | Taxa de UTI | Sensibilidade | Alertas | Precisão |
|---|---:|---:|---:|---:|---:|---:|
| Menos de 1 ano | 991 | 294 | 29.7% | 94.2% | 842 | 32.9% |
| 1 a 4 anos | 756 | 180 | 23.8% | 86.1% | 504 | 30.8% |
| 5 a 17 anos | 487 | 157 | 32.2% | 93.0% | 398 | 36.7% |
| 18 a 39 anos | 97 | 22 | 22.7% | 95.5% | 77 | 27.3% |
| 40 a 59 anos | 115 | 30 | 26.1% | 93.3% | 91 | 30.8% |
| 60 a 79 anos | 215 | 53 | 24.7% | 84.9% | 137 | 32.8% |
| 80 anos ou mais | 146 | 41 | 28.1% | 75.6% | 96 | 32.3% |

## Por saturação de O₂

| Grupo | Casos | UTI | Taxa de UTI | Sensibilidade | Alertas | Precisão |
|---|---:|---:|---:|---:|---:|---:|
| Saturação abaixo de 95%: sim | 1276 | 530 | 41.5% | 99.8% | 1271 | 41.6% |
| Saturação abaixo de 95%: não | 1095 | 188 | 17.2% | 78.2% | 762 | 19.3% |
| Saturação abaixo de 95%: ignorada | 436 | 59 | 13.5% | 45.8% | 112 | 24.1% |

## Por quantidade de sinais conhecidos

| Grupo | Casos | UTI | Taxa de UTI | Sensibilidade | Alertas | Precisão |
|---|---:|---:|---:|---:|---:|---:|
| 1 sinal conhecido | 25 | 7 | 28.0% | 71.4% | 10 | 50.0% |
| 2 sinais conhecidos | 119 | 10 | 8.4% | 70.0% | 41 | 17.1% |
| 3 sinais conhecidos | 217 | 40 | 18.4% | 70.0% | 92 | 30.4% |
| 4 sinais conhecidos | 183 | 42 | 23.0% | 71.4% | 81 | 37.0% |
| 5 ou 6 sinais conhecidos | 2263 | 678 | 30.0% | 93.4% | 1921 | 33.0% |

## Por comorbidades marcadas 'sim'

| Grupo | Casos | UTI | Taxa de UTI | Sensibilidade | Alertas | Precisão |
|---|---:|---:|---:|---:|---:|---:|
| Nenhuma comorbidade marcada 'sim' | 2127 | 530 | 24.9% | 88.3% | 1544 | 30.3% |
| 1 comorbidade 'sim' | 476 | 173 | 36.3% | 94.8% | 418 | 39.2% |
| 2 ou mais comorbidades 'sim' | 204 | 74 | 36.3% | 95.9% | 183 | 38.8% |
