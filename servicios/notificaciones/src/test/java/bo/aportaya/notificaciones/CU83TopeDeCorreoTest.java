package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.infraestructura.correo.EnrutadorDeCorreo;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-83 · el tope diario de la casilla: la seguridad sale primero y lo que no entra espera, no se pierde. */
class CU83TopeDeCorreoTest extends BaseDeCorreoPorGmail {

    @Test
    @DisplayName(
            "Dado el tope diario del correo lleno para lo obligatorio · Cuando se despacha · Entonces la seguridad sale igual y lo obligatorio espera en la cola sin gastar intentos ni ir a la cola muerta")
    void topeDiario() {
        UUID gmail = fixtura.proveedor(EnrutadorDeCorreo.PROVEEDOR, "CORREO", 4, GRATIS, 100, false);
        CU83DespacharLote lote = lote(true, 4, 2, 1); // uno solo para lo que no es de seguridad
        UUID primero = envioDeCategoria("REGULATORIA", gmail);
        despachar(lote);
        UUID espera = envioDeCategoria("REGULATORIA", gmail);
        UUID seguridad = envioEnCola("CORREO", gmail, "Alguien entró a tu cuenta.");

        despachar(lote);

        assertThat(mensajes).hasSize(2);
        for (UUID salio : new UUID[] {primero, seguridad}) {
            assertThat(dsl.fetchValue("SELECT estado FROM notificaciones.envio_notificacion WHERE id = ?", salio))
                    .isEqualTo("ENVIADO");
        }
        assertThat(enCola(espera)).isEqualTo("PENDIENTE|TOPE_DIARIO_DEL_CORREO|0|true");

        // Al dia siguiente los de ayer ya no cuentan y sale: lo dice la base, no la memoria del proceso.
        dslFixtura.execute(
                "UPDATE notificaciones.envio_notificacion SET enviado_en = enviado_en - interval '25 hours'");
        dslFixtura.execute("UPDATE notificaciones.cola_envio SET disponible_en = now() - interval '1 minute'");
        assertThat(despachar(lote(true, 4, 2, 1)).detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("ENVIADO"));
    }

    @Test
    @DisplayName(
            "Dado el cupo de correo de las alarmas lleno · Cuando se despacha · Entonces la alarma espera y el aviso a la persona sale")
    void lasAlarmasNoDejanSinAvisos() {
        UUID gmail = fixtura.proveedor(EnrutadorDeCorreo.PROVEEDOR, "CORREO", 4, GRATIS, 100, false);
        CU83DespacharLote lote = lote(true, 4, 2, 1);
        UUID una = alarma(gmail);
        despachar(lote);
        assertThat(estado(una)).isEqualTo("ENVIADO");
        UUID otra = alarma(gmail);
        UUID aviso = envioDeCategoria("REGULATORIA", gmail);

        despachar(lote);

        assertThat(enCola(otra)).isEqualTo("PENDIENTE|TOPE_DIARIO_DEL_CORREO|0|true");
        assertThat(estado(aviso)).isEqualTo("ENVIADO");
        // Con el conteo releido de la base (otra replica, o un reinicio) da lo mismo.
        dslFixtura.execute("UPDATE notificaciones.cola_envio SET disponible_en = now() - interval '1 minute'");
        despachar(lote(true, 4, 2, 1));
        assertThat(estado(otra)).isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName(
            "Dado el cupo de los avisos a las personas lleno · Cuando se despacha · Entonces el aviso espera y la alarma sale")
    void losAvisosNoDejanSinAlarmas() {
        UUID gmail = fixtura.proveedor(EnrutadorDeCorreo.PROVEEDOR, "CORREO", 4, GRATIS, 100, false);
        CU83DespacharLote lote = lote(true, 4, 2, 1);
        envioDeCategoria("REGULATORIA", gmail);
        despachar(lote);
        UUID aviso = envioDeCategoria("REGULATORIA", gmail);
        UUID alarma = alarma(gmail);

        despachar(lote);

        assertThat(enCola(aviso)).isEqualTo("PENDIENTE|TOPE_DIARIO_DEL_CORREO|0|true");
        assertThat(estado(alarma)).isEqualTo("ENVIADO");
    }

    @Test
    @DisplayName(
            "Dado que Gmail corta por cuota · Cuando se despacha muchas veces · Entonces el aviso sigue en la cola, sin gastar intentos ni bajar la salud del proveedor")
    void gmailCortaPorCuota() {
        UUID gmail = fixtura.proveedor(EnrutadorDeCorreo.PROVEEDOR, "CORREO", 4, GRATIS, 100, false);
        UUID envio = envioEnCola("CORREO", gmail, "hola");
        CU83DespacharLote lote = lote(true);
        estadoDelEnvio = 429;

        for (int i = 0; i < 6; i++) {
            assertThat(despachar(lote).detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                    .isEqualTo("EN_ESPERA"));
            assertThat(enCola(envio)).isEqualTo("PENDIENTE|CUOTA_AGOTADA|0|true");
            dslFixtura.execute("UPDATE notificaciones.cola_envio SET disponible_en = now() - interval '1 minute'");
        }

        estadoDelEnvio = 200;
        assertThat(despachar(lote).detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("ENVIADO"));
    }

    private UUID alarma(UUID proveedor) {
        UUID envio = envioDeCategoria("TRANSACCIONAL", proveedor);
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.evento_notificable
                    (id, tipo, descripcion, categoria, es_obligatorio, prioridad, es_transaccional, permite_agrupacion,
                     ventana_deduplicacion_min, canales_permitidos, cadena_respaldo, activo)
                VALUES (gen_random_uuid(), 'ALARMA_CRITICA_DEL_SISTEMA', 'x', 'TRANSACCIONAL', true, 'ALTA', true, false, 60,
                        'CORREO', 'CORREO', true)
                ON CONFLICT (tipo) DO NOTHING
                """);
        dslFixtura.execute(
                """
                UPDATE notificaciones.notificacion SET evento_id =
                       (SELECT id FROM notificaciones.evento_notificable WHERE tipo = 'ALARMA_CRITICA_DEL_SISTEMA')
                 WHERE id = (SELECT notificacion_id FROM notificaciones.envio_notificacion WHERE id = ?)
                """,
                envio);
        return envio;
    }

    private static String estado(UUID envio) {
        return dslFixtura
                .fetchOne("SELECT estado FROM notificaciones.envio_notificacion WHERE id = ?", envio)
                .get(0, String.class);
    }
}
