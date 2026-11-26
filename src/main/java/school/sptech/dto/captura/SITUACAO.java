package school.sptech.dto.captura;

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
}
