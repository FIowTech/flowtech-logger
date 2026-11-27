package school.sptech.dto.alerta;

import com.fasterxml.jackson.annotation.JsonProperty;

// Um alerta (métrica fora do padrão) dentro do arquivo de alertas do embarcado.
// Os nomes dos campos seguem o formato que o goldService da web já usa em "alertas".
// Se a mesma métrica ficou fora do padrão várias vezes na hora, vem um único item
// (a ocorrência mais grave e mais recente) e "ocorrencias" diz quantas vezes aconteceu.
public record AlertaItemDTO(
        String componente,

        String parametro,

        Double valor,

        @JsonProperty("unidade_medida")
        String unidadeMedida,

        @JsonProperty("limite_min")
        Double limiteMin,

        @JsonProperty("limite_max")
        Double limiteMax,

        String situacao,

        String nivel,

        String momento,

        Integer ocorrencias
) {}
