# Linhagem dos dados

Este documento mostra o caminho do dado desde o extrato bruto até a predição gravada, com o identificador de versão de cada etapa. Só aparece como existente o que está no código ou nos arquivos do repositório. O que ainda não existe está marcado como **proposto**. Visão geral em [governanca.md](governanca.md). O texto é gerado por `python -m scripts.gerar_catalogo`.

## Diagrama

```mermaid
flowchart LR
    A["1. Bruto<br/>INFLUD26-23-11-2026.csv<br/>SHA-256 83db6564...a991"]
    B["2. Tratado<br/>regras de treinar.py (selecionar_coorte)<br/>14.035 fichas<br/>sem arquivo nem hash próprio"]
    C["3. Treino<br/>divisão 80/20, semente 42<br/>validação cruzada em 5 partes<br/>metadados.json: treino (data e hora)"]
    D["4. Modelo<br/>coeficientes.json (regressão logística)<br/>metadados.json e pipeline.joblib<br/>versão uti-dcbf6670de2e"]
    E["5. Predição<br/>tabela predicoes<br/>versao, entrada, resultado, instante"]
    A -->|"baixar_base.py confere o SHA-256"| B
    B -->|"qualidade.json e destino-colunas.tsv"| C
    C --> D
    D -->|"ModeloService.java aplica os coeficientes"| E
    B -.->|"proposto: commit do script e hash do tratado"| D
```

Legenda: linha cheia é fluxo que existe. A linha tracejada é um vínculo proposto que ainda não existe.

## Etapas e identificadores

| Etapa | Artefato | Código responsável | Identificador de versão que existe | Proposto, ainda não existe |
|---|---|---|---|---|
| 1. Bruto | `INFLUD26-23-11-2026.csv` (não versionado, listado em `.gitignore`) | `scripts/baixar_base.py` | SHA-256 do arquivo, fixado em `baixar_base.py` e gravado em `metadados.json` (campos `sha256` e `arquivo`) | Nenhum |
| 2. Tratado | Tabela em memória com as 8 colunas de controle e as 20 de entrada, após 9 regras | `scripts/treinar.py`, função `selecionar_coorte` | Contagens por regra em `docs/qualidade.json` e em `metadados.json` (campo `coorte`); inventário das colunas em `docs/destino-colunas.tsv` | Gravar o tratado em arquivo com hash (hoje ele não é persistido e não tem hash) |
| 3. Treino | Divisão 80/20 estratificada, validação cruzada em 5 partes, busca de `C` e da árvore por `GridSearchCV`, limiar por sensibilidade-alvo | `scripts/treinar.py`, função `treinar` | Semente 42 (constante `SEMENTE`) e data e hora do treino em `metadados.json` (campo `treino`) | Registrar commit do script e versões das bibliotecas em `metadados.json` |
| 4. Modelo | `coeficientes.json`, `metadados.json`, `modelo/pipeline.joblib` | `scripts/treinar.py` | Versão `uti-` mais 12 caracteres do SHA-256 de origem, coeficientes, limiar e limiar de risco alto. Valor atual: `uti-dcbf6670de2e` | Incluir o commit do script na composição da versão |
| 5. Predição | Linha em `predicoes` | `AnaliseService.java`, `CasoRepository.salvarPredicao` | Coluna `versao` (versão do modelo), `entrada`, `resultado`, `instante`, `usuario_id` e `caso_id` | Registrar também o SHA-256 do `coeficientes.json` carregado |

## Pontos de atenção

- A versão do modelo é um hash dos valores completos. Em outra máquina ou versão de biblioteca, o mesmo treino pode dar coeficientes diferentes na 11ª casa decimal e, portanto, outro identificador, sem mudar o modelo na prática. O teste `EquivalenciaPythonTest` prova que o Java reproduz o `pipeline.joblib` com diferença de ordem 1e-16.
- O `pipeline.joblib` serve ao ambiente Python (scikit-learn do `requirements.txt`). A aplicação Java não o carrega: ela lê `coeficientes.json` e `metadados.json`.
- Cada predição guarda a entrada que a produziu, então é possível reconstituir o resultado antigo mesmo depois de editar a ficha. Arquivar uma ficha preserva as predições.
- Para reproduzir a linhagem, rode `python -m scripts.treinar caminho/do/arquivo.csv` com o CSV de SHA-256 igual ao registrado.
