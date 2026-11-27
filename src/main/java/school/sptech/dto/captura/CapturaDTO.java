package school.sptech.dto.captura;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

// Uma linha (captura) dos arquivos .jsonl de 03-gold/metricas/.
// Cada captura traz todos os componentes (cpu, ram, swap, disco, rede) juntos.
@JsonIgnoreProperties(ignoreUnknown = true)
public record CapturaDTO(
        @JsonProperty("id_empresa")
        Integer idEmpresa,

        @JsonProperty("id_embarcado")
        Integer idEmbarcado,

        @JsonProperty("endereco_mac")
        String enderecoMac,

        String timestamp,

        Map<String, ComponenteDTO> componentes
) {}
