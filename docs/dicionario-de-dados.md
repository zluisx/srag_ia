# Dicionário de dados

Este documento detalha os 28 campos da base SIVEP-Gripe que o pipeline lê (`CONTROLE` e `ENTRADAS` em `scripts/treinar.py`), mais os atributos derivados que a API recebe. Os demais campos das 194 colunas do extrato não são lidos; o destino de cada um está em [destino-colunas.tsv](destino-colunas.tsv). O texto é **gerado** por `python -m scripts.gerar_catalogo` a partir de `qualidade.json` e `metadados.json`.

## Como ler

- **Origem.** Todos os campos vêm do extrato nacional SIVEP-Gripe (arquivo `INFLUD26-23-11-2026.csv`, identificado por SHA-256 em `metadados.json`) e mantêm o nome da ficha. O significado oficial está no dicionário de dados do Ministério da Saúde (SIVEP-Gripe, 25/05/2023).
- **Responsável.** Data Steward: João Victor Vilarinho; Data Owner: José Luis Meneses (atribuição da equipe em 03/12/2026). A definição dos campos é da vigilância epidemiológica; o tratamento no pipeline é da equipe de dados (papéis em [governanca.md](governanca.md)).
- **Percentuais.** Vêm exclusivamente de [qualidade.json](qualidade.json). "Antes" é o percentual em branco nas 42.453 notificações do Nordeste. "Depois" é o percentual em branco nas 14.035 fichas que sobram após todas as regras.
- **Leitura.** O pipeline lê tudo como texto (`dtype=str`). Vazio nos sinais vira 9 (ignorado); nas doenças prévias, 9 e vazio contam como ausência.

## Campos usados no pipeline

| Campo | Descrição | Tipo | Origem (ficha SIVEP-Gripe) | Valores válidos | Responsável (proposta) | % em branco antes | % em branco depois |
|---|---|---|---|---|---|---:|---:|
| NU_NOTIFIC | Número da notificação | Texto | Nº do registro (campo interno) | Texto não vazio e sem repetição na base do Nordeste | Vigilância epidemiológica | 0,000 | 0,000 |
| SG_UF_NOT | Sigla da UF notificadora | Texto (2 letras) | Item 3, UF de notificação | AL, BA, CE, MA, PB, PE, PI, RN, SE (recorte do Nordeste) | Vigilância epidemiológica | 0,000 | 0,000 |
| HOSPITAL | Paciente foi hospitalizado | Categoria codificada | Item 48, houve internação | Mantido só o código 1 (sim); 2, 9 e vazio são excluídos | Vigilância epidemiológica | 3,790 | 0,000 |
| UTI | Paciente internado em UTI (alvo) | Categoria codificada | Item 53, internado em UTI | Mantidos 1 e 2; 9 e vazio são excluídos | Vigilância epidemiológica | 13,886 | 0,000 |
| DT_INTERNA | Data da internação | Data | Item 49, data da internação | Data ISO 8601 lida como UTC; ilegível vira ausente; mantido o ano de admissão do estudo | Vigilância epidemiológica | 8,899 | 0,000 |
| DT_ENTUTI | Data de entrada na UTI | Data | Item 54, data da entrada na UTI | Vazia quando UTI é 2; quando UTI é 1 e informada, não anterior à admissão | Vigilância epidemiológica | 72,461 | 73,131 |
| DT_NOTIFIC | Data da notificação | Data | Item 1, data de preenchimento da ficha | Entre os primeiros sintomas e a internação | Vigilância epidemiológica | 0,000 | 0,000 |
| DT_SIN_PRI | Data dos primeiros sintomas | Data | Item 2, data de 1ºs sintomas | Não posterior à notificação | Vigilância epidemiológica | 0,000 | 0,000 |
| NU_IDADE_N | Idade, no valor e na unidade informados | Inteiro (texto na leitura) | Item 13, idade | Inteiro de 0 até o limite da unidade (30, 11 ou 150) | Vigilância epidemiológica | 0,000 | 0,000 |
| TP_IDADE | Unidade da idade | Categoria codificada | Item 13, tipo da idade | 1 dias (0 a 30), 2 meses (0 a 11), 3 anos (0 a 150) | Vigilância epidemiológica | 0,000 | 0,000 |
| DISPNEIA | Dispneia | Categoria codificada | Item 34, sinais e sintomas | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 7,201 | 5,985 |
| DESC_RESP | Desconforto respiratório | Categoria codificada | Item 34, sinais e sintomas | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 8,200 | 8,286 |
| SATURACAO | Saturação de O2 abaixo de 95% | Categoria codificada | Item 34, sinais e sintomas | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 15,151 | 16,074 |
| FEBRE | Febre | Categoria codificada | Item 34, sinais e sintomas | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 7,905 | 8,564 |
| TOSSE | Tosse | Categoria codificada | Item 34, sinais e sintomas | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 5,599 | 4,125 |
| FADIGA | Fadiga | Categoria codificada | Item 34, sinais e sintomas | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 22,232 | 22,487 |
| PUERPERA | Puérpera (até 45 dias após o parto) (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 78,492 | 79,430 |
| CARDIOPATI | Doença cardiovascular crônica (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 75,790 | 76,459 |
| HEMATOLOGI | Doença hematológica crônica (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 78,277 | 79,337 |
| SIND_DOWN | Síndrome de Down (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 78,157 | 79,181 |
| HEPATICA | Doença hepática crônica (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 78,395 | 79,373 |
| ASMA | Asma (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 76,864 | 77,563 |
| DIABETES | Diabetes mellitus (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 76,824 | 77,599 |
| NEUROLOGIC | Doença neurológica crônica (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 77,406 | 78,119 |
| PNEUMOPATI | Outra pneumopatia crônica (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 77,672 | 78,340 |
| IMUNODEPRE | Imunodeficiência ou imunodepressão (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 77,976 | 78,981 |
| RENAL | Doença renal crônica (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 78,230 | 79,074 |
| OBESIDADE | Obesidade (doença prévia) | Categoria codificada | Item 35, fatores de risco | 1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência | Equipe de dados (tratamento) e vigilância (definição) | 78,496 | 79,501 |

Observações sobre os percentuais:

- HOSPITAL, UTI, DT_INTERNA e as regras de coorte ficam com 0% em branco depois porque a regra exige o valor. É efeito do filtro, não melhora da fonte.
- DT_ENTUTI fica em branco para quem não foi à UTI: a regra de consistência exige a data só quando faz sentido.
- Nas doze doenças prévias, cerca de três quartos da base está em branco. O treino trata ausência como "não" (só o código 1 conta), porque o branco costuma refletir o preenchimento da ficha e não o estado clínico. É uma limitação, descrita no model card.

## Atributos derivados enviados à API

| Atributo | Descrição | Valores válidos |
|---|---|---|
| idade (faixa) | Faixa etária calculada de NU_IDADE_N e TP_IDADE em `scripts/atributos.py` | Inteiro de 0 a 6: 0 = menos de 1 ano; 1 = 1 a 4 anos; 2 = 5 a 17 anos; 3 = 18 a 39 anos; 4 = 40 a 59 anos; 5 = 60 a 79 anos; 6 = 80 anos ou mais |
| sinais | Os seis sinais, com os mesmos códigos | Objeto com seis textos "1", "2" ou "9"; ao menos um com 1 ou 2 |
| comorbidades | As doze doenças prévias, com os mesmos códigos | Objeto com doze textos "1", "2" ou "9" |

O contrato completo da entrada está em [esquema-entrada.json](esquema-entrada.json). A API rejeita campos extras (`additionalProperties` falso e `fail-on-unknown-properties`).

## Campos de controle da aplicação

Não vêm da ficha SIVEP-Gripe. Estão em `schema.sql`.

| Tabela e campo | Conteúdo | Observação |
|---|---|---|
| usuarios.email, senha, perfil, ativo | E-mail de acesso, hash BCrypt, perfil OPERADOR ou GESTOR e situação da conta | Dado pessoal do usuário da aplicação, não do paciente |
| casos.entrada, excluido | Ficha como texto JSON (faixa, seis sinais e doze doenças prévias) e marca de arquivamento | Arquivar é exclusão lógica |
| predicoes.entrada, resultado, faixa, versao, instante, revisao | Entrada usada, resultado (probabilidade, faixa e fatores), versão do modelo, momento e marca de pedido de revisão | `revisao` é um indicador verdadeiro ou falso |
| operacoes_auditoria, refresh_tokens | Trilha de operações e sessões renovadas (só o hash do token) | Sem dado clínico |
