package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-149 · la lectura para quien decide un caso, por HTTP y con el rol real de la base. */
class CU149RetirosEnviadosRolRealTest extends BaseConRolReal {

    /** Otras pruebas de esta base suman el mayor de los negocios: la billetera vuelve a ser de la persona. */
    @AfterEach
    void vuelveASerDeLaPersona() {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET tipo = 'USUARIO', socio_comercial_id = NULL, usuario_id = ? WHERE id = ? AND tipo = 'SOCIO_COMERCIAL'",
                persona,
                billetera);
    }

    private Http enviados(UUID quien, UUID socio, String desde, String permiso) throws Exception {
        return pedirComo(
                quien,
                "OFICIAL_CUMPLIMIENTO",
                get("/billeteras-de-socio/{socioId}/retiros/enviados" + desde, socio),
                permiso);
    }

    @Test
    @DisplayName(
            "rls · quien decide casos ve lo que salio y queda anotado que miro; con otro permiso, 403 y sin rastro; sin la hora, 400")
    void leer() throws Exception {
        UUID orden = retiroPedido("10.00");
        UUID socio = UUID.randomUUID();
        UUID oficial = fixtura.usuario();
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET tipo = 'SOCIO_COMERCIAL', socio_comercial_id = ?, usuario_id = NULL WHERE id = ?",
                socio,
                billetera);
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_retiro SET estado = 'EN_PROCESO', enviada_en = '2026-12-20T12:00:00Z' WHERE id = ?",
                orden);
        String desde = "?desde=2026-12-20T12:00:00Z";
        String rastros =
                "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad_id = ? AND accion = 'ACCESO_DATOS'";

        for (String otro : new String[] {"CUMPLIMIENTO_CASOS", "AUDITORIA_LEER", "PORTAL_SOCIO"}) {
            assertThat(enviados(oficial, socio, desde, otro).estado()).as(otro).isEqualTo(403);
        }
        assertThat(contar(rastros, socio)).isZero();
        assertThat(enviados(oficial, socio, "", "CUMPLIMIENTO_CASOS_DECIDIR").estado())
                .isEqualTo(400);

        var r = enviados(oficial, socio, desde, "CUMPLIMIENTO_CASOS_DECIDIR");
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(r.json().at("/items/0/ordenId").asText()).isEqualTo(orden.toString());
        assertThat(r.json().at("/items/0/enviadoEn").asText()).startsWith("2026-12-20T");
        assertThat(r.crudo()).doesNotContain("4321", persona.toString(), billetera.toString());
        assertThat(contar(rastros, socio)).isOne();
    }
}
