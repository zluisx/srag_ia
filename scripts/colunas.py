"""Destino e justificativa de cada coluna do extrato do SIVEP-Gripe.

A classificação é determinística e depende só do nome da coluna. É usada por
scripts/treinar.py ao gerar docs/destino-colunas.tsv. Para regravar a coluna de
motivo a partir do próprio TSV, sem o CSV bruto: python -m scripts.colunas
"""
from pathlib import Path

from scripts.atributos import ENTRADAS

RAIZ = Path(__file__).resolve().parents[1]
TSV = RAIZ / "docs" / "destino-colunas.tsv"

# Mesmos campos de CONTROLE de scripts/treinar.py (usados só na seleção da coorte).
CONTROLE = ["NU_NOTIFIC", "SG_UF_NOT", "HOSPITAL", "UTI", "DT_INTERNA", "DT_ENTUTI",
            "DT_NOTIFIC", "DT_SIN_PRI"]

# Colunas com motivo próprio (vazamento, rótulo, identificador). Texto preservado.
ESPECIFICAS = {
    "UTI": ("rotulo", "Rótulo da resposta."),
    "NU_NOTIFIC": ("coorte", "Identificador usado apenas para deduplicação."),
    "DT_ENTUTI": ("vazamento", "Data do próprio desfecho, usada apenas na definição da coorte."),
    "DT_SAIDUTI": ("vazamento", "Só existe após o desfecho."),
    "EVOLUCAO": ("vazamento", "Resultado da internação."),
    "DT_EVOLUCA": ("vazamento", "Data do desfecho clínico."),
    "DT_ENCERRA": ("vazamento", "Encerramento da investigação."),
    "SUPORT_VEN": ("vazamento", "Suporte pode iniciar após a admissão."),
    "CLASSI_FIN": ("vazamento", "Classificação final retrospectiva."),
    "CRITERIO": ("vazamento", "Critério de confirmação retrospectiva."),
    "DT_NASC": ("identificador", "Identificador indireto; idade agrupada basta."),
}

# Grupos das demais colunas: (categoria, motivo, nomes). A primeira regra que casar vence.
GRUPOS = [
    ("geografica",
     "Geográfica ou de unidade de saúde. Conhecida na admissão, mas fora do escopo mínimo: "
     "o protótipo não usa localização, para limitar reidentificação e viés regional.",
     {"ID_REGIONA", "CO_REGIONA", "ID_MUNICIP", "CO_MUN_NOT", "ID_PAIS", "CO_PAIS", "SG_UF",
      "ID_RG_RESI", "CO_RG_RESI", "ID_MN_RESI", "CO_MUN_RES", "CS_ZONA", "SG_UF_INTE",
      "ID_RG_INTE", "CO_RG_INTE", "ID_MN_INTE", "CO_MU_INTE", "NM_UN_INTE",
      "PAIS_VGM", "CO_PS_VGM", "LO_PS_VGM"}),
    ("demografica",
     "Característica sociodemográfica conhecida na admissão, mas fora do escopo mínimo. "
     "Atributo sensível ou socioeconômico, sem justificativa clínica já validada para o alerta; "
     "evita proxy de discriminação.",
     {"CS_SEXO", "COD_IDADE", "CS_GESTANT", "CS_RACA", "CS_ETINIA", "CS_ESCOL_N", "TEM_CPF",
      "ESTRANG", "PAC_COCBO", "PAC_DSCBO", "POV_CT", "TP_POV_CT"}),
    ("exposicao",
     "Contexto epidemiológico ou de exposição informado na notificação. Possível na admissão, "
     "mas fora do escopo mínimo e de preenchimento sujeito a revisão posterior.",
     {"NOSOCOMIAL", "AVE_SUINO", "OUT_ANIM", "SURTO_SG"}),
    ("sintoma_extra",
     "Sinal ou sintoma observável na admissão, mas fora do escopo mínimo de seis sinais. "
     "Candidato a versão futura, após avaliar disponibilidade à beira do leito.",
     {"GARGANTA", "DIARREIA", "VOMITO", "OUTRO_SIN", "OUTRO_DES", "DOR_ABD", "PERD_OLFT",
      "PERD_PALA"}),
    ("comorbidade",
     "Comorbidade ou fator de risco fora das doze doenças prévias do modelo (resumo, texto livre, IMC, "
     "tabagismo ou 'outros'). Disponível na admissão, mas fora do escopo mínimo; o preenchimento pode ser retrospectivo.",
     {"FATOR_RISC", "PUERPERA", "CARDIOPATI", "HEMATOLOGI", "SIND_DOWN", "HEPATICA", "ASMA",
      "DIABETES", "NEUROLOGIC", "PNEUMOPATI", "IMUNODEPRE", "RENAL", "OBESIDADE", "OBES_IMC",
      "OUT_MORBI", "MORB_DESC", "TABAG"}),
    ("vacinacao",
     "Histórico de vacinação. Fora do escopo mínimo: depende de conferência de cartão ou "
     "registro, costuma ser incompleto ou preenchido depois da admissão, e inclui datas, "
     "fabricantes e lotes sem valor preditivo claro.",
     {"VACINA", "DT_UT_DOSE", "MAE_VAC", "DT_VAC_MAE", "M_AMAMENTA", "DT_DOSEUNI", "DT_1_DOSE",
      "DT_2_DOSE", "VACINA_COV", "DOSE_1_COV", "DOSE_2_COV", "DOSE_REF", "DOSE_2REF",
      "DOSE_ADIC", "DOS_RE_BI", "FAB_COV_1", "FAB_COV_2", "FAB_COVRF", "FAB_COVRF2",
      "FAB_ADIC", "FAB_RE_BI", "LOTE_1_COV", "LOTE_2_COV", "LOTE_REF", "LOTE_REF2",
      "LOTE_ADIC", "LOT_RE_BI", "FNT_IN_COV"}),
    ("tratamento",
     "Tratamento ou conduta. Posterior ou concomitante à admissão, portanto indisponível no "
     "momento da decisão.",
     {"ANTIVIRAL", "TP_ANTIVIR", "OUT_ANTIV", "DT_ANTIVIR", "TRAT_COV", "TIPO_TRAT",
      "DT_TRT_COV", "OUT_TRAT"}),
    ("proxy_gravidade",
     "Resultado de exame de imagem pedido após a avaliação clínica. Posterior à admissão e "
     "proxy da gravidade e da conduta, o que pode revelar o desfecho.",
     {"RAIOX_RES", "RAIOX_OUT", "TOMO_RES", "TOMO_OUT"}),
    ("exame",
     "Coleta, exame ou resultado laboratorial e de imagem. Posterior à admissão: o resultado "
     "não existe no momento da decisão.",
     {"DT_RAIOX", "AMOSTRA", "DT_COLETA", "TP_AMOSTRA", "OUT_AMOST", "PCR_RESUL", "DT_PCR",
      "POS_PCRFLU", "TP_FLU_PCR", "PCR_FLUASU", "FLUASU_OUT", "PCR_FLUBLI", "FLUBLI_OUT",
      "POS_PCROUT", "PCR_VSR", "PCR_PARA1", "PCR_PARA2", "PCR_PARA3", "PCR_PARA4", "PCR_ADENO",
      "PCR_METAP", "PCR_BOCA", "PCR_RINO", "PCR_OUTRO", "DS_PCR_OUT", "PCR_SARS2", "DT_TOMO",
      "TP_TES_AN", "DT_RES_AN", "RES_AN", "POS_AN_FLU", "TP_FLU_AN", "POS_AN_OUT", "AN_SARS2",
      "AN_VSR", "AN_PARA1", "AN_PARA2", "AN_PARA3", "AN_ADENO", "AN_OUTRO", "DS_AN_OUT",
      "TP_AM_SOR", "SOR_OUT", "DT_CO_SOR", "TP_SOR", "OUT_SOR", "DT_RES", "RES_IGG", "RES_IGM",
      "RES_IGA"}),
    ("investigacao",
     "Classificação, investigação ou vigilância genômica. Posterior à admissão e retrospectiva, "
     "preenchida na investigação do caso.",
     {"CLASSI_OUT", "HISTO_VGM", "DT_VGM", "DT_RT_VGM", "VG_OMS", "VG_OMSOUT", "VG_LIN",
      "VG_MET", "VG_METOUT", "VG_DTRES", "VG_ENC", "VG_REINF", "VG_CODEST", "REINF"}),
    ("administrativa",
     "Administrativa ou de notificação. Semana epidemiológica derivada de datas já usadas na "
     "cronologia, ou data de digitação posterior à admissão; sem valor clínico para o alerta.",
     {"SEM_NOT", "SEM_PRI", "DT_DIGITA"}),
]

MOTIVO_DATA = ("Data de evento clínico ou administrativo, sem garantia de ordem em relação à "
               "admissão. Fora do escopo mínimo.")
MOTIVO_RESIDUAL = ("Campo administrativo ou de vigilância, fora do escopo mínimo de idade e "
                   "sinais na admissão.")


def classificar(coluna, entradas=ENTRADAS, controle=CONTROLE):
    """Devolve (categoria, motivo) da coluna. Depende só do nome."""
    if coluna in ESPECIFICAS:
        return ESPECIFICAS[coluna]
    if coluna in entradas:
        return "entrada", "Entrada do pipeline."
    if coluna in controle:
        return "coorte", "Seleção da coorte ou verificação de cronologia."
    for categoria, motivo, nomes in GRUPOS:
        if coluna in nomes:
            return categoria, motivo
    if coluna.startswith("DT_"):
        return "data", MOTIVO_DATA
    return "residual", MOTIVO_RESIDUAL


def motivo(coluna, entradas=ENTRADAS, controle=CONTROLE):
    return classificar(coluna, entradas, controle)[1]


def linhas_tsv(colunas, entradas=ENTRADAS, controle=CONTROLE):
    return ["campo\tuso_ou_motivo", *(f"{c}\t{motivo(c, entradas, controle)}" for c in colunas)]


def gravar_tsv(colunas, destino=TSV, entradas=ENTRADAS, controle=CONTROLE):
    texto = "\r\n".join(linhas_tsv(colunas, entradas, controle)) + "\r\n"
    destino.write_bytes(texto.encode("utf-8"))


def regravar_a_partir_do_tsv(destino=TSV):
    """Relê os nomes do TSV atual e regrava só a coluna de motivo, sem o CSV bruto."""
    linhas = destino.read_text(encoding="utf-8").splitlines()
    colunas = [linha.split("\t")[0] for linha in linhas[1:] if linha.strip()]
    gravar_tsv(colunas, destino)
    return colunas


if __name__ == "__main__":
    nomes = regravar_a_partir_do_tsv()
    contagem = {}
    for nome in nomes:
        categoria = classificar(nome)[0]
        contagem[categoria] = contagem.get(categoria, 0) + 1
    print(f"{len(nomes)} colunas regravadas em {TSV}")
    for categoria, n in sorted(contagem.items(), key=lambda par: -par[1]):
        print(f"  {categoria}: {n}")
