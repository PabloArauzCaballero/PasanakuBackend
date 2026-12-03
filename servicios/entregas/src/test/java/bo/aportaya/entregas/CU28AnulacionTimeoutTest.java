package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28AnularOrden;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.plataforma.datos.Datos;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-23 (REV-10, 5.ª pasada) · un TIMEOUT del proveedor es un desenlace DESCONOCIDO: la orden pudo pagarse. Antes se
 * grababa {@code FALLIDO} (con {@code codigo_error = TIMEOUT}) y, como "llego al proveedor" mira
 * {@code resultado IN (PENDIENTE, TIMEOUT)}, la anulacion pasaba directo a CANCELADA sin preguntarle al proveedor: el
 * doble pago que R10-23 debia cerrar. Base real; el proveedor es un DOBLE declarado (regla 65, P-14). Tres niveles:
 * correcto (TIMEOUT con cuenta apta: se graba TIMEOUT y se reintenta), limite (TIMEOUT y despues la cuenta deja de estar
 * apta: anular exige la cancelacion confirmada) e invalido (un error que NO es de desenlace desconocido sigue FALLIDO).
 */
class CU28AnulacionTimeoutTest extends EscenarioDeDesembolso {

    static final String MOTIVO = "La cuenta destino dejo de estar verificada con la orden en vuelo";
    FabricaDeAnulacion.ProveedorDoble proveedor;
    CU28AnularOrden anulacionCU;

    @BeforeEach
    void armarAnulacion() {
        proveedor = new FabricaDeAnulacion.ProveedorDoble();
        anulacionCU = FabricaDeAnulacion.con(new Datos(dsl), stepUpEnConvivencia, proveedor);
    }

    String estadoDe(UUID ordenId) {
        return dslFixtura
                .fetchValue("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", ordenId)
                .toString();
    }

    String resultadoDelIntento(UUID ordenId) {
        return dslFixtura
                .fetchValue(
                        "SELECT resultado FROM entregas.intento_desembolso WHERE orden_desembolso_id = ? AND numero_intento = 1",
                        ordenId)
                .toString();
    }

    void contesta(UUID ordenId, String codigoError) {
        transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(ordenId, arranco(), false, null, codigoError, "sin respuesta del banco"),
                tesoreria));
    }

    @Test
    @DisplayName(
            "Dada una orden enviada al proveedor · Cuando el proveedor contesta TIMEOUT · Entonces el intento queda"
                    + " TIMEOUT y no FALLIDO, porque no se sabe si pagó")
    void timeoutSeGrabaTimeout() throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "timeout-ok"), tesoreria));

        contesta(o.ordenId(), "TIMEOUT");

        assertThat(resultadoDelIntento(o.ordenId())).isEqualTo("TIMEOUT");
    }

    @Test
    @DisplayName("rechaza · R10-23: tras un TIMEOUT la cuenta deja de estar apta y la orden queda RETENIDA: anularla"
            + " le pregunta al proveedor y, si no sabe, queda ANULACION_PENDIENTE (nunca CANCELADA sin confirmacion)")
    void timeoutRetenidaNoSeAnulaSinConfirmacion() throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "timeout-ret"), tesoreria));
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'PENDIENTE', verificada_en = NULL
                 WHERE id = ?""",
                c.cuentaId());

        contesta(o.ordenId(), "GATEWAY_TIMEOUT");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThat(resultadoDelIntento(o.ordenId())).isEqualTo("TIMEOUT");

        proveedor.noSabe();
        var salida = anulacionCU.anular(o.ordenId(), MOTIVO, null, deOperador());

        assertThat(salida.estado()).isEqualTo("ANULACION_PENDIENTE");
        assertThat(estadoDe(o.ordenId())).isEqualTo("ANULACION_PENDIENTE");
        assertThat(proveedor.claves).containsExactly("anulacion-" + o.ordenId());
    }

    @Test
    @DisplayName("Dada una orden enviada al proveedor · Cuando el proveedor contesta un error que no deja dudas"
            + " · Entonces el intento queda FALLIDO")
    void errorDefinitivoSigueFallido() throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "timeout-no"), tesoreria));

        contesta(o.ordenId(), "CUENTA_CERRADA");

        assertThat(resultadoDelIntento(o.ordenId())).isEqualTo("FALLIDO");
    }
}
