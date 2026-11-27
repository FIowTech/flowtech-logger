package school.sptech.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import school.sptech.config.S3Config;
import school.sptech.dto.alerta.AlertaArquivoDTO;
import school.sptech.dto.captura.CapturaDTO;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class S3Service {
    private final String bucketPrefix;
    private final String metricasPasta;
    private final String alertasPasta;
    private final S3Client s3Client;
    private final ObjectMapper objectMapper;

    public S3Service() {
        S3Config s3Config = new S3Config();

        bucketPrefix = "03-gold";
        metricasPasta = "metricas";
        alertasPasta = "alertas";
        s3Client = s3Config.getS3Client();
        objectMapper = new ObjectMapper();
    }

    // Lê as capturas da hora atual em:
    // 03-gold/metricas/ano=AAAA/mes=MM/dia=DD/hora=HH/*.jsonl
    // Cada linha de cada arquivo é uma captura (CapturaDTO) com todos os componentes.
    public List<CapturaDTO> lerCapturasHoraAtual(String bucketName) {
        List<CapturaDTO> capturas = new ArrayList<>();
        String prefix = gerarPrefixoHora(LocalDateTime.now(ZoneId.of("America/Sao_Paulo")), metricasPasta);

        System.out.println("[ LOG ] Buscando Capturas em: " + prefix);

        // Log adicional para diagnosticar possíveis travamentos na lista/iteração
        System.out.println("[ DEBUG ] Iniciando listObjectsV2Paginator para prefix: " + prefix);

        ListObjectsV2Request request = ListObjectsV2Request.builder()
                .bucket(bucketName)
                .prefix(prefix)
                .build();

        // O paginator busca as páginas seguintes (o S3 devolve no máximo 1000 objetos por chamada)
        try {
            for (ListObjectsV2Response pagina : s3Client.listObjectsV2Paginator(request)) {
                System.out.println("[ DEBUG ] Recebida página de listObjects (objectCount=" + pagina.contents().size() + ")");
                for (S3Object objeto : pagina.contents()) {
                    System.out.println("[ DEBUG ] Objeto encontrado: key=" + objeto.key() + " size=" + objeto.size());
                    if(objeto.key().endsWith(".jsonl")) {
                        System.out.println("[ DEBUG ] Processando jsonl: " + objeto.key());
                        capturas.addAll(lerJsonLines(bucketName, objeto.key()));
                        System.out.println("[ DEBUG ] Total de capturas acumuladas: " + capturas.size());
                    }
                }
            }
        } catch(Exception e) {
            System.out.println("[ ERRO ] Exceção ao iterar objetos S3: " + e.getMessage());
            e.printStackTrace();
        }
        return capturas;
    }

    // Grava o JSON de alertas de um embarcado em:
    // 03-gold/alertas/ano=AAAA/mes=MM/dia=DD/hora=HH/<MAC sem separadores>_<HHmmss>.json
    // Retorna true se gravou, false se falhou (a falha não deve derrubar o restante do logger).
    public boolean salvarAlertas(String bucketName, String enderecoMac, AlertaArquivoDTO alertas) {
        LocalDateTime agora = LocalDateTime.now(ZoneId.of("America/Sao_Paulo"));

        String key = "%s%s_%s.json".formatted(
                gerarPrefixoHora(agora, alertasPasta),
                normalizarMac(enderecoMac),
                agora.format(DateTimeFormatter.ofPattern("HHmmss"))
        );

        try {
            String json = objectMapper.writeValueAsString(alertas);

            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .contentType("application/json")
                    .build();

            s3Client.putObject(request, RequestBody.fromString(json, StandardCharsets.UTF_8));

            System.out.printf("[ LOG ] Alertas salvos em: s3://%s/%s\n", bucketName, key);
            return true;
        } catch(Exception e) {
            System.out.printf("[ ERRO ] Falha ao salvar os alertas em \"%s\": %s\n", key, e.getMessage());
            return false;
        }
    }

    // Lê um arquivo JSON Lines: uma captura por linha. Linhas inválidas são ignoradas com aviso.
    private List<CapturaDTO> lerJsonLines(String bucketName, String keyName) {
        List<CapturaDTO> capturas = new ArrayList<>();

        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(keyName)
                .build();

        try {
            System.out.println("[ DEBUG ] Iniciando download de objeto: " + keyName);
            byte[] bytes = s3Client.getObjectAsBytes(request).asByteArray();
            System.out.println("[ DEBUG ] Download completo (bytes=" + bytes.length + ") para: " + keyName);
            String conteudo = new String(bytes, StandardCharsets.UTF_8);

            for (String linha : conteudo.split("\\r?\\n")) {
                if(linha.isBlank()) continue;

                try {
                    capturas.add(objectMapper.readValue(linha, CapturaDTO.class));
                } catch(Exception e) {
                    System.out.printf("[ ERRO ] Linha inválida em \"%s\": %s\n", keyName, e.getMessage());
                }
            }
        } catch(Exception e) {
            System.out.printf("[ ERRO ] Falha ao ler/processar o arquivo \"%s\": %s\n", keyName, e.getMessage());
            e.printStackTrace();
        }

        return capturas;
    }

    // Mesma partição de data/hora, com uma pasta de tipo de dado logo depois do 03-gold
    private String gerarPrefixoHora(LocalDateTime momento, String pasta) {
        return String.format("%s/%s/ano=%04d/mes=%02d/dia=%02d/hora=%02d/",
                bucketPrefix,
                pasta,
                momento.getYear(),
                momento.getMonthValue(),
                momento.getDayOfMonth(),
                momento.getHour()
        );
    }

    // "5c:cd:5b:e5:3d:e1" -> "5CCD5BE53DE1" (formato que a web usa no nome dos arquivos)
    private String normalizarMac(String enderecoMac) {
        return enderecoMac.replaceAll("[^a-zA-Z0-9]", "").toUpperCase();
    }
}
