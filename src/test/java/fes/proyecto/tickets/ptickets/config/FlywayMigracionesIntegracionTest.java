package fes.proyecto.tickets.ptickets.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * Flyway crea el esquema (V1) y carga los catálogos (V2) en la base de pruebas;
 * Hibernate arranca con ddl-auto=validate, así que si el contexto levanta, V1 coincide con las entidades.
 */
@SpringBootTest
class FlywayMigracionesIntegracionTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Test
    void historialDeFlyway_RegistraLasMigracionesExitosas() {
        // Las filas sin versión son marcadores internos de Flyway (p. ej. la creación de la tabla de historial)
        List<Map<String, Object>> filas = jdbcTemplate.queryForList(
                "select \"version\", \"description\", \"success\" from \"flyway_schema_history\""
                        + " where \"version\" is not null order by \"installed_rank\"");

        assertEquals(5, filas.size());
        assertEquals("1", filas.get(0).get("version"));
        assertEquals("esquema inicial", filas.get(0).get("description"));
        assertEquals(Boolean.TRUE, filas.get(0).get("success"));
        assertEquals("2", filas.get(1).get("version"));
        assertEquals("catalogos", filas.get(1).get("description"));
        assertEquals(Boolean.TRUE, filas.get(1).get("success"));
        assertEquals("3", filas.get(2).get("version"));
        assertEquals("notificaciones", filas.get(2).get("description"));
        assertEquals(Boolean.TRUE, filas.get(2).get("success"));
        assertEquals("4", filas.get(3).get("version"));
        assertEquals("codigos recuperacion", filas.get(3).get("description"));
        assertEquals(Boolean.TRUE, filas.get(3).get("success"));
        assertEquals("5", filas.get(4).get("version"));
        assertEquals("folios consecutivos", filas.get(4).get("description"));
        assertEquals(Boolean.TRUE, filas.get(4).get("success"));
    }

    @Test
    void v2_CargaLosCatalogosConSuOrdenYNivel() {
        assertEquals(List.of("Cliente", "Administrador"),
                jdbcTemplate.queryForList("select nombre from roles order by id", String.class));
        assertEquals(List.of("Abierto:1", "Registrado:2", "En proceso:3", "En pausa:4", "Resuelto:5", "Cerrado:6"),
                jdbcTemplate.queryForList("select nombre || ':' || orden from estados_ticket order by orden", String.class));
        assertEquals(List.of("Baja:1", "Media:2", "Alta:3", "Crítica:4"),
                jdbcTemplate.queryForList("select nombre || ':' || nivel from prioridades order by nivel", String.class));
        assertEquals(List.of("Conectividad", "Enrutamiento", "Servicio web", "DNS", "Red inalámbrica"),
                jdbcTemplate.queryForList("select nombre from categorias_falla order by id", String.class));
    }

    @Test
    void v2_EjecutadaDeNuevo_NoDuplicaFilas() {
        // Simula una base que ya tenía los catálogos (como Neon) al aplicar V2
        ResourceDatabasePopulator script = new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/V2__catalogos.sql"));
        script.setSqlScriptEncoding("UTF-8");
        script.execute(dataSource);

        assertEquals(2, contar("roles"));
        assertEquals(6, contar("estados_ticket"));
        assertEquals(4, contar("prioridades"));
        assertEquals(5, contar("categorias_falla"));
    }

    private int contar(String tabla) {
        return jdbcTemplate.queryForObject("select count(*) from " + tabla, Integer.class);
    }
}
