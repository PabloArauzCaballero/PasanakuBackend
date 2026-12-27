package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.ReglasDeRolPersonalizado;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El cargo de Direccion tal como queda con las semillas reales: aprueba metas y nada de dinero ni de personas. */
class CargoDireccionRepositorioTest {

    @Test
    @DisplayName(
            "Dado el catálogo sembrado · Cuando se mira quién aprueba metas · Entonces solo Dirección, sin dinero ni personas, y se da entre dos")
    void soloDireccionApruebaMetas() throws SQLException {
        String url = BaseDePrueba.otraBase("cargo_direccion");
        var contenedor = BaseDePrueba.contenedor();
        try (var conexion = DriverManager.getConnection(url, contenedor.getUsername(), contenedor.getPassword())) {
            DSLContext base = DSL.using(conexion, SQLDialect.POSTGRES);

            assertThat(base.fetch(
                                    """
                                    SELECT r.codigo FROM identidad.rol r
                                    JOIN identidad.rol_permiso rp ON rp.rol_id = r.id
                                    JOIN identidad.permiso p ON p.id = rp.permiso_id
                                    WHERE p.codigo = 'TABLERO_META_APROBAR'
                                    """)
                            .getValues(0, String.class))
                    .containsExactly("DIRECCION");

            var permisos = base.fetch(
                    """
                    SELECT p.codigo, p.nivel_riesgo FROM identidad.rol r
                    JOIN identidad.rol_permiso rp ON rp.rol_id = r.id
                    JOIN identidad.permiso p ON p.id = rp.permiso_id
                    WHERE r.codigo = 'DIRECCION'
                    """);
            // La lista es cerrada: cualquier permiso de dinero, de personas o de auditoria que se sume la rompe.
            assertThat(permisos.getValues(0, String.class))
                    .containsExactlyInAnyOrder(
                            "TABLERO_VER",
                            "TABLERO_FINANCIERO_VER",
                            "TABLERO_COMERCIAL_VER",
                            "TABLERO_SISTEMAS_VER",
                            "TABLERO_META_APROBAR");
            var riesgos = permisos.stream()
                    .collect(Collectors.toMap(f -> f.get(0, String.class), f -> f.get(1, String.class)));
            assertThat(ReglasDeRolPersonalizado.exigeCuatroOjos(riesgos.keySet(), riesgos))
                    .isTrue();

            assertThat(base.fetchValue("SELECT clase_catalogo FROM identidad.rol WHERE codigo = 'DIRECCION'"))
                    .isNull();
            assertThat(
                            base.fetchValue(
                                    """
                            SELECT count(*) FROM identidad.asignacion_rol a
                            JOIN identidad.rol r ON r.id = a.rol_id WHERE r.codigo = 'DIRECCION'
                            """))
                    .isEqualTo(0L);
        }
    }
}
