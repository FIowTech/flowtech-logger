package school.sptech.dao;

import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import school.sptech.model.Empresa;

import java.util.List;

public class EmpresaDAO {
    private final JdbcTemplate connection;

    public EmpresaDAO(JdbcTemplate connection) {
        this.connection = connection;
    }

    public List<Empresa> getAll() {
        String sql = "SELECT * FROM empresa";
        return connection.query(sql, new BeanPropertyRowMapper<>(Empresa.class));
    }

    // Devolve null quando a empresa não é encontrada
    public Empresa getById(Integer idEmpresa) {
        String sql = "SELECT * FROM empresa WHERE id_empresa = ?";
        List<Empresa> empresas = connection.query(sql, new BeanPropertyRowMapper<>(Empresa.class), idEmpresa);
        return empresas.isEmpty() ? null : empresas.getFirst();
    }
}
