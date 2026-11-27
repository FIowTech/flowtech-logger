package school.sptech.dto.captura;

import com.fasterxml.jackson.annotation.JsonValue;

public enum SITUACAO {
    NORMAL("Normal"),
    ALERTA("Alerta"),
    CRITICO("Crítico");

    private final String nome;

    SITUACAO(String nome) {
        this.nome = nome;
    }

    // @JsonValue faz o Jackson ler e gravar "Normal", "Alerta" e "Crítico" (como vêm no JSON da ETL)
    // em vez de procurar pelos nomes das constantes (NORMAL, ALERTA, CRITICO).
    @JsonValue
    public String getNome() {
        return nome;
    }
}
