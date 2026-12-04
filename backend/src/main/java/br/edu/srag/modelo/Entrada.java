package br.edu.srag.modelo;

import java.util.*;
import io.swagger.v3.oas.annotations.media.Schema;
public record Entrada(@Schema(description="Índice da faixa etária, de 0 a 6", example="4") Integer idade,
               @Schema(description="Seis sinais. Use 1 para sim, 2 para não ou 9 para ignorado. Ao menos um deve ser 1 ou 2.",
                 example="{\"DISPNEIA\":\"1\",\"DESC_RESP\":\"1\",\"SATURACAO\":\"2\",\"FEBRE\":\"1\",\"TOSSE\":\"1\",\"FADIGA\":\"9\"}")
               Map<String,String> sinais,
               @Schema(description="Doze comorbidades. Use 1 para sim, 2 para não ou 9 para ignorado. Só \"sim\" aumenta a estimativa.",
                 example="{\"PUERPERA\":\"2\",\"CARDIOPATI\":\"1\",\"HEMATOLOGI\":\"2\",\"SIND_DOWN\":\"2\",\"HEPATICA\":\"2\",\"ASMA\":\"2\",\"DIABETES\":\"1\",\"NEUROLOGIC\":\"2\",\"PNEUMOPATI\":\"2\",\"IMUNODEPRE\":\"2\",\"RENAL\":\"2\",\"OBESIDADE\":\"9\"}")
               Map<String,String> comorbidades) {}
