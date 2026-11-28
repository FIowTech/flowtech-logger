package school.sptech.dto.captura;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.text.Normalizer;

public enum SITUACAO {
    NORMAL("Normal"),
    ALERTA("Alerta"),
    CRITICO("Crítico");

    private final String nome;

    SITUACAO(String nome) {
        this.nome = nome;
    }

    public String getNome() {
        return nome;
    }

    // Desserialização tolerante: compara com nome legível e com o name() do enum,
    // ignorando case, espaços e acentos. Retorna null se não reconhecer.
    @JsonCreator
    public static SITUACAO from(String s) {
        if (s == null) return null;
        String norm = normalize(s);
        for (SITUACAO v : values()) {
            if (normalize(v.getNome()).equals(norm) || normalize(v.name()).equals(norm)) {
                return v;
            }
        }
        // retornar null para seguir comportamento atual de ignorar linhas inválidas
        return null;
    }

    private static String normalize(String in) {
        if (in == null) return null;
        String t = in.trim().toLowerCase();
        t = Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return t;
    }
}
