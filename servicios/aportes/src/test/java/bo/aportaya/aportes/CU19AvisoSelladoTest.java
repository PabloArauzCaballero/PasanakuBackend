package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-BIL-36 · el aviso de la pasarela no se edita y se cierra una sola vez, contra PostgreSQL real. */
class CU19AvisoSelladoTest extends BaseDeAportes {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private UUID aviso() {
        UUID proveedor = UUID.randomUUID();
        UUID webhook = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.proveedor_pago (id, codigo, nombre, tipo, url_base, referencia_credenciales,
                    comision_fija, comision_porcentual, soporta_webhook, soporta_consulta_estado, activo, prioridad)
                VALUES (?::uuid, 'R_BIL_36', 'Proveedor sintetico', 'PASARELA', 'https://pasarela.test',
                    'vault://pagos/', 0, 0, true, false, true, 1)
                """,
                proveedor.toString());
        dslFixtura.execute(
                """
                INSERT INTO aportes.webhook_pasarela (id, proveedor_id, evento, payload_crudo, firma, firma_valida,
                    recibido_en, estado, clave_idempotencia)
                VALUES (?::uuid, ?::uuid, 'pago.acreditado', '{}', 'f', true, now(), 'RECIBIDO', 'evt-r-bil-36')
                """,
                webhook.toString(),
                proveedor.toString());
        return webhook;
    }

    @Test
    @DisplayName("rechaza · R-BIL-36 · editar el aviso en crudo lo frena R-AUD-01")
    void rechazaEditarElAviso() {
        UUID webhook = aviso();

        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE aportes.webhook_pasarela SET estado = 'PROCESADO' WHERE id = ?::uuid",
                        webhook.toString()))
                .hasMessageContaining("R-AUD-01");
    }

    @Test
    @DisplayName("rechaza · R-BIL-36 · desde RECIBIDO se sale una sola vez")
    void rechazaLaSegundaSalida() {
        UUID webhook = aviso();
        String salida =
                """
                INSERT INTO aportes.historial_estado_webhook
                    (id, webhook_id, estado_anterior, estado_nuevo, fecha_hora)
                VALUES (gen_random_uuid(), ?::uuid, 'RECIBIDO', ?, now())
                """;
        dslFixtura.execute(salida, webhook.toString(), "PROCESADO");

        assertThatThrownBy(() -> dslFixtura.execute(salida, webhook.toString(), "FALLIDO"))
                .hasMessageContaining("uq_historial_estado_webhook_salida");
    }
}
