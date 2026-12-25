package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
 * R10-33 (REV-10, 7.ª pasada) · agotar los intentos de una orden NO convierte un «no sé si pagué» en «no pagué». Antes,
 * sin siguiente intento la orden pasaba a RECHAZADA y salia {@code entregas.desembolso_rechazado} (libera el saldo) aunque
 * los intentos fueran TIMEOUT: la entrega admitia una segunda orden y, si alguno se habia pagado, eran dos pagos.
 * Ahora: si ALGUN intento quedo PENDIENTE/TIMEOUT, la orden queda RETENIDA (viva) con incidencia, y se libera solo por la
 * anulacion de R10-23 (cancelacion confirmada por el proveedor). RECHAZADA solo si todos los intentos son «no ejecutada».
 * Base real; el proveedor es un DOBLE declarado (regla 65, P-14). Tres niveles: correcto (cuatro desconocidos → RETENIDA),
 * limite (mezcla desconocido + definitivo → RETENIDA) e invalido/negativo (todos «no ejecutada» → RECHAZADA; la base no
 * deja escribir RECHAZADA con un TIMEOUT).
 */
class CU28DesconocidoAgotadoTest extends EscenarioDeDesembolso {

    FabricaDeAnulacion.ProveedorDoble proveedor;
    CU28AnularOrden anulacionCU;

    @BeforeEach
    void armarAnulacion() {
        proveedor = new FabricaDeAnulacion.ProveedorDoble();
        anulacionCU = FabricaDeAnulacion.con(new Datos(dsl), stepUpEnConvivencia, proveedor);
    }

    String estadoDe(UUID ordenId) {
        return String.valueOf(
                dslFixtura.fetchValue("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", ordenId));
    }

    long eventosDeRechazo(UUID ordenId) {
        return ((Number) dslFixtura.fetchValue(
                        """
                        SELECT count(*) FROM entregas.evento_dominio
                        WHERE tipo = 'entregas.desembolso_rechazado' AND agregado_id = ?""",
                        ordenId))
                .longValue();
    }

    long incidenciasAbiertas(UUID entregaId) {
        return ((Number) dslFixtura.fetchValue(
                        """
                        SELECT count(*) FROM entregas.incidencia_entrega
                        WHERE entrega_id = ? AND tipo = 'DESEMBOLSO_RECHAZADO' AND estado = 'ABIERTA'""",
                        entregaId))
                .longValue();
    }

    void contesta(UUID ordenId, String codigo) {
        transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(ordenId, arranco(), false, null, codigo, "respuesta del banco"), tesoreria));
    }

    /** La segunda orden para la misma entrega: vacio si se emitio (el defecto), o el error que la frena. */
    String segundaOrden(Caso c, String clave) {
        try {
            transaccion.execute(t -> desembolsoCU.emitir(orden(c, clave), tesoreria));
            return "EMITIDA";
        } catch (RuntimeException e) {
            return "FRENADA";
        }
    }

    @Test
    @DisplayName("Dada una orden emitida · Cuando el proveedor contesta cuatro veces sin saber si pagó · Entonces la"
            + " orden queda RETENIDA, no sale desembolso_rechazado, hay incidencia y la entrega no admite otra orden")
    void cuatroDesconocidosNoLiberan() throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r33-agota"), tesoreria));
        contesta(o.ordenId(), null);
        contesta(o.ordenId(), "SIN_RESPUESTA");
        contesta(o.ordenId(), null);
        contesta(o.ordenId(), "SIN_RESPUESTA");

        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThat(eventosDeRechazo(o.ordenId())).isZero();
        assertThat(incidenciasAbiertas(c.entregaId())).isEqualTo(1);
        assertThat(segundaOrden(c, "r33-agota-2")).isEqualTo("FRENADA");

        // Liberar pasa por R10-23: llego al proveedor, asi que sin su confirmacion queda ANULACION_PENDIENTE.
        proveedor.noSabe();
        assertThat(anulacionCU
                        .anular(o.ordenId(), "Conciliacion: desenlace desconocido", null, deOperador())
                        .estado())
                .isEqualTo("ANULACION_PENDIENTE");
        assertThat(segundaOrden(c, "r33-agota-3")).isEqualTo("FRENADA");
        // Con la cancelacion confirmada, CANCELADA: recien ahi la entrega vuelve a admitir otra orden.
        proveedor.confirma("CANC-R33-1");
        assertThat(anulacionCU
                        .anular(o.ordenId(), "Conciliacion: desenlace desconocido", null, deOperador())
                        .estado())
                .isEqualTo("CANCELADA");
        assertThat(incidenciasAbiertas(c.entregaId())).isZero();
    }

    @Test
    @DisplayName("Dada una orden cuyo proveedor contestó sin saber si pagó · Cuando después contesta CUENTA_CERRADA"
            + " · Entonces la orden queda RETENIDA y no se anuncia el rechazo, porque el primer intento pudo pagarse")
    void mezclaDesconocidoYDefinitivo() {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r33-mezcla"), tesoreria));
        contesta(o.ordenId(), null);
        contesta(o.ordenId(), "CUENTA_CERRADA");

        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThat(eventosDeRechazo(o.ordenId())).isZero();
        assertThat(segundaOrden(c, "r33-mezcla-2")).isEqualTo("FRENADA");
    }

    @Test
    @DisplayName("Dada una orden emitida · Cuando el proveedor declara no ejecutado cada intento hasta agotarlos"
            + " · Entonces la orden queda RECHAZADA con su evento y la entrega admite otra orden")
    void todosNoEjecutadaEsRechazada() {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r33-inactiva"), tesoreria));
        for (int i = 0; i < INTENTOS_MAXIMOS + 1; i++) {
            contesta(o.ordenId(), "CUENTA_INACTIVA");
        }
        assertThat(estadoDe(o.ordenId())).isEqualTo("RECHAZADA");
        assertThat(eventosDeRechazo(o.ordenId())).isEqualTo(1);
        assertThat(segundaOrden(c, "r33-inactiva-2")).isEqualTo("EMITIDA");
    }

    @Test
    @DisplayName("Dada una orden emitida · Cuando el proveedor contesta CUENTA_CERRADA en su único intento"
            + " · Entonces la orden queda RECHAZADA con su evento")
    void definitivoUnicoEsRechazada() {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r33-cerrada"), tesoreria));
        contesta(o.ordenId(), "CUENTA_CERRADA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RECHAZADA");
        assertThat(eventosDeRechazo(o.ordenId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · R10-33 · en la base: con un intento TIMEOUT la orden no pasa a RECHAZADA (rol svc_entregas)")
    void laBaseNoDejaRechazarConTimeout() {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r33-base"), tesoreria));
        contesta(o.ordenId(), null);
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_entregas");
                    return dsl.execute(
                            "UPDATE entregas.orden_desembolso SET estado = 'RECHAZADA' WHERE id = ?", o.ordenId());
                }))
                .hasMessageContaining("R-DES-07");
        assertThat(estadoDe(o.ordenId())).isNotEqualTo("RECHAZADA");
    }
}
