Versão do modelo: uti-c06e8898b6b9 (treinado em 2026-11-27T20:03:40.197795+00:00); limiar 0.155908; faixa alta a partir de 0.393218.
Teste: n=3558, positivos=990. Matriz reproduzida: VP=919, FN=71, FP=2018, VN=550.
Alertas: 2937 (82,5% do teste); verdadeiros entre alertas: 919; alertas por verdadeiro positivo: 3,2.

#### Total e por faixa etária

| Recorte | n | Positivos | VP | FN | FP | VN | Sensibilidade (IC95%) | Precisão (IC95%) | % alertados | Aviso |
|---|---|---|---|---|---|---|---|---|---|---|
| Total | 3558 | 990 | 919 | 71 | 2018 | 550 | 92,8% (91% a 94%) | 31,3% (30% a 33%) | 83% |  |
| Menos de 1 ano | 1220 | 362 | 355 | 7 | 809 | 49 | 98,1% (97% a 99%) | 30,5% (28% a 33%) | 95% |  |
| 1 a 4 anos | 943 | 220 | 200 | 20 | 506 | 217 | 90,9% (87% a 95%) | 28,3% (25% a 31%) | 75% |  |
| 5 a 17 anos | 645 | 190 | 173 | 17 | 331 | 124 | 91,1% (87% a 95%) | 34,3% (30% a 39%) | 78% |  |
| 18 a 39 anos | 116 | 35 | 32 | 3 | 56 | 25 | 91,4% (81% a 100%) | 36,4% (27% a 47%) | 76% |  |
| 40 a 59 anos | 147 | 49 | 44 | 5 | 74 | 24 | 89,8% (81% a 98%) | 37,3% (28% a 47%) | 80% |  |
| 60 a 79 anos | 277 | 91 | 81 | 10 | 146 | 40 | 89,0% (82% a 95%) | 35,7% (30% a 42%) | 82% |  |
| 80 anos ou mais | 210 | 43 | 34 | 9 | 96 | 71 | 79,1% (66% a 90%) | 26,2% (19% a 33%) | 62% |  |

#### Por faixa de risco

| Faixa | n | Positivos | VP | FN | FP | Taxa observada de UTI (IC95%) | Precisão da faixa | % dos FN | % dos FP | Aviso |
|---|---|---|---|---|---|---|---|---|---|---|
| Baixo | 621 | 71 | 0 | 71 | 0 | 11,4% (9% a 14%) | n/a (sem alerta) | 100% | 0% |  |
| Médio | 2215 | 595 | 595 | 0 | 1620 | 26,9% (25% a 29%) | 26,9% | 0% | 80% |  |
| Alto | 722 | 324 | 324 | 0 | 398 | 44,9% (41% a 48%) | 44,9% | 0% | 20% |  |

#### Faixa de risco dentro de cada faixa etária (positivos / n)

| Faixa etária | Baixo | Médio | Alto |
|---|---|---|---|
| Menos de 1 ano | 7 / 56 | 181 / 756 | 174 / 408 |
| 1 a 4 anos | 20 / 237 | 167 / 634 | 33 / 72 |
| 5 a 17 anos | 17 / 141 | 105 / 360 | 68 / 144 |
| 18 a 39 anos | 3 / 28 | 26 / 72 | 6 / 16 |
| 40 a 59 anos | 5 / 29 | 33 / 96 | 11 / 22 |
| 60 a 79 anos | 10 / 50 | 50 / 169 | 31 / 58 |
| 80 anos ou mais | 9 / 80 | 33 / 128 | 1 / 2 |

#### Por número de sinais informados (valor diferente de 9)

| Recorte | n | Positivos | VP | FN | FP | VN | Sensibilidade (IC95%) | Precisão (IC95%) | % alertados | Aviso |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 sinais informados | 46 | 10 | 8 | 2 | 26 | 10 | 80,0% (50% a 100%) | 23,5% (11% a 39%) | 74% | positivos<20 |
| 2 sinais informados | 143 | 28 | 19 | 9 | 45 | 70 | 67,9% (50% a 85%) | 29,7% (19% a 41%) | 45% |  |
| 3 sinais informados | 269 | 59 | 36 | 23 | 84 | 126 | 61,0% (48% a 74%) | 30,0% (22% a 39%) | 45% |  |
| 4 sinais informados | 265 | 46 | 39 | 7 | 153 | 66 | 84,8% (74% a 94%) | 20,3% (15% a 26%) | 72% |  |
| 5 sinais informados | 281 | 83 | 81 | 2 | 165 | 33 | 97,6% (94% a 100%) | 32,9% (27% a 39%) | 88% |  |
| 6 sinais informados | 2554 | 764 | 736 | 28 | 1545 | 245 | 96,3% (95% a 98%) | 32,3% (30% a 34%) | 89% |  |

#### Por número de sinais presentes (valor 1)

| Recorte | n | Positivos | VP | FN | FP | VN | Sensibilidade (IC95%) | Precisão (IC95%) | % alertados | Aviso |
|---|---|---|---|---|---|---|---|---|---|---|
| 0 sinais presentes | 14 | 4 | 4 | 0 | 10 | 0 | 100,0% (100% a 100%) | 28,6% (7% a 50%) | 100% | n<20 instável; positivos<20 |
| 1 sinais presentes | 115 | 26 | 23 | 3 | 59 | 30 | 88,5% (75% a 100%) | 28,0% (19% a 38%) | 71% |  |
| 2 sinais presentes | 430 | 80 | 61 | 19 | 170 | 180 | 76,2% (66% a 85%) | 26,4% (21% a 32%) | 54% |  |
| 3 sinais presentes | 931 | 203 | 163 | 40 | 474 | 254 | 80,3% (75% a 86%) | 25,6% (22% a 29%) | 68% |  |
| 4 sinais presentes | 1167 | 321 | 312 | 9 | 760 | 86 | 97,2% (95% a 99%) | 29,1% (26% a 32%) | 92% |  |
| 5 sinais presentes | 801 | 295 | 295 | 0 | 506 | 0 | 100,0% (100% a 100%) | 36,8% (34% a 40%) | 100% |  |
| 6 sinais presentes | 100 | 61 | 61 | 0 | 39 | 0 | 100,0% (100% a 100%) | 61,0% (52% a 70%) | 100% |  |

#### Dados ignorados (valor 9)

| Recorte | n | Positivos | VP | FN | FP | VN | Sensibilidade (IC95%) | Precisão (IC95%) | % alertados | Aviso |
|---|---|---|---|---|---|---|---|---|---|---|
| Algum sinal ignorado | 1004 | 226 | 183 | 43 | 473 | 305 | 81,0% (76% a 86%) | 27,9% (24% a 31%) | 65% |  |
| Nenhum sinal ignorado | 2554 | 764 | 736 | 28 | 1545 | 245 | 96,3% (95% a 98%) | 32,3% (30% a 34%) | 89% |  |
| Dispneia ignorado | 197 | 45 | 33 | 12 | 83 | 69 | 73,3% (61% a 86%) | 28,4% (20% a 37%) | 59% |  |
| Desconforto respiratório ignorado | 260 | 46 | 32 | 14 | 68 | 146 | 69,6% (56% a 83%) | 32,0% (23% a 41%) | 38% |  |
| Saturação de O₂ abaixo de 95% ignorado | 565 | 88 | 47 | 41 | 201 | 276 | 53,4% (42% a 63%) | 19,0% (14% a 24%) | 44% |  |
| Febre ignorado | 338 | 89 | 70 | 19 | 164 | 85 | 78,7% (70% a 87%) | 29,9% (24% a 36%) | 69% |  |
| Tosse ignorado | 151 | 42 | 40 | 2 | 105 | 4 | 95,2% (88% a 100%) | 27,6% (21% a 35%) | 96% |  |
| Fadiga ignorado | 909 | 204 | 161 | 43 | 412 | 293 | 78,9% (73% a 84%) | 28,1% (25% a 32%) | 63% |  |

#### Combinações de sinais mais frequentes (ordem: DISPNEIA, DESC_RESP, SATURACAO, FEBRE, TOSSE, FADIGA; 1=sim, 2=não, 9=ignorado)

| Recorte | n | Positivos | VP | FN | FP | VN | Sensibilidade (IC95%) | Precisão (IC95%) | % alertados | Prob. média | Aviso |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 111112 | 547 | 208 | 208 | 0 | 339 | 0 | 100,0% (100% a 100%) | 38,0% (34% a 42%) | 100% | 0,370 |  |
| 112112 | 367 | 67 | 65 | 2 | 287 | 13 | 97,0% (93% a 100%) | 18,5% (14% a 23%) | 96% | 0,187 |  |
| 111212 | 294 | 119 | 119 | 0 | 175 | 0 | 100,0% (100% a 100%) | 40,5% (35% a 46%) | 100% | 0,405 |  |
| 122112 | 151 | 16 | 3 | 13 | 35 | 100 | 18,8% (0% a 41%) | 7,9% (0% a 18%) | 25% | 0,131 | positivos<20 |
| 112212 | 151 | 40 | 39 | 1 | 103 | 8 | 97,5% (92% a 100%) | 27,5% (20% a 35%) | 94% | 0,211 |  |
| 111119 | 143 | 51 | 51 | 0 | 92 | 0 | 100,0% (100% a 100%) | 35,7% (29% a 43%) | 100% | 0,314 |  |
| 119119 | 137 | 17 | 10 | 7 | 56 | 64 | 58,8% (33% a 83%) | 15,2% (7% a 25%) | 48% | 0,151 | positivos<20 |
| 212112 | 125 | 14 | 13 | 1 | 108 | 3 | 92,9% (75% a 100%) | 10,7% (6% a 17%) | 97% | 0,190 | positivos<20 |
| 111111 | 100 | 61 | 61 | 0 | 39 | 0 | 100,0% (100% a 100%) | 61,0% (52% a 70%) | 100% | 0,499 |  |
| 199119 | 77 | 5 | 0 | 5 | 0 | 72 | 0,0% (0% a 0%) | n/d | 0% | 0,120 | positivos<20 |
| 222112 | 74 | 6 | 4 | 2 | 8 | 60 | 66,7% (25% a 100%) | 33,3% (9% a 64%) | 16% | 0,127 | positivos<20 |
| 111222 | 73 | 26 | 26 | 0 | 47 | 0 | 100,0% (100% a 100%) | 35,6% (25% a 47%) | 100% | 0,505 |  |
| 119919 | 73 | 18 | 6 | 12 | 27 | 28 | 33,3% (12% a 57%) | 18,2% (6% a 32%) | 45% | 0,149 | positivos<20 |
| 122212 | 71 | 13 | 5 | 8 | 18 | 40 | 38,5% (11% a 64%) | 21,7% (5% a 40%) | 32% | 0,148 | positivos<20 |
| 111122 | 65 | 37 | 37 | 0 | 28 | 0 | 100,0% (100% a 100%) | 56,9% (45% a 68%) | 100% | 0,491 |  |

As 15 combinações acima cobrem 69% do teste (150 combinações distintas de sinais no teste).
FN: 71 casos em 17 combinações; as 5 mais frequentes concentram 65%.
FP: 2018 casos em 118 combinações; as 5 mais frequentes concentram 50%.

#### Calibração em 10 faixas de probabilidade (decis do escore no teste)

| Faixa | Intervalo de prob. | n | Positivos | Previsto (média) | Observado (IC95%) | Aviso |
|---|---|---|---|---|---|---|
| 1 | 0,068 a 0,127 | 376 | 39 | 11,33% | 10,4% (7% a 14%) |  |
| 2 | 0,128 a 0,162 | 337 | 49 | 14,68% | 14,5% (11% a 18%) |  |
| 3 | 0,162 a 0,177 | 361 | 60 | 16,91% | 16,6% (13% a 20%) |  |
| 4 | 0,177 a 0,222 | 475 | 97 | 20,32% | 20,4% (17% a 24%) |  |
| 5 | 0,223 a 0,256 | 231 | 54 | 24,24% | 23,4% (18% a 29%) |  |
| 6 | 0,257 a 0,331 | 380 | 107 | 29,25% | 28,2% (23% a 33%) |  |
| 7 | 0,332 a 0,355 | 330 | 130 | 34,32% | 39,4% (34% a 45%) |  |
| 8 | 0,355 a 0,411 | 359 | 134 | 37,47% | 37,3% (32% a 42%) |  |
| 9 | 0,412 a 0,454 | 400 | 156 | 43,15% | 39,0% (34% a 44%) |  |
| 10 | 0,454 a 0,710 | 309 | 164 | 51,63% | 53,1% (48% a 59%) |  |

Faixas efetivamente formadas: 10 (empates nas probabilidades, que são discretas, podem reduzir o número).
Brier do modelo no teste: 0.18475; Brier de uma previsão constante igual à prevalência do teste (27,82%): 0.20083; Brier de metadados.json: 0.18475. Média prevista: 28,01%; taxa observada: 27,82%.

#### Perfil agregado de FN, VP, FP e VN

| Grupo | n | Prob. mediana | Prob. média | % faixa Baixo | % faixa Médio | % faixa Alto | Sinais presentes (média) | % com sinal ignorado | % 60 anos ou mais | % menos de 18 anos |
|---|---|---|---|---|---|---|---|---|---|---|
| FN | 71 | 0,125 | 0,128 | 100% | 0% | 0% | 2,77 | 61% | 27% | 62% |
| VP | 919 | 0,355 | 0,354 | 0% | 65% | 35% | 4,05 | 20% | 13% | 79% |
| FP | 2018 | 0,273 | 0,295 | 0% | 80% | 20% | 3,78 | 23% | 12% | 82% |
| VN | 550 | 0,125 | 0,124 | 100% | 0% | 0% | 2,72 | 55% | 20% | 71% |

#### Prevalência de cada sinal (valor 1) por grupo

| Grupo | Dispneia | Desconforto respiratório | Saturação de O₂ abaixo de 95% | Febre | Tosse | Fadiga |
|---|---|---|---|---|---|---|
| FN | 77% | 44% | 0% | 59% | 97% | 0% |
| VP | 87% | 91% | 72% | 61% | 81% | 13% |
| FP | 82% | 86% | 51% | 67% | 84% | 9% |
| VN | 72% | 30% | 0% | 71% | 98% | 0% |

#### Faixa etária dos FN e dos FP (contagens)

| Faixa etária | FN | FP | Positivos | n |
|---|---|---|---|---|
| Menos de 1 ano | 7 | 809 | 362 | 1220 |
| 1 a 4 anos | 20 | 506 | 220 | 943 |
| 5 a 17 anos | 17 | 331 | 190 | 645 |
| 18 a 39 anos | 3 | 56 | 35 | 116 |
| 40 a 59 anos | 5 | 74 | 49 | 147 |
| 60 a 79 anos | 10 | 146 | 91 | 277 |
| 80 anos ou mais | 9 | 96 | 43 | 210 |

#### Os FN são sistematicamente de baixo risco previsto?

- FN com probabilidade abaixo de 0,1559 (por definição, todos): 71; entre eles, probabilidade mediana 0,125, mínimo 0,070, máximo 0,154,
- Entre os 621 não alertados, a taxa observada de UTI foi 11,43%; entre os alertados, 31,29%.
- Percentual dos não alertados com probabilidade entre 0,8 e 1,0 do limiar: 52%; FN nessa faixa: 43 de 71.
- Teste de Mann-Whitney (FN contra VN, unilateral), p-valor 0.0576: indica se os FN têm probabilidade prevista maior que a dos VN (se sim, o escore ordena parcialmente, embora todos estejam abaixo do corte).
- Resolução do escore: como o escore usa só idade em 7 faixas e 6 sinais, há 509 valores distintos de probabilidade no teste.

#### Sensibilidade e custo em cenários de limiar (apenas para discussão, sem alterar o limiar entregue)

| Cenário | Limiar | Alertas | % alertados | VP | FN | FP | Sensibilidade | Precisão |
|---|---|---|---|---|---|---|---|---|
| Limiar entregue | 0,1559 | 2937 | 83% | 919 | 71 | 2018 | 93% | 31,3% |
| Metade do limiar | 0,0780 | 3539 | 99% | 987 | 3 | 2552 | 100% | 27,9% |
| Mediana dos escores | 0,2564 | 1789 | 50% | 692 | 298 | 1097 | 70% | 38,7% |

Bootstrap: 1000 reamostragens com semente 42, intervalo percentil de 95%, por recorte. Recortes com n<20 são instáveis.
