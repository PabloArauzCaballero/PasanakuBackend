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
 * R10-28 (REV-10, 6.ª pasada) · el «desenlace desconocido» era una lista blanca que fallaba abierto: solo
 * {@code TIMEOUT}/{@code GATEWAY_TIMEOUT} se grababan {@code TIMEOUT}, y cualquier otro codigo —o ninguno— valia como «el
 * proveedor dijo que no pago», con lo que la anulacion de la RETENIDA iba directo a CANCELADA sin preguntarle al
 * proveedor (doble pago por otra puerta). Ahora la lista es la inversa: {@code FALLIDO} solo para los codigos de «no
 * ejecutada»; el resto, {@code TIMEOUT}. Base real, rol real; el proveedor es un DOBLE declarado (regla 65, P-14).
 * Tres niveles: correcto (sin codigo / codigo de red desconocido → TIMEOUT y ANULACION_PENDIENTE), limite (codigo en
 * minusculas o con espacios no se «normaliza» a un no-ejecutada) e invalido (CUENTA_CERRADA y CUENTA_INACTIVA, «no
 * ejecutada», siguen FALLIDO y se anulan sin preguntar).
 */
class CU28DesenlaceDesconocidoTest extends EscenarioDeDesembolso {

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
                        """
                        SELECT resultado FROM entregas.intento_desembolso
                        WHERE orden_desembolso_id = ? AND numero_intento = 1""",
                        ordenId)
                .toString();
    }

    /** Orden emitida, la cuenta deja de estar apta, el proveedor contesta el fallo, y se pide anular. */
    Resultado unCaso(String codigo, boolean anular) throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r28-" + UUID.randomUUID()), tesoreria));
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'PENDIENTE', verificada_en = NULL
                WHERE id = ?""",
                c.cuentaId());
        transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(o.ordenId(), arranco(), false, null, codigo, "respuesta del banco"), tesoreria));
        String intento = resultadoDelIntento(o.ordenId());
        if (!anular) { // un definitivo deja la orden RECHAZADA: no hay RETENIDA que anular
            return new Resultado(intento, null, estadoDe(o.ordenId()), 0);
        }
        proveedor.noSabe();
        proveedor.claves.clear();
        var salida = anulacionCU.anular(o.ordenId(), MOTIVO, null, deOperador());
        return new Resultado(intento, salida.estado(), estadoDe(o.ordenId()), proveedor.claves.size());
    }

    record Resultado(String intento, String anulacion, String estadoFinal, int preguntasAlProveedor) {}

    @Test
    @DisplayName("Dada una orden RETENIDA cuyo proveedor contestó un fallo sin código · Cuando se anula sin que"
            + " el proveedor sepa si pagó · Entonces el intento queda TIMEOUT y la orden ANULACION_PENDIENTE,"
            + " nunca CANCELADA")
    void sinCodigoEsDesenlaceDesconocido() throws IOException {
        var r = unCaso(null, true);
        assertThat(r.intento()).isEqualTo("TIMEOUT");
        assertThat(r.anulacion()).isEqualTo("ANULACION_PENDIENTE");
        assertThat(r.estadoFinal()).isEqualTo("ANULACION_PENDIENTE");
        assertThat(r.preguntasAlProveedor()).isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una orden RETENIDA cuyo proveedor contestó un código que no es de no ejecutada · Cuando"
            + " se anula sin que el proveedor sepa si pagó · Entonces el intento queda TIMEOUT y la orden"
            + " ANULACION_PENDIENTE")
    void codigoNoListadoEsDesenlaceDesconocido() throws IOException {
        var r = unCaso("SIN_RESPUESTA", true);
        assertThat(r.intento()).isEqualTo("TIMEOUT");
        assertThat(r.anulacion()).isEqualTo("ANULACION_PENDIENTE");
        assertThat(r.preguntasAlProveedor()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · R10-28 · LIMITE · un codigo de no ejecutada escrito distinto (minusculas, espacios)"
            + " no cuenta como tal: TIMEOUT y ANULACION_PENDIENTE, no se anula sin el proveedor")
    void codigoEscritoDistintoNoSeNormaliza() throws IOException {
        var r = unCaso(" cuenta_cerrada ", true);
        assertThat(r.intento()).isEqualTo("TIMEOUT");
        assertThat(r.anulacion()).isEqualTo("ANULACION_PENDIENTE");
    }

    @Test
    @DisplayName("Dada una orden enviada al proveedor · Cuando el proveedor contesta CUENTA_CERRADA · Entonces"
            + " el intento queda FALLIDO y la orden RECHAZADA")
    void noEjecutadaDefinitivaSigueFallido() throws IOException {
        var r = unCaso("CUENTA_CERRADA", false);
        assertThat(r.intento()).isEqualTo("FALLIDO");
        assertThat(r.estadoFinal()).isEqualTo("RECHAZADA");
    }

    @Test
    @DisplayName("Dada una orden RETENIDA cuyo proveedor contestó CUENTA_INACTIVA · Cuando se anula · Entonces"
            + " el intento queda FALLIDO y la orden CANCELADA sin preguntarle al proveedor")
    void noEjecutadaReintentableSeCancela() throws IOException {
        var r = unCaso("CUENTA_INACTIVA", true);
        assertThat(r.intento()).isEqualTo("FALLIDO");
        assertThat(r.anulacion()).isEqualTo("CANCELADA");
        assertThat(r.preguntasAlProveedor()).isZero();
    }
}
