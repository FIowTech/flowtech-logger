package school.sptech.dto.alerta;

import com.fasterxml.jackson.annotation.JsonProperty;

public record JiraInfoDTO(
        @JsonProperty("issue_criada")
        Boolean issueCriada,

        @JsonProperty("issue_key")
        String issueKey
) {}
