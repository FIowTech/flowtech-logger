package school.sptech.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import school.sptech.dto.alerta.AlertaArquivoDTO;
import school.sptech.dto.alerta.AlertaItemDTO;
import school.sptech.dto.alerta.JiraInfoDTO;
import school.sptech.dto.captura.CapturaDTO;
import school.sptech.dto.captura.ComponenteDTO;
import school.sptech.dto.captura.MetricaDTO;
import school.sptech.dto.captura.SITUACAO;
import school.sptech.model.Embarcado;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class AlertaService {
    private final DateTimeFormatter formatoDataHora;
    private final ObjectMapper objectMapper;

    public AlertaService() {
        formatoDataHora = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        objectMapper = new ObjectMapper();
    }

    // Percorre TODAS as capturas do embarcado na hora e transforma em alerta cada métrica cuja
    // situação (já calculada pela ETL SILVER -> GOLD) não seja NORMAL.
    // A mesma métrica (ex.: cpu/uso) que aparece fora do padrão em várias capturas vira um único
    // item: a ocorrência mais grave (e, em empate, a mais recente), com a contagem em "ocorrencias".
    public List<AlertaItemDTO> extrairAlertas(List<CapturaDTO> capturas) {
        System.out.println("[ DEBUG ] Iniciando extracao de alertas para " + capturas.size() + " capturas");
        Map<String, AlertaItemDTO> maisRelevantes = new LinkedHashMap<>();
        Map<String, Integer> ocorrencias = new HashMap<>();

        for (CapturaDTO captura : capturas) {
            if (captura.componentes() == null) continue;

            for (Map.Entry<String, ComponenteDTO> entradaComponente : captura.componentes().entrySet()) {
                ComponenteDTO componente = entradaComponente.getValue();
                if (componente == null || componente.metricas() == null) continue;

                for (Map.Entry<String, MetricaDTO> entradaMetrica : componente.metricas().entrySet()) {
                    MetricaDTO metrica = entradaMetrica.getValue();
                    if (metrica == null || metrica.situacao() == null) continue;
                    if (metrica.situacao() == SITUACAO.NORMAL) continue;

                    String chave = entradaComponente.getKey() + "|" + entradaMetrica.getKey();
                    AlertaItemDTO novo = criarAlerta(
                            entradaComponente.getKey(),
                            entradaMetrica.getKey(),
                            metrica,
                            captura.timestamp()
                    );

                    ocorrencias.merge(chave, 1, Integer::sum);

                    AlertaItemDTO atual = maisRelevantes.get(chave);
                    if (atual == null || ehMaisRelevante(novo, atual)) {
                        maisRelevantes.put(chave, novo);
                    }
                }
            }
        }

        List<AlertaItemDTO> alertas = new ArrayList<>();
        maisRelevantes.forEach((chave, alerta) -> alertas.add(new AlertaItemDTO(
                alerta.componente(),
                alerta.parametro(),
                alerta.valor(),
                alerta.unidadeMedida(),
                alerta.limiteMin(),
                alerta.limiteMax(),
                alerta.situacao(),
                alerta.nivel(),
                alerta.momento(),
                ocorrencias.get(chave)
        )));

        // Críticos primeiro
        alertas.sort(Comparator
                .comparingInt((AlertaItemDTO alerta) -> -peso(alerta.nivel()))
                .thenComparing(AlertaItemDTO::componente));

        System.out.println("[ DEBUG ] Extracao de alertas finalizada (itens=" + alertas.size() + ")");

        return alertas;
    }

    // Regra de Negócio:
    // - Se ao menos 1 métrica for Crítica -> Embarcado em estado CRÍTICO 🔴
    // - Se ao menos 1 métrica for Alerta -> Embarcado em estado ALERTA 🟡
    // - Senão -> Normal
    public SITUACAO verificarSituacao(List<AlertaItemDTO> alertas) {
        SITUACAO situacao = SITUACAO.NORMAL;

        for (AlertaItemDTO alerta : alertas) {
            if ("critico".equals(alerta.nivel())) return SITUACAO.CRITICO;
            if ("alerta".equals(alerta.nivel())) situacao = SITUACAO.ALERTA;
        }

        return situacao;
    }

    // Monta o conteúdo do arquivo que será gravado em 03-gold/alertas/
    public AlertaArquivoDTO montarArquivo(
            Embarcado embarcado,
            List<AlertaItemDTO> alertas,
            SITUACAO situacaoEmbarcado,
            JiraInfoDTO jira
    ) {
        return new AlertaArquivoDTO(
                embarcado.getIdEmbarcado(),
                embarcado.getEmpresaId(),
                embarcado.getEnderecoMac(),
                embarcado.getApelido(),
                embarcado.getModelo(),
                situacaoEmbarcado.getNome(),
                situacaoEmbarcado.name().toLowerCase(),
                LocalDateTime.now(ZoneId.of("America/Sao_Paulo")).format(formatoDataHora),
                alertas,
                jira
        );
    }

    // A resposta do Jira ao criar uma issue é um JSON como {"id":"10001","key":"FLOW-123","self":"..."}
    public String extrairChaveIssue(String respostaJira) {
        if (respostaJira == null) return null;

        try {
            return objectMapper.readTree(respostaJira).path("key").asText(null);
        } catch (Exception e) {
            System.out.println("[ AVISO ] Não consegui ler a chave da issue na resposta do Jira: " + e.getMessage());
            return null;
        }
    }

    private AlertaItemDTO criarAlerta(String componente, String chaveMetrica, MetricaDTO metrica, String timestamp) {
        // RAM, SWAP e Disco chegam em GB, mas são classificados (e têm limite) em %.
        // Nesses casos o alerta mostra o percentual, que é o que se compara ao limite.
        boolean usarPercentual = metrica.valorPct() != null
                && "GB".equalsIgnoreCase(metrica.unidadeMedida());
        Double valor = usarPercentual ? metrica.valorPct() : metrica.valor();
        String unidadeMedida = usarPercentual ? "%" : metrica.unidadeMedida();

        return new AlertaItemDTO(
                componente,
                metrica.nome() != null ? metrica.nome() : chaveMetrica,
                valor,
                unidadeMedida,
                limiteValido(metrica.limiteMin()),
                limiteValido(metrica.limiteMax()),
                metrica.situacao().getNome(),
                metrica.situacao().name().toLowerCase(),
                timestamp,
                1
        );
    }

    // Mais grave ganha; em empate, a mais recente (o timestamp "yyyy-MM-dd HH:mm:ss" ordena como texto)
    private boolean ehMaisRelevante(AlertaItemDTO novo, AlertaItemDTO atual) {
        int pesoNovo = peso(novo.nivel());
        int pesoAtual = peso(atual.nivel());
        if (pesoNovo != pesoAtual) return pesoNovo > pesoAtual;

        String momentoNovo = novo.momento() != null ? novo.momento() : "";
        String momentoAtual = atual.momento() != null ? atual.momento() : "";
        return momentoNovo.compareTo(momentoAtual) >= 0;
    }

    private int peso(String nivel) {
        if ("critico".equals(nivel)) return 2;
        if ("alerta".equals(nivel)) return 1;
        return 0;
    }

    // A ETL grava 0.0 quando o embarcado não tem limite cadastrado; aqui isso vira "sem limite" (null)
    private Double limiteValido(Double limite) {
        return limite != null && limite > 0 ? limite : null;
    }
}
