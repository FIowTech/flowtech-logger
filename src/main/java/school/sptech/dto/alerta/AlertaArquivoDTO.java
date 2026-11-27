package school.sptech.dto.alerta;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

// Conteúdo do arquivo JSON gravado em 03-gold/alertas/ano=.../hora=.../<MAC>_<HHmmss>.json
public record AlertaArquivoDTO(
        @JsonProperty("id_embarcado")
        Integer idEmbarcado,

        @JsonProperty("id_empresa")
        Integer idEmpresa,

        @JsonProperty("endereco_mac")
        String enderecoMac,

        String apelido,

        String modelo,

        String situacao,

        String nivel,

        @JsonProperty("gerado_em")
        String geradoEm,

        List<AlertaItemDTO> alertas,

        JiraInfoDTO jira
) {}
