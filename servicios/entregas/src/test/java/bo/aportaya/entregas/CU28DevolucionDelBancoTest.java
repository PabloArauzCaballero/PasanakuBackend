package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor.Resultado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-28 · el banco devuelve la plata de una entrega, con el aviso firmado y PostgreSQL real. */
class CU28DevolucionDelBancoTest extends EscenarioDeDevolucion {

    @Test
    @DisplayName(
            "Dada una entrega ya confirmada · Cuando el banco devuelve la plata · Entonces la orden queda DEVUELTA_POR_BANCO, la entrega vuelve a estar por pagar y sale el contra-asiento exacto")
    void devuelveUnaEntregaConfirmada() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-1");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("ENTREGADA");

        var salida = devolucion(orden, "DEV-1", "CUENTA_CERRADA", "6000.00");

        assertThat(salida.resultado()).isEqualTo(Resultado.PROCESADO);
        assertThat(estadoDeLaOrden(orden)).isEqualTo("DEVUELTA_POR_BANCO");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("AUTORIZADA");
        assertThat(pagada(c))
                .as("esa plata volvio: ya no dice cuando ni cuanto se pago")
                .isEqualTo("sin pago");
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.historial_estado_entrega WHERE entrega_id = ? AND estado_anterior = 'ENTREGADA' AND estado_nuevo = 'AUTORIZADA'",
                        c.entregaId()))
                .isEqualTo(1);
        assertThat(eventos("entregas.desembolso_devuelto")).isEqualTo(1);
        assertThat(eventos("entregas.turno_devuelto")).isEqualTo(1);
        assertThat(eventos("entregas.entrega_reversada")).isEqualTo(1);
        // Sumado por cuenta, el asiento de la entrega y su contra-asiento se anulan.
        assertThat(
                        dslFixtura.fetch(
                                """
                        SELECT p->>'cuenta', sum((p->>'debe')::numeric - (p->>'haber')::numeric)
                          FROM entregas.evento_dominio e, jsonb_array_elements(e.payload->'asiento'->'partidas') p
                         WHERE e.tipo IN ('entregas.desembolso_acreditado', 'entregas.entrega_reversada')
                         GROUP BY 1"""))
                .hasSize(2)
                .allSatisfy(f -> assertThat(f.get(1, BigDecimal.class)).isZero());
        // El texto del banco no sale en ningun evento.
        assertThat(
                        contar(
                                "SELECT count(*)::int FROM entregas.evento_dominio WHERE payload::text LIKE '%texto del banco%'"))
                .isZero();
    }

    @Test
    @DisplayName(
            "evento duplicado: la misma devolución dos veces deja un solo efecto; con otra referencia, una sola incidencia")
    void repetida() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-2");
        devolucion(orden, "DEV-2", "CUENTA_CERRADA", "6000.00");

        devolucion(orden, "DEV-2", "CUENTA_CERRADA", "6000.00");
        assertThat(eventos("entregas.entrega_reversada")).isEqualTo(1);
        assertThat(eventos("entregas.desembolso_devuelto")).isEqualTo(1);
        assertThat(incidencias(c)).isZero();

        devolucion(orden, "DEV-2-BIS", "CUENTA_CERRADA", "6000.00");
        devolucion(orden, "DEV-2-BIS", "CUENTA_CERRADA", "6000.00");
        assertThat(eventos("entregas.entrega_reversada")).isEqualTo(1);
        assertThat(incidencias(c)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "fuera de orden: la devolución llega antes que la confirmación · Entonces nada se acredita ni se asienta, tampoco cuando la confirmación llega después")
    void antesQueLaConfirmacion() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);

        devolucion(orden, "DEV-3", "TITULAR_NO_COINCIDE", "6000.00");
        pago(orden, "PAGO-3");
        pago(orden, "PAGO-3");

        assertThat(estadoDeLaOrden(orden)).isEqualTo("DEVUELTA_POR_BANCO");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("AUTORIZADA");
        assertThat(eventos("entregas.desembolso_devuelto")).isEqualTo(1);
        assertThat(eventos("entregas.desembolso_acreditado")).isZero();
        assertThat(eventos("entregas.entrega_reversada")).isZero();
        assertThat(eventos("entregas.turno_devuelto")).isZero();
        assertThat(incidencias(c)).isZero();
    }

    @Test
    @DisplayName(
            "Dada una entrega ya confirmada · Cuando el banco devuelve un importe distinto del pagado · Entonces no se mueve nada y queda una sola incidencia crítica")
    void parcial() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-4");

        devolucion(orden, "DEV-4", "CUENTA_CERRADA", "5999.99");
        devolucion(orden, "DEV-4", "CUENTA_CERRADA", "5999.99");

        assertThat(estadoDeLaOrden(orden)).isEqualTo("ACREDITADA");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("ENTREGADA");
        assertThat(eventos("entregas.desembolso_devuelto")).isZero();
        assertThat(incidencias(c)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una entrega devuelta porque la cuenta está cerrada · Cuando se paga de nuevo · Entonces no se puede a la misma cuenta (AP-CU28-29), sí a otra, y se confirma una segunda vez")
    void seVuelveAPagarAOtraCuenta() {
        Caso c = caso(true, true);
        UUID primera = emitida(c);
        pago(primera, "PAGO-5");
        devolucion(primera, "DEV-5", "CUENTA_CERRADA", "6000.00");

        assertThatThrownBy(() -> emitida(c))
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU28-29"));

        UUID segunda = emitidaA(c, otraCuenta(c));
        pago(segunda, "PAGO-6");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("ENTREGADA");
        assertThat(pagada(c)).as("los datos son los del segundo pago").isEqualTo("6000.00 orden " + segunda);
        assertThat(dslFixtura
                        .fetch(
                                """
                        SELECT tipo || ' ' || (payload->>'numeroDePago') FROM entregas.evento_dominio
                         WHERE tipo IN ('entregas.desembolso_acreditado', 'entregas.entrega_reversada')
                         ORDER BY 1""")
                        .getValues(0, String.class))
                .containsExactly(
                        "entregas.desembolso_acreditado 1",
                        "entregas.desembolso_acreditado 2",
                        "entregas.entrega_reversada 1");

        // Un aviso viejo sobre la primera orden ya no puede tocar el pago bueno.
        devolucion(primera, "DEV-5", "CUENTA_CERRADA", "6000.00");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("ENTREGADA");
        assertThat(eventos("entregas.entrega_reversada")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una entrega ya confirmada · Cuando el banco la devuelve por un motivo que no conocemos · Entonces se guarda como OTRO y se puede pagar de nuevo a la misma cuenta")
    void motivoDesconocido() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-7");

        devolucion(orden, "DEV-7", "R99-raro", "6000.00");

        assertThat(texto("SELECT motivo_devolucion FROM entregas.orden_desembolso WHERE id = ?", orden))
                .isEqualTo("OTRO");
        assertThat(estadoDeLaOrden(emitida(c))).isEqualTo("ENVIADA_A_PROVEEDOR");
    }

    @Test
    @DisplayName(
            "Dada una orden devuelta por el banco · Cuando el proveedor informa otro pago de esa orden · Entonces queda una incidencia crítica y no se emite otra orden hasta conciliarla")
    void otroPagoDespuesDeLaDevolucion() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-8");
        devolucion(orden, "DEV-8", "OTRO", "6000.00");

        pago(orden, "PAGO-8-BIS");
        pago(orden, "PAGO-8-BIS");

        assertThat(incidencias(c)).isEqualTo(1);
        assertThatThrownBy(() -> emitida(c))
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU28-22"));
    }

    @Test
    @DisplayName(
            "Dada una orden con más de un intento sin desenlace conocido · Cuando el banco devuelve la plata de uno · Entonces la entrega no se libera y la orden queda RETENIDA para conciliar")
    void conOtroIntentoSinDesenlace() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        dslFixtura.execute(
                """
                INSERT INTO entregas.intento_desembolso
                    (id, orden_desembolso_id, numero_intento, iniciado_en, finalizado_en, resultado, codigo_error)
                VALUES (gen_random_uuid(), ?, 9, now(), now(), 'TIMEOUT', 'TIMEOUT')""",
                orden);

        devolucion(orden, "DEV-11", "CUENTA_CERRADA", "6000.00");
        devolucion(orden, "DEV-11", "CUENTA_CERRADA", "6000.00");

        assertThat(estadoDeLaOrden(orden)).isEqualTo("RETENIDA");
        assertThat(eventos("entregas.desembolso_devuelto")).isZero();
        assertThat(incidencias(c)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una orden que el banco había rechazado · Cuando llega una devolución de esa orden · Entonces la orden no cambia y queda una incidencia crítica")
    void sobreOrdenRechazada() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        dslFixtura.execute(
                "UPDATE entregas.intento_desembolso SET resultado = 'FALLIDO', codigo_error = 'CUENTA_CERRADA' WHERE orden_desembolso_id = ?",
                orden);
        dslFixtura.execute("UPDATE entregas.orden_desembolso SET estado = 'RECHAZADA' WHERE id = ?", orden);

        devolucion(orden, "DEV-12", "CUENTA_CERRADA", "6000.00");

        assertThat(estadoDeLaOrden(orden)).isEqualTo("RECHAZADA");
        assertThat(eventos("entregas.desembolso_devuelto")).isZero();
        assertThat(incidencias(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza en la base: una orden devuelta sin sus datos, o que vuelve a moverse (R-DES-10)")
    void laBaseLoSostiene() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);

        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE entregas.orden_desembolso SET estado = 'DEVUELTA_POR_BANCO' WHERE id = ?", orden))
                .as("sin devolucion que cubra el pago")
                .hasMessageContaining("R-DES-10");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE entregas.orden_desembolso SET estado = 'DEVUELTA_POR_BANCO', devolucion_ref = 'DEV-8' WHERE id = ?",
                        orden))
                .as("con la referencia, pero sin fecha ni motivo")
                .hasMessageContaining("ck_orden_desembolso_devuelta");
        devolucion(orden, "DEV-9", "CUENTA_CERRADA", "6000.00");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE entregas.orden_desembolso SET estado = 'EN_PROCESO' WHERE id = ?", orden))
                .hasMessageContaining("R-DES-10");
    }

    @Test
    @DisplayName("rechaza una devolución de una orden que no existe, sin escribir nada")
    void ordenInexistente() {
        assertThat(devolucion(UUID.randomUUID(), "DEV-10", "CUENTA_CERRADA", "6000.00")
                        .resultado())
                .isEqualTo(Resultado.ORDEN_INEXISTENTE);
        assertThat(eventos("entregas.desembolso_devuelto")).isZero();
    }

    private UUID otraCuenta(Caso c) {
        var cuenta = transaccion.execute(t -> cuentaCU.registrar(
                new EntradaRegistro(
                        "AHORRO", "Otro Banco de Prueba", "4099999999", NOMBRE, DOCUMENTO, NOMBRE, DOCUMENTO, "BOB"),
                c.ctx()));
        fixtura.verificadaPorElVerificador(cuenta.cuentaId());
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour' WHERE id = ?",
                cuenta.cuentaId());
        return cuenta.cuentaId();
    }

    /** El monto pagado que guarda la entrega y la orden de la que salio su fecha (condicion 304). */
    private String pagada(Caso c) {
        return dslFixtura
                .fetchOptional(
                        """
                        SELECT e.monto_efectivamente_entregado || ' orden ' || o.id
                          FROM entregas.entrega_fondo e
                          JOIN entregas.orden_desembolso o ON o.entrega_id = e.id AND o.estado = 'ACREDITADA' AND o.acreditada_en = e.fecha_entrega
                         WHERE e.id = ? AND e.monto_efectivamente_entregado = o.monto""",
                        c.entregaId())
                .map(f -> f.get(0, String.class))
                .orElseGet(() -> contar(
                                        "SELECT count(*)::int FROM entregas.entrega_fondo WHERE id = ? AND fecha_entrega IS NULL AND monto_efectivamente_entregado = 0",
                                        c.entregaId())
                                == 1
                        ? "sin pago"
                        : "con datos de un pago que no es el vigente");
    }
}
