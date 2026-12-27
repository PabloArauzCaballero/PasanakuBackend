package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-24 / ADR-091 · SUPER_ADMIN conserva la lectura del libro que ya tenia, con los permisos que le da la semilla y nada mas. */
class CU24LibroDelSuperadministradorTest extends BaseConRolReal {

    private static String[] permisosDelCargo() throws Exception {
        String semilla = Files.readString(Path.of("../../sql/60_semillas/10-roles-y-permisos.sql"));
        return Pattern.compile(
                        "FROM rol WHERE codigo = 'SUPER_ADMIN'\\), \\(SELECT id FROM permiso WHERE codigo = '([A-Z_]+)'")
                .matcher(semilla)
                .results()
                .map(m -> m.group(1))
                .toArray(String[]::new);
    }

    @Test
    @DisplayName("rechaza · con los permisos de su cargo lee el libro y queda registrado, pero no puede exportarlo")
    void leeYNoExporta() throws Exception {
        UUID superadministrador = fixtura.usuario();
        String[] permisos = permisosDelCargo();
        assertThat(permisos).contains("AUDITORIA_LEER", "CONTABILIDAD_LIBRO_LEER");
        enviar(
                persona,
                "/pagos-de-prueba/retiros/" + retiroPedido("20.00") + "/desembolso",
                UUID.randomUUID(),
                "{\"resultado\":\"PAGADO\"}");

        var libro = pedirComo(superadministrador, "SUPER_ADMIN", "/contabilidad/asientos?limite=100", permisos);
        assertThat(libro.estado()).as(libro.crudo()).isEqualTo(200);
        assertThat(libro.json().path("items")).isNotEmpty();
        String asiento = libro.json().path("items").get(0).path("asientoId").asText();
        assertThat(pedirComo(superadministrador, "SUPER_ADMIN", "/contabilidad/asientos/" + asiento, permisos)
                        .estado())
                .isEqualTo(200);
        int rastros = rastros(superadministrador);
        assertThat(rastros).as("cada lectura deja su rastro").isPositive();

        assertThat(pedirComo(
                                superadministrador,
                                "SUPER_ADMIN",
                                "/contabilidad/asientos/exportacion?desde=2026-01-01&hasta=2026-12-31",
                                permisos)
                        .estado())
                .isEqualTo(403);
        assertThat(rastros(superadministrador)).isEqualTo(rastros);
    }

    private int rastros(UUID quien) {
        return contar("SELECT count(*)::int FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", quien);
    }
}
