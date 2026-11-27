package school.sptech.dto.captura;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

// Ignora campos não declarados nesta Classe (ex.: por_nucleo)
@JsonIgnoreProperties(ignoreUnknown = true)
public record MetricaDTO(
        String nome,

        SITUACAO situacao,

        @JsonProperty("unidade_medida")
        String unidadeMedida,

        Double valor,

        @JsonProperty("valor_pct")
        Double valorPct,

        Double total,

        @JsonProperty("limite_max")
        Double limiteMax,

        @JsonProperty("limite_min")
        Double limiteMin
) {}
