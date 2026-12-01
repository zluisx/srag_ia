# Dicionário de dados

Este documento detalha os 16 campos da base SIVEP-Gripe que o pipeline lê (`CONTROLE` e `ENTRADAS` em `scripts/treinar.py`), mais o atributo derivado que a API recebe. Os outros 178 campos das 194 colunas do extrato não são lidos; o destino de cada um está em [destino-colunas.tsv](destino-colunas.tsv). A visão geral de governança está em [governanca.md](governanca.md).

## Como ler

- **Origem.** Todos os campos vêm do extrato nacional SIVEP-Gripe (arquivo `INFLUD25-23-11-2026.csv`, identificado por SHA-256 em `metadados.json`) e mantêm o nome da ficha. O significado oficial está no dicionário de dados do SIVEP-Gripe entregue com o trabalho.
- **Responsável.** Os responsáveis abaixo são **proposta, a confirmar pela equipe**. A definição dos campos é da vigilância epidemiológica; o tratamento no pipeline é da equipe de dados (papéis em [governanca.md](governanca.md)).
- **Percentuais.** Vêm exclusivamente de [qualidade.json](qualidade.json). "Antes" é o percentual em branco nas 52.932 notificações do Nordeste. "Depois" é o percentual em branco nas 17.786 fichas que sobram após todas as regras. Os dois números são reproduzidos a cada execução de `python -m scripts.treinar`.
- **Leitura dos dados.** O pipeline lê tudo como texto (`dtype=str`). Vazio em um dos seis sinais vira 9 (ignorado).

## Campos usados no pipeline

| Campo | Descrição | Tipo | Origem (campo SIVEP-Gripe) | Valores válidos | Responsável (proposta) | % em branco antes | % em branco depois |
|---|---|---|---|---|---|---:|---:|
| NU_NOTIFIC | Número da notificação | Texto | NU_NOTIFIC | Texto não vazio e sem repetição na base do Nordeste | Vigilância epidemiológica | 0,000 | 0,000 |
| SG_UF_NOT | Sigla da UF notificadora | Texto (2 letras) | SG_UF_NOT | AL, BA, CE, MA, PB, PE, PI, RN, SE (recorte do Nordeste) | Vigilância epidemiológica | 0,000 | 0,000 |
| HOSPITAL | Paciente foi hospitalizado | Categoria codificada | HOSPITAL | Mantido somente o código 1 (sim). Domínio da ficha: 1 sim, 2 não, 9 ignorado; vazio é excluído | Vigilância epidemiológica | 4,644 | 0,000 |
| UTI | Paciente internado em UTI (alvo) | Categoria codificada | UTI | Mantidos 1 e 2. Domínio da ficha: 1 sim, 2 não, 9 ignorado; 9 e vazio são excluídos | Vigilância epidemiológica | 15,890 | 0,000 |
| DT_INTERNA | Data da internação | Data | DT_INTERNA | Data em texto ISO 8601, lida como data e hora UTC; valor ilegível vira ausente; mantido o ano 2025 | Vigilância epidemiológica | 10,060 | 0,000 |
| DT_ENTUTI | Data de entrada na UTI | Data | DT_ENTUTI | Data em texto ISO 8601, lida como data e hora UTC; valor ilegível vira ausente; deve estar entre a admissão e 23/11/2026, inclusive, quando UTI é 1 | Vigilância epidemiológica | 71,484 | 72,186 |
| DT_NOTIFIC | Data da notificação | Data | DT_NOTIFIC | Data em texto ISO 8601, lida como data e hora UTC; valor ilegível vira ausente; entre os primeiros sintomas e a internação | Vigilância epidemiológica | 0,000 | 0,000 |
| DT_SIN_PRI | Data dos primeiros sintomas | Data | DT_SIN_PRI | Data em texto ISO 8601, lida como data e hora UTC; valor ilegível vira ausente; não posterior à notificação | Vigilância epidemiológica | 0,000 | 0,000 |
| NU_IDADE_N | Idade, no valor e na unidade informados | Inteiro (texto na leitura) | NU_IDADE_N | Inteiro de 0 até o limite da unidade (30, 11 ou 150) | Vigilância epidemiológica | 0,000 | 0,000 |
| TP_IDADE | Unidade da idade | Categoria codificada | TP_IDADE | 1 dias (0 a 30), 2 meses (0 a 11), 3 anos (0 a 150) | Vigilância epidemiológica | 0,000 | 0,000 |
| DISPNEIA | Dispneia | Categoria codificada | DISPNEIA | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 8,267 | 5,561 |
| DESC_RESP | Desconforto respiratório | Categoria codificada | DESC_RESP | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 8,399 | 7,197 |
| SATURACAO | Saturação de O2 abaixo de 95% | Categoria codificada | SATURACAO | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 15,527 | 15,889 |
| FEBRE | Febre | Categoria codificada | FEBRE | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 9,089 | 9,294 |
| TOSSE | Tosse | Categoria codificada | TOSSE | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 5,477 | 4,234 |
| FADIGA | Fadiga | Categoria codificada | FADIGA | 1 sim, 2 não, 9 ignorado; vazio equivale a ignorado | Equipe de dados (tratamento) e vigilância (definição) | 22,856 | 24,199 |

Observações sobre os percentuais:

- HOSPITAL, UTI, DT_INTERNA e as regras de coorte ficam com 0% em branco depois porque a regra exige o valor. É efeito do filtro, não melhora da fonte.
- DT_ENTUTI tem 72,186% em branco depois porque quem não foi para a UTI não tem data de entrada. A regra de consistência exige a data só quando UTI é 1.
- Nos seis sinais, o percentual em branco depois é menor que o de ignorado ou vazio, porque o código 9 informado também conta como ignorado. Os valores de ignorado ou vazio estão em `percentual_ignorado_ou_vazio_apos` de [qualidade.json](qualidade.json).

## Atributo derivado enviado à API

| Atributo | Descrição | Tipo | Origem | Valores válidos | Responsável (proposta) | Faltante |
|---|---|---|---|---|---|---|
| idade (faixa) | Faixa etária calculada a partir de NU_IDADE_N e TP_IDADE em `scripts/atributos.py` | Inteiro de 0 a 6 | NU_IDADE_N e TP_IDADE | 0 menos de 1 ano, 1 de 1 a 4 anos, 2 de 5 a 17, 3 de 18 a 39, 4 de 40 a 59, 5 de 60 a 79, 6 com 80 anos ou mais. Idade em dias ou meses cai na faixa 0 | Equipe de dados | Não aceita ausente: a API exige a faixa |
| sinais | Os seis sinais acima, enviados com os mesmos códigos | Objeto com seis textos "1", "2" ou "9" | Os seis campos de sinal | Ao menos um sinal com 1 ou 2 | Equipe de dados | Aceita 9, mas rejeita os seis em 9 |

O contrato completo da entrada está em [esquema-entrada.json](esquema-entrada.json). A API rejeita campos extras (`additionalProperties` falso e `fail-on-unknown-properties`).

## Campos de controle da aplicação

Não vêm da ficha SIVEP-Gripe. Estão em `schema.sql`.

| Tabela e campo | Conteúdo | Observação |
|---|---|---|
| usuarios.email, senha, perfil | E-mail de acesso, hash BCrypt e perfil OPERADOR ou GESTOR | Dado pessoal do usuário da aplicação, não do paciente |
| casos.entrada, excluido | Ficha como texto JSON (faixa e seis sinais) e marca de arquivamento | Arquivar é exclusão lógica |
| predicoes.entrada, resultado, faixa, versao, instante, revisao | Entrada usada, resultado, faixa de risco, versão do modelo, momento e marca de pedido de revisão | `revisao` é um indicador verdadeiro ou falso |
