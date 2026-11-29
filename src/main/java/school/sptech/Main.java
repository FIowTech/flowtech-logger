package school.sptech;

import org.springframework.jdbc.core.JdbcTemplate;
import school.sptech.config.JdbcConfig;
import school.sptech.dao.EmbarcadoDAO;
import school.sptech.dao.EmpresaDAO;
import school.sptech.dto.alerta.AlertaArquivoDTO;
import school.sptech.dto.alerta.AlertaItemDTO;
import school.sptech.dto.alerta.JiraInfoDTO;
import school.sptech.dto.captura.CapturaDTO;
import school.sptech.dto.captura.SITUACAO;
import school.sptech.model.Embarcado;
import school.sptech.model.Empresa;
import school.sptech.service.AlertaService;
import school.sptech.service.EmpresaService;
import school.sptech.service.JiraService;
import school.sptech.service.S3Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class Main {
    public static void main(String[] args) {
        String bucketName = System.getenv("AWS_BUCKET_NAME");

        JdbcTemplate connection = JdbcConfig.getJdbcTemplate();
        S3Service s3Service = new S3Service();
        JiraService jiraService = new JiraService();
        AlertaService alertaService = new AlertaService();

        EmbarcadoDAO embarcadoDAO = new EmbarcadoDAO(connection);

        EmpresaDAO empresaDAO = new EmpresaDAO(connection);
        EmpresaService empresaService = new EmpresaService(empresaDAO);

        List<CapturaDTO> capturasDeHoje = s3Service.lerCapturasHoraAtual(bucketName);
        if(capturasDeHoje.isEmpty()) {
            int hora = LocalDateTime.now().getHour();
            System.out.printf("[ AVISO ] Nenhuma Captura encontrada em: %s às %02dhr(s)\n", bucketName, hora);
            return;
        }

        Map<Integer, List<CapturaDTO>> capturasPorEmbarcado = agruparCapturasPorEmbarcado(capturasDeHoje);
        capturasPorEmbarcado.forEach((idEmbarcado, capturas) -> {
            // Um embarcado com problema não deve impedir o processamento dos demais
            try {
                System.out.printf("[ DEBUG ] Iniciando processamento do embarcado id=%d com %d capturas\n", idEmbarcado, capturas.size());
                List<AlertaItemDTO> alertas = alertaService.extrairAlertas(capturas);
                System.out.printf("[ DEBUG ] Alertas extraídos: %d\n", alertas.size());
                SITUACAO situacaoEmbarcado = alertaService.verificarSituacao(alertas);
                System.out.printf("[ DEBUG ] Situação do embarcado %d: %s\n", idEmbarcado, situacaoEmbarcado);
                if(situacaoEmbarcado == SITUACAO.NORMAL) return;

                // Os ids vêm dentro de cada captura (a ETL já os resolveu pelo MAC)
                CapturaDTO ultimaCaptura = obterUltimaCaptura(capturas);
                Embarcado embarcado =
                        embarcadoDAO.getByIdAndEmpresaId(ultimaCaptura.idEmbarcado(), ultimaCaptura.idEmpresa());
                if(embarcado == null) {
                    System.out.printf("[ AVISO ] Embarcado %d (empresa %d) não encontrado no banco\n",
                            ultimaCaptura.idEmbarcado(), ultimaCaptura.idEmpresa());
                    return;
                }

                System.out.printf("[ DEBUG ] Embarcado encontrado: id=%d mac=%s modelo=%s empresaId=%d\n",
                        embarcado.getIdEmbarcado(), embarcado.getEnderecoMac(), embarcado.getModelo(), embarcado.getEmpresaId());

                // Resultado da abertura da issue; vai junto no arquivo de alertas
                JiraInfoDTO jiraInfo = new JiraInfoDTO(false, null);

                Empresa empresa = empresaDAO.getById(embarcado.getEmpresaId());
                if(empresa != null && empresaService.credenciaisJiraValidas(empresa)) {
                    List<String> componentesMonitorados = alertas.stream()
                            .map(alerta -> alerta.componente().toUpperCase())
                            .distinct()
                            .toList();

                    String summary = "%s %s | %s às %s".formatted(
                            situacaoEmbarcado == SITUACAO.CRITICO ? "🔴" : "🟡",
                            embarcado.getModelo(),
                            String.join(", ", componentesMonitorados),
                            extrairHora(ultimaCaptura.timestamp()));
                    String descricao = gerarDescricaoJira(embarcado, ultimaCaptura, alertas, empresa);
                    String issueType = "Alerta";

                    try {
                        String response = jiraService.createIssue(
                                empresa.getJiraBaseUrl(),
                                empresa.getJiraEmail(),
                                empresa.getJiraApiKey(),
                                empresa.getJiraProjectKey(),
                                summary,
                                descricao,
                                issueType
                        );
                        System.out.printf("[ LOG ] Issue criada para a Empresa %s: %s\n", empresa.getRazaoSocial(), response);

                        jiraInfo = new JiraInfoDTO(true, alertaService.extrairChaveIssue(response));
                    } catch (Exception e) {
                        System.err.println("[ ERRO ] Falha ao abrir Issue no Jira: " + e.getMessage());
                        e.printStackTrace();
                    }
                }

                // O arquivo de alertas é gravado mesmo que a empresa não tenha Jira configurado
                // ou que a abertura da issue falhe, para a web sempre conseguir exibir os alertas.
                AlertaArquivoDTO arquivoAlertas =
                        alertaService.montarArquivo(embarcado, alertas, situacaoEmbarcado, jiraInfo);
                System.out.printf("[ DEBUG ] Montado arquivo de alertas para embarcado id=%d, salvando em S3...\n", embarcado.getIdEmbarcado());
                s3Service.salvarAlertas(bucketName, embarcado.getEnderecoMac(), arquivoAlertas);
                System.out.printf("[ DEBUG ] Salvamento solicitado para embarcado id=%d\n", embarcado.getIdEmbarcado());
            } catch (Exception e) {
                System.err.printf("[ ERRO ] Falha ao processar o embarcado %d: %s\n", idEmbarcado, e.getMessage());
                e.printStackTrace();
            }
        });
    }

    private static Map<Integer, List<CapturaDTO>> agruparCapturasPorEmbarcado(List<CapturaDTO> capturasDeHoje) {
        return capturasDeHoje.stream()
                .filter(captura -> captura.idEmbarcado() != null)
                .collect(Collectors.groupingBy(CapturaDTO::idEmbarcado));
    }

    // O timestamp ("yyyy-MM-dd HH:mm:ss") ordena corretamente como texto
    private static CapturaDTO obterUltimaCaptura(List<CapturaDTO> capturas) {
        return capturas.stream()
                .filter(captura -> captura.timestamp() != null)
                .max(Comparator.comparing(CapturaDTO::timestamp))
                .orElse(capturas.getLast());
    }

    private static String extrairHora(String timestamp) {
        if(timestamp == null) return "";

        String[] partes = timestamp.split(" ");
        return partes.length > 1 ? partes[1] : timestamp;
    }

    private static String gerarDescricaoJira(
            Embarcado embarcado,
            CapturaDTO ultimaCaptura,
            List<AlertaItemDTO> alertas,
            Empresa empresa
    ) {
        StringBuilder sb = new StringBuilder();

        sb.append("[🚨] RELATÓRIO DE CAPTURA\n");
        sb.append("Data/Hora da Captura: ").append(ultimaCaptura.timestamp()).append("\n");
        sb.append("Empresa: ").append(empresa.getNomeFantasia()).append("\n\n");

        sb.append("[ EMBARCADO - INFORMAÇÕES ]\n");
        sb.append("• Apelido/Hostname: ").append(embarcado.getApelido()).append("\n");
        sb.append("• Endereço MAC: ").append(formatarMac(embarcado.getEnderecoMac())).append("\n");
        sb.append("• Modelo: ").append(embarcado.getModelo()).append("\n");
        sb.append("• ID: ").append(embarcado.getIdEmbarcado()).append("\n\n");

        sb.append("[ MÉTRICAS FORA DO PADRÃO ]\n");
        for (AlertaItemDTO alerta : alertas) {
            String icone = "critico".equals(alerta.nivel()) ? "🔴" : "🟡";
            String unidadeMedida = alerta.unidadeMedida() != null ? alerta.unidadeMedida() : "";

            sb.append("%s %s -> %s: ".formatted(icone, alerta.componente().toUpperCase(), alerta.parametro()));
            sb.append("Última Leitura: ").append(formatarNumero(alerta.valor())).append(" ").append(unidadeMedida);
            sb.append(" (Limites: Máx ").append(formatarNumero(alerta.limiteMax()));
            sb.append(" | Min ").append(formatarNumero(alerta.limiteMin())).append(")");

            if(alerta.ocorrencias() != null && alerta.ocorrencias() > 1) {
                sb.append(" - ").append(alerta.ocorrencias()).append(" ocorrências na hora");
            }
            sb.append("\n");
        }

        return sb.toString();
    }

    private static String formatarNumero(Double numero) {
        return numero != null ? "%.2f".formatted(numero) : "NA";
    }

    // Formata como AA:BB:CC:DD:EE:FF. Se não tiver 12 caracteres, devolve o texto original
    // em vez de lançar exceção (que interromperia o processamento do embarcado).
    private static String formatarMac(String enderecoMac) {
        if (enderecoMac == null) {
            return null;
        }

        String macFormatado = enderecoMac.replaceAll("[^a-zA-Z0-9]", "").toUpperCase();

        if (macFormatado.length() != 12) {
            return enderecoMac;
        }

        // Insere os dois-pontos a cada 2 caracteres usando Regex
        return macFormatado.replaceAll("(.{2})(?=.)", "$1:");
    }

}
