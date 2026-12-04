"""Gera o dicionário de dados, a linhagem (docs/linhagem.md) e a tabela de classificação da governança.

Uso (na raiz do projeto, depois de treinar):
    python -m scripts.gerar_catalogo

Tudo o que é número vem de docs/qualidade.json e de metadados.json; nada é digitado à mão. Cada campo lido
pelo pipeline (CONTROLE e ENTRADAS) tem descrição, tipo, origem, valores válidos, responsável, % em branco,
classificação LGPD, confidencialidade e justificativa. O teste tests/test_catalogo.py confere que nenhum campo
do modelo ficou de fora.
"""
import json
import re
from pathlib import Path

from scripts.atributos import COMORBIDADES, IDADES, SINAIS
from scripts.colunas import CONTROLE

RAIZ = Path(__file__).resolve().parents[1]
DOCS = RAIZ / "docs"
METADADOS = RAIZ / "backend/src/main/resources/modelo/metadados.json"
INICIO, FIM = "<!-- catalogo:inicio -->", "<!-- catalogo:fim -->"
INICIO_V, FIM_V = "<!-- vazamento:inicio -->", "<!-- vazamento:fim -->"

VIGILANCIA = "Vigilância epidemiológica"
DADOS = "Equipe de dados (tratamento) e vigilância (definição)"
CODIGOS = "1 sim, 2 não, 9 ignorado; vazio equivale a ignorado"

# nome -> (descrição, tipo, valores válidos, responsável, LGPD, confidencialidade, justificativa)
CAMPOS = {
    "NU_NOTIFIC": ("Número da notificação", "Texto", "Texto não vazio e sem repetição na base do Nordeste", VIGILANCIA,
                   "Pessoal", "Restrito", "Liga a ficha a uma notificação e, por ela, a uma pessoa. Só é usado para checar unicidade"),
    "SG_UF_NOT": ("Sigla da UF notificadora", "Texto (2 letras)", "AL, BA, CE, MA, PB, PE, PI, RN, SE (recorte do Nordeste)", VIGILANCIA,
                  "Não pessoal (isolada)", "Público", "Informação territorial ampla. Em combinação com outros campos entra na análise de quase-identificadores"),
    "HOSPITAL": ("Paciente foi hospitalizado", "Categoria codificada", "Mantido só o código 1 (sim); 2, 9 e vazio são excluídos", VIGILANCIA,
                 "Pessoal sensível", "Restrito", "Dado de saúde associado à ficha"),
    "UTI": ("Paciente internado em UTI (alvo)", "Categoria codificada", "Mantidos 1 e 2; 9 e vazio são excluídos", VIGILANCIA,
            "Pessoal sensível", "Restrito", "Dado de saúde e alvo do modelo"),
    "DT_INTERNA": ("Data da internação", "Data", "Data ISO 8601 lida como UTC; ilegível vira ausente; mantido o ano de admissão do estudo", VIGILANCIA,
                   "Pessoal sensível", "Restrito", "Data de evento de saúde. Datas completas aumentam muito a chance de reidentificação"),
    "DT_ENTUTI": ("Data de entrada na UTI", "Data", "Vazia quando UTI é 2; quando UTI é 1 e informada, não anterior à admissão", VIGILANCIA,
                  "Pessoal sensível", "Restrito", "Data de evento de saúde ligada ao desfecho. Usada só para checar a cronologia"),
    "DT_NOTIFIC": ("Data da notificação", "Data", "Entre os primeiros sintomas e a internação", VIGILANCIA,
                   "Pessoal", "Confidencial", "Data administrativa. Vira informação de saúde quando está junto da ficha"),
    "DT_SIN_PRI": ("Data dos primeiros sintomas", "Data", "Não posterior à notificação", VIGILANCIA,
                   "Pessoal sensível", "Restrito", "Data de início de sintomas, dado de saúde"),
    "NU_IDADE_N": ("Idade, no valor e na unidade informados", "Inteiro (texto na leitura)", "Inteiro de 0 até o limite da unidade (30, 11 ou 150)", VIGILANCIA,
                   "Pessoal", "Restrito", "Idade exata é identificador indireto; entra no modelo só como faixa"),
    "TP_IDADE": ("Unidade da idade", "Categoria codificada", "1 dias (0 a 30), 2 meses (0 a 11), 3 anos (0 a 150)", VIGILANCIA,
                 "Pessoal", "Restrito", "Só tem sentido junto de NU_IDADE_N"),
}
# Item da ficha de SRAG hospitalizado no dicionário oficial do SIVEP-Gripe (25/05/2023).
ORIGEM = {
    "NU_NOTIFIC": "Nº do registro (campo interno)", "DT_NOTIFIC": "Item 1, data de preenchimento da ficha",
    "DT_SIN_PRI": "Item 2, data de 1ºs sintomas", "SG_UF_NOT": "Item 3, UF de notificação",
    "NU_IDADE_N": "Item 13, idade", "TP_IDADE": "Item 13, tipo da idade", "HOSPITAL": "Item 48, houve internação",
    "DT_INTERNA": "Item 49, data da internação", "UTI": "Item 53, internado em UTI", "DT_ENTUTI": "Item 54, data da entrada na UTI",
}
for _campo in SINAIS:
    ORIGEM[_campo] = "Item 34, sinais e sintomas"
for _campo in COMORBIDADES:
    ORIGEM[_campo] = "Item 35, fatores de risco"

DESCRICAO_SINAL = {"DISPNEIA": "Dispneia", "DESC_RESP": "Desconforto respiratório", "SATURACAO": "Saturação de O2 abaixo de 95%",
                   "FEBRE": "Febre", "TOSSE": "Tosse", "FADIGA": "Fadiga"}
for campo in SINAIS:
    CAMPOS[campo] = (DESCRICAO_SINAL[campo], "Categoria codificada", CODIGOS, DADOS,
                     "Pessoal sensível", "Restrito", "Sinal clínico de cada pessoa. Entrada do modelo")
JUSTIFICATIVA_COMORBIDADE = {
    "PUERPERA": "Condição restrita a um grupo pequeno; combinada com a faixa etária pode apontar uma pessoa",
    "SIND_DOWN": "Condição rara; combinada com a faixa etária pode apontar uma pessoa",
}
for campo, nome in COMORBIDADES.items():
    CAMPOS[campo] = (nome + " (doença prévia)", "Categoria codificada", "1 sim, 2 não, 9 ignorado. Só o código 1 conta como presença; 2, 9 e vazio contam como ausência",
                     DADOS, "Pessoal sensível", "Restrito",
                     JUSTIFICATIVA_COMORBIDADE.get(campo, "Dado de saúde (história clínica). Entrada do modelo; a ausência de registro não é negação da doença"))


def pct(valor):
    return f"{valor:.3f}".replace(".", ",")


def milhar(numero):
    return f"{numero:,}".replace(",", ".")


def carregar():
    return (json.loads(METADADOS.read_text(encoding="utf-8")),
            json.loads((DOCS / "qualidade.json").read_text(encoding="utf-8")))


def campos_na_ordem():
    return [*CONTROLE, "NU_IDADE_N", "TP_IDADE", *SINAIS, *COMORBIDADES]


def dicionario(meta, q):
    antes, depois = q["percentual_em_branco_antes_nordeste"], q["percentual_em_branco_apos"]
    fluxo = list(meta["coorte"].items())
    n_antes, n_depois = fluxo[0][1], fluxo[-1][1]
    campos = campos_na_ordem()
    linhas = [
        "# Dicionário de dados", "",
        f"Este documento detalha os {len(campos)} campos da base SIVEP-Gripe que o pipeline lê (`CONTROLE` e `ENTRADAS` em `scripts/treinar.py`), "
        "mais os atributos derivados que a API recebe. Os demais campos das 194 colunas do extrato não são lidos; o destino de cada um está em "
        "[destino-colunas.tsv](destino-colunas.tsv). O texto é **gerado** por `python -m scripts.gerar_catalogo` a partir de `qualidade.json` e `metadados.json`.", "",
        "## Como ler", "",
        f"- **Origem.** Todos os campos vêm do extrato nacional SIVEP-Gripe (arquivo `{meta['arquivo']}`, identificado por SHA-256 em `metadados.json`) e mantêm o nome da ficha. O significado oficial está no dicionário de dados do Ministério da Saúde (SIVEP-Gripe, 25/05/2023).",
        "- **Responsável.** Os responsáveis são **proposta, a confirmar pela equipe**. A definição dos campos é da vigilância epidemiológica; o tratamento no pipeline é da equipe de dados (papéis em [governanca.md](governanca.md)).",
        f"- **Percentuais.** Vêm exclusivamente de [qualidade.json](qualidade.json). \"Antes\" é o percentual em branco nas {milhar(n_antes)} notificações do Nordeste. \"Depois\" é o percentual em branco nas {milhar(n_depois)} fichas que sobram após todas as regras.",
        "- **Leitura.** O pipeline lê tudo como texto (`dtype=str`). Vazio nos sinais vira 9 (ignorado); nas doenças prévias, 9 e vazio contam como ausência.", "",
        "## Campos usados no pipeline", "",
        "| Campo | Descrição | Tipo | Origem (ficha SIVEP-Gripe) | Valores válidos | Responsável (proposta) | % em branco antes | % em branco depois |",
        "|---|---|---|---|---|---|---:|---:|",
    ]
    for c in campos:
        d, t, v, r, *_ = CAMPOS[c]
        linhas.append(f"| {c} | {d} | {t} | {ORIGEM[c]} | {v} | {r} | {pct(antes[c])} | {pct(depois[c])} |")
    linhas += [
        "", "Observações sobre os percentuais:", "",
        "- HOSPITAL, UTI, DT_INTERNA e as regras de coorte ficam com 0% em branco depois porque a regra exige o valor. É efeito do filtro, não melhora da fonte.",
        "- DT_ENTUTI fica em branco para quem não foi à UTI: a regra de consistência exige a data só quando faz sentido.",
        "- Nas doze doenças prévias, cerca de três quartos da base está em branco. O treino trata ausência como \"não\" (só o código 1 conta), porque o branco costuma refletir o preenchimento da ficha e não o estado clínico. É uma limitação, descrita no model card.", "",
        "## Atributos derivados enviados à API", "",
        "| Atributo | Descrição | Valores válidos |", "|---|---|---|",
        f"| idade (faixa) | Faixa etária calculada de NU_IDADE_N e TP_IDADE em `scripts/atributos.py` | Inteiro de 0 a {len(IDADES) - 1}: " + "; ".join(f"{i} = {n.lower()}" for i, n in enumerate(IDADES)) + " |",
        "| sinais | Os seis sinais, com os mesmos códigos | Objeto com seis textos \"1\", \"2\" ou \"9\"; ao menos um com 1 ou 2 |",
        "| comorbidades | As doze doenças prévias, com os mesmos códigos | Objeto com doze textos \"1\", \"2\" ou \"9\" |", "",
        "O contrato completo da entrada está em [esquema-entrada.json](esquema-entrada.json). A API rejeita campos extras (`additionalProperties` falso e `fail-on-unknown-properties`).", "",
        "## Campos de controle da aplicação", "",
        "Não vêm da ficha SIVEP-Gripe. Estão em `schema.sql`.", "",
        "| Tabela e campo | Conteúdo | Observação |", "|---|---|---|",
        "| usuarios.email, senha, perfil, ativo | E-mail de acesso, hash BCrypt, perfil OPERADOR ou GESTOR e situação da conta | Dado pessoal do usuário da aplicação, não do paciente |",
        "| casos.entrada, excluido | Ficha como texto JSON (faixa, seis sinais e doze doenças prévias) e marca de arquivamento | Arquivar é exclusão lógica |",
        "| predicoes.entrada, resultado, faixa, versao, instante, revisao | Entrada usada, resultado (probabilidade, faixa e fatores), versão do modelo, momento e marca de pedido de revisão | `revisao` é um indicador verdadeiro ou falso |",
        "| operacoes_auditoria, refresh_tokens | Trilha de operações e sessões renovadas (só o hash do token) | Sem dado clínico |", "",
    ]
    return "\n".join(linhas)


def tabela_classificacao():
    grupos = [
        ("NU_NOTIFIC", ["NU_NOTIFIC"]), ("SG_UF_NOT", ["SG_UF_NOT"]), ("HOSPITAL", ["HOSPITAL"]), ("UTI", ["UTI"]),
        ("DT_INTERNA", ["DT_INTERNA"]), ("DT_ENTUTI", ["DT_ENTUTI"]), ("DT_NOTIFIC", ["DT_NOTIFIC"]), ("DT_SIN_PRI", ["DT_SIN_PRI"]),
        ("NU_IDADE_N", ["NU_IDADE_N"]), ("TP_IDADE", ["TP_IDADE"]), (", ".join(SINAIS), list(SINAIS)),
        (", ".join(c for c in COMORBIDADES if c not in JUSTIFICATIVA_COMORBIDADE), [c for c in COMORBIDADES if c not in JUSTIFICATIVA_COMORBIDADE]),
        ("PUERPERA", ["PUERPERA"]), ("SIND_DOWN", ["SIND_DOWN"]),
    ]
    linhas = ["| Campo | LGPD | Confidencialidade | Justificativa quando não é óbvio |", "|---|---|---|---|"]
    for rotulo, membros in grupos:
        *_, lgpd, conf, just = CAMPOS[membros[0]]
        linhas.append(f"| {rotulo} | {lgpd} | {conf} | {just} |")
    linhas += [
        "| idade (faixa, atributo derivado enviado à API) | Pessoal | Confidencial | A generalização em 7 faixas reduz o poder de identificação, mas a faixa ainda descreve uma pessoa |",
        "| Coeficientes da regressão (`coeficientes.json`) e metadados | Não pessoal | Interno | Agregado do modelo, sem registro individual. Não contém linha da base |",
    ]
    return "\n".join(linhas)


def aplicar_na_governanca():
    caminho = DOCS / "governanca.md"
    texto = caminho.read_text(encoding="utf-8")
    bloco = f"{INICIO}\n{tabela_classificacao()}\n{FIM}"
    if INICIO in texto:
        texto = re.sub(re.escape(INICIO) + r".*?" + re.escape(FIM), lambda _: bloco, texto, flags=re.S)
    else:
        texto = re.sub(r"\| Campo \| LGPD \|.*?\n\n(?=A coluna de confidencialidade)", lambda _: bloco + "\n\n", texto, count=1, flags=re.S)
    caminho.write_text(texto, encoding="utf-8")


def linhagem(meta, q):
    fluxo = list(meta["coorte"].items())
    sha = meta["sha256"]
    versao = meta["versao"]
    return f"""# Linhagem dos dados

Este documento mostra o caminho do dado desde o extrato bruto até a predição gravada, com o identificador de versão de cada etapa. Só aparece como existente o que está no código ou nos arquivos do repositório. O que ainda não existe está marcado como **proposto**. Visão geral em [governanca.md](governanca.md). O texto é gerado por `python -m scripts.gerar_catalogo`.

## Diagrama

```mermaid
flowchart LR
    A["1. Bruto<br/>{meta['arquivo']}<br/>SHA-256 {sha[:8]}...{sha[-4:]}"]
    B["2. Tratado<br/>regras de treinar.py (selecionar_coorte)<br/>{milhar(fluxo[-1][1])} fichas<br/>sem arquivo nem hash próprio"]
    C["3. Treino<br/>divisão 80/20, semente 42<br/>validação cruzada em 5 partes<br/>metadados.json: treino (data e hora)"]
    D["4. Modelo<br/>coeficientes.json (regressão logística)<br/>metadados.json e pipeline.joblib<br/>versão {versao}"]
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
| 1. Bruto | `{meta['arquivo']}` (não versionado, listado em `.gitignore`) | `scripts/baixar_base.py` | SHA-256 do arquivo, fixado em `baixar_base.py` e gravado em `metadados.json` (campos `sha256` e `arquivo`) | Nenhum |
| 2. Tratado | Tabela em memória com as {len(CONTROLE)} colunas de controle e as {len(campos_na_ordem()) - len(CONTROLE)} de entrada, após {len(fluxo) - 1} regras | `scripts/treinar.py`, função `selecionar_coorte` | Contagens por regra em `docs/qualidade.json` e em `metadados.json` (campo `coorte`); inventário das colunas em `docs/destino-colunas.tsv` | Gravar o tratado em arquivo com hash (hoje ele não é persistido e não tem hash) |
| 3. Treino | Divisão 80/20 estratificada, validação cruzada em 5 partes, busca de `C` e da árvore por `GridSearchCV`, limiar por sensibilidade-alvo | `scripts/treinar.py`, função `treinar` | Semente 42 (constante `SEMENTE`) e data e hora do treino em `metadados.json` (campo `treino`) | Registrar commit do script e versões das bibliotecas em `metadados.json` |
| 4. Modelo | `coeficientes.json`, `metadados.json`, `modelo/pipeline.joblib` | `scripts/treinar.py` | Versão `uti-` mais 12 caracteres do SHA-256 de origem, coeficientes, limiar e limiar de risco alto. Valor atual: `{versao}` | Incluir o commit do script na composição da versão |
| 5. Predição | Linha em `predicoes` | `AnaliseService.java`, `CasoRepository.salvarPredicao` | Coluna `versao` (versão do modelo), `entrada`, `resultado`, `instante`, `usuario_id` e `caso_id` | Registrar também o SHA-256 do `coeficientes.json` carregado |

## Pontos de atenção

- A versão do modelo é um hash dos valores completos. Em outra máquina ou versão de biblioteca, o mesmo treino pode dar coeficientes diferentes na 11ª casa decimal e, portanto, outro identificador, sem mudar o modelo na prática. O teste `EquivalenciaPythonTest` prova que o Java reproduz o `pipeline.joblib` com diferença de ordem 1e-16.
- O `pipeline.joblib` serve ao ambiente Python (scikit-learn do `requirements.txt`). A aplicação Java não o carrega: ela lê `coeficientes.json` e `metadados.json`.
- Cada predição guarda a entrada que a produziu, então é possível reconstituir o resultado antigo mesmo depois de editar a ficha. Arquivar uma ficha preserva as predições.
- Para reproduzir a linhagem, rode `python -m scripts.treinar caminho/do/arquivo.csv` com o CSV de SHA-256 igual ao registrado.
"""


def secao_vazamento(meta):
    """Resumo das 194 colunas por destino: entradas, coorte, vazamento e minimização."""
    from collections import defaultdict
    from scripts.atributos import ENTRADAS
    from scripts.colunas import classificar
    colunas = [l.split("\t")[0] for l in (DOCS / "destino-colunas.tsv").read_text(encoding="utf-8").splitlines()[1:] if l.strip()]
    grupos = defaultdict(list)
    for coluna in colunas:
        categoria, motivo = classificar(coluna, ENTRADAS, CONTROLE)
        grupos[categoria].append((coluna, motivo))
    VAZAMENTO = ["vazamento", "exame", "investigacao", "tratamento", "proxy_gravidade"]
    MINIMIZACAO = ["vacinacao", "geografica", "demografica", "sintoma_extra", "comorbidade", "exposicao", "administrativa", "identificador", "residual"]

    def linhas(categorias):
        saida = []
        for c in sorted((c for c in categorias if c in grupos), key=lambda c: -len(grupos[c])):
            nomes = [n for n, _ in grupos[c]]
            exemplo = ", ".join(f"`{n}`" for n in nomes[:5]) + (" ..." if len(nomes) > 5 else "")
            distintos = list(dict.fromkeys(m for _, m in grupos[c]))
            if len(distintos) == 1:
                motivo = distintos[0]
            else:  # grupo heterogêneo: cada motivo com as colunas a que se aplica
                motivo = " ".join(f"**{', '.join(f'`{x}`' for x, mm in grupos[c] if mm == m)}**: {m}" for m in distintos)
            saida.append(f"| {len(nomes)} | {exemplo} | {motivo} |")
        return saida

    total_v = sum(len(grupos[c]) for c in VAZAMENTO if c in grupos)
    total_m = sum(len(grupos[c]) for c in MINIMIZACAO if c in grupos)
    entradas, coorte = len(grupos.get("entrada", [])), len(grupos.get("coorte", [])) + len(grupos.get("rotulo", []))
    topo = (f"## Vazamento e destino das colunas\n\n"
            f"O extrato tem {len(colunas)} colunas e todas têm destino e motivo em [destino-colunas.tsv](destino-colunas.tsv), gerado por regras de nome em `scripts/colunas.py`. "
            f"{entradas} entram no pipeline, {coorte} só definem a coorte ou o rótulo, **{total_v} são removidas por vazamento ou por não existirem no momento da decisão** e {total_m} por minimização (finalidade e necessidade, LGPD).\n\n"
            "Removidas por vazamento ou indisponibilidade na admissão (revelam o desfecho, ocorrem depois da admissão ou são proxy de gravidade):\n\n"
            "| Colunas | Exemplos | Motivo |\n|---:|---|---|\n" + "\n".join(linhas(VAZAMENTO)) +
            "\n\nRemovidas por minimização (disponíveis na admissão, mas desnecessárias para a finalidade ou sensíveis):\n\n"
            "| Colunas | Exemplos | Motivo |\n|---:|---|---|\n" + "\n".join(linhas(MINIMIZACAO)) + "\n")
    return topo


def aplicar_no_model_card(meta):
    caminho = DOCS / "model-card.md"
    texto = caminho.read_text(encoding="utf-8")
    bloco = f"{INICIO_V}\n{secao_vazamento(meta)}\n{FIM_V}"
    if INICIO_V in texto:
        texto = re.sub(re.escape(INICIO_V) + r".*?" + re.escape(FIM_V), lambda _: bloco, texto, flags=re.S)
    else:
        texto = texto.replace("## Treinamento e escolha", bloco + "\n\n## Treinamento e escolha", 1)
    caminho.write_text(texto, encoding="utf-8")


def main():
    meta, q = carregar()
    (DOCS / "dicionario-de-dados.md").write_text(dicionario(meta, q), encoding="utf-8")
    (DOCS / "linhagem.md").write_text(linhagem(meta, q), encoding="utf-8")
    aplicar_na_governanca()
    aplicar_no_model_card(meta)
    print(f"dicionário e tabela de classificação gerados para {len(campos_na_ordem())} campos (modelo {meta['versao']})")


if __name__ == "__main__":
    main()
