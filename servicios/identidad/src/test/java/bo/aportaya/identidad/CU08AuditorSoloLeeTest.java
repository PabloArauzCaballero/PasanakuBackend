package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU08AsignarRol.EntradaAsignacion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-SEG-32 · quien audita solo se combina con roles que leen. Corre el SQL de la semilla real, no una copia. */
class CU08AuditorSoloLeeTest extends EscriturasDeAccesos {

    private static final String MARCA = "AUDITORIA_INTERNA_EJERCER";

    private UUID audita;
    private UUID lee;

    @BeforeEach
    void rolesDelAuditor() throws IOException {
        audita = rolConAccion(MARCA, "EJERCER");
        lee = rolConAccion("E13_LEE", "LEER");
        dsl.execute(sqlDeLaRegla());
    }

    @Test
    @DisplayName(
            "Dado quien audita · Cuando se le suma un rol que opera, aprueba o administra accesos · Entonces la base y el servicio lo rechazan (R-SEG-32), y con uno que solo lee no")
    void quienAuditaSoloLee() throws Exception {
        comoServicio(asignacion(audita));

        for (String accion : List.of("OPERAR", "APROBAR", "ADMINISTRAR")) {
            UUID opera = rolConAccion("E13_" + accion, accion);
            dsl.execute(sqlDeLaRegla());
            assertThatThrownBy(() -> comoServicio(asignacion(opera))).as(accion).hasMessageContaining("R-SEG-21");
            assertThatThrownBy(() -> porElServicio(opera))
                    .as(accion)
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU08-03"));
        }
        comoServicio(asignacion(lee));
        assertThat(vivas()).isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza por R-SEG-32 · al reves: quien opera no recibe el rol del auditor")
    void alReves() throws SQLException {
        comoServicio(asignacion(ejecuta));

        assertThatThrownBy(() -> comoServicio(asignacion(audita))).hasMessageContaining("R-SEG-21");
        assertThat(vivas()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza por R-SEG-32 · por el camino del rol: al del auditor no se le suma un permiso que opera")
    void porElCaminoDelRol() {
        assertThatThrownBy(() -> comoServicio(permisoAlRol(audita, "ENTREGA_EJECUTAR")))
                .hasMessageContaining("R-SEG-21");
    }

    @Test
    @DisplayName("rechaza por R-SEG-32 · una accion que nadie clasifico cuenta como operar")
    void unaAccionNuevaCuentaComoOperar() throws Exception {
        UUID nueva = rolConAccion("E13_NUEVA", "ACCION_SIN_CLASIFICAR");
        dsl.execute(sqlDeLaRegla());
        comoServicio(asignacion(audita));

        assertThatThrownBy(() -> comoServicio(asignacion(nueva))).hasMessageContaining("R-SEG-21");
    }

    @Test
    @DisplayName("reintento · repetir la siembra no le quita nada a quien ya tenia las dos funciones, y no las duplica")
    void aQuienYaLoTeniaNoSeLeQuita() throws Exception {
        UUID opera = rolConAccion("E13_YA", "OPERAR");
        comoServicio(asignacion(audita));
        comoServicio(asignacion(opera));

        dsl.execute(sqlDeLaRegla());
        int pares = dsl.fetchCount(DSL.table("identidad.par_incompatible"));
        dsl.execute(sqlDeLaRegla());

        assertThat(vivas()).isEqualTo(2);
        assertThat(dsl.fetchCount(DSL.table("identidad.par_incompatible"))).isEqualTo(pares);
    }

    private void porElServicio(UUID rol) {
        UUID administrador = fixtura.otorgante();
        transaccion.execute(e -> asignar.ejecutar(
                new EntradaAsignacion(
                        persona, rol, "GLOBAL", Optional.empty(), Optional.empty(), "justificacion de prueba"),
                comoAdministrador(administrador)));
    }

    /** Un rol con un permiso de esa accion; el codigo es propio de la prueba, salvo la marca del auditor. */
    private UUID rolConAccion(String codigo, String accion) {
        String permiso = MARCA.equals(codigo) ? codigo : codigo + "_" + sufijo();
        UUID rol = fixtura.rolGlobal("E13_" + sufijo());
        fixtura.darPermisoAlRol(rol, fixtura.permisoDelCatalogo(permiso, "auditor", accion));
        return rol;
    }

    private static String sufijo() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
    }

    private static String sqlDeLaRegla() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("infra/seeders"))) {
            p = p.getParent();
        }
        if (p == null) throw new IllegalStateException("No se encontro infra/seeders");
        JsonNode semilla = new ObjectMapper()
                .readTree(Files.readString(p.resolve("infra/seeders/minimos/10-roles-y-permisos.json")));
        for (JsonNode bloque : semilla.get("bloques")) {
            if (bloque.path("comentario").asText().startsWith("R-SEG-32")) {
                return bloque.get("sql").asText();
            }
        }
        throw new IllegalStateException("La semilla no trae la regla del auditor");
    }
}
