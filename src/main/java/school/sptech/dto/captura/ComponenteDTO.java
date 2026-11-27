package school.sptech.dto.captura;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

// Ignora campos não declarados nesta Classe (ex.: maior_processo, pacotes, load_avg_*)
@JsonIgnoreProperties(ignoreUnknown = true)
public record ComponenteDTO(
        String nome,

        SITUACAO situacao,

        Map<String, MetricaDTO> metricas,

        // Exclusivos de CPU
        @JsonProperty("qtd_nucleos_fisicos")
        Integer qtdNucleosFisicos,

        @JsonProperty("qtd_nucleos_logicos")
        Integer qtdNucleosLogicos
) {}
