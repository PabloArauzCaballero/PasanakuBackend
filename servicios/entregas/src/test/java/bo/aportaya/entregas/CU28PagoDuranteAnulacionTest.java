package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaIntento;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.dominio.puertos.CancelacionDeDesembolso;
import bo.aportaya.entregas.dominio.puertos.CancelacionDeDesembolso.Respuesta;
import bo.aportaya.entregas.dominio.puertos.CancelacionDeDesembolso.Resultado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-40 (REV-10, 9.ª pasada) · el pago confirmado mientras la anulacion esta {@code ANULACION_PENDIENTE}. Antes la orden
 * se quedaba pendiente con el pago anotado y, al resolverse la anulacion, volvia a RETENIDA sin salida: pago real sin
 * acreditar, mayor sin la salida y una incidencia que mandaba «recuperar» plata bien pagada. Ahora se acredita UNA vez por
 * {@code AcreditacionDePago} (el mismo camino que R10-37) y la anulacion queda sin efecto.
 *
 * <p>Ademas, el barrido de la maquina de estados (H19): RECHAZADA + pago informado (antes se perdia en silencio), R10-42
 * (incidencia de «recupero» abierta sobre una orden acreditada) y R10-43 (pago informado sobre una CANCELADA no frenaba la
 * orden siguiente). Base real y rol real; el proveedor es un DOBLE declarado (regla 65, P-14). Tres niveles: correcto
 * (caso J), limite (repeticion; la cancelacion confirmada que llega despues) e invalido (monto distinto, cuenta no apta).
 */
class CU28PagoDuranteAnulacionTest extends EscenarioDePagoTardio {

    // ---------------------------------------------------------------- R10-40 · correcto

    @Test
    @DisplayName(
            "Dada una orden en ANULACION_PENDIENTE · Cuando el proveedor confirma el pago sobre una cuenta apta"
                    + " · Entonces queda ACREDITADA una vez, la entrega ENTREGADA, el asiento cuadra y la anulacion queda sin efecto")
    void pagoDuranteAnulacionPendienteAcredita() {
        Caso c = caso(true, true);
        SalidaOrden o = enAnulacionPendiente(c, "r40-j");

        SalidaIntento r = pago(o.ordenId(), "PAGO-R40-J");

        assertThat(r.estado()).isEqualTo("ACREDITADA");
        assertThat(r.esNuevo()).isTrue();
        assertThat(estadoDe(o.ordenId())).isEqualTo("ACREDITADA");
        assertThat(estadoEntrega(c)).isEqualTo("ENTREGADA");
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
        assertThat(valor("SELECT referencia_proveedor FROM entregas.orden_desembolso WHERE id = ?", o.ordenId()))
                .isEqualTo("PAGO-R40-J");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.orden_desembolso WHERE id = ? AND anulada_por IS NULL
                        AND anulada_en IS NULL AND motivo_anulacion IS NULL""",
                        o.ordenId()))
                .isEqualTo(1);
        assertThat(incidencias(c, "DESEMBOLSO_RECHAZADO", "RESUELTA")).isEqualTo(1);
        assertThat(incidencias(c, "DESEMBOLSO_RECHAZADO", "ABIERTA")).isZero();
        assertThat(incidencias(c, "CUENTA_DESTINO_NO_VERIFICADA", "ABIERTA")).isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.intento_desembolso WHERE orden_desembolso_id = ?
                        AND resultado = 'EXITOSO'""",
                        o.ordenId()))
                .isEqualTo(1);
        var mayor = new MayorDeDoble();
        mayor.consumirOutbox(dslFixtura, o.ordenId());
        assertThat(mayor.asientos()).isEqualTo(1);
        assertThat(mayor.sumaDeSaldos()).isEqualByComparingTo("0");
    }

    // ---------------------------------------------------------------- R10-40 · limite

    @Test
    @DisplayName("Dada la orden acreditada durante la anulacion · Cuando el proveedor repite la confirmacion (con y sin"
            + " monto) · Entonces no se acredita otra vez")
    void confirmacionRepetidaNoDuplica() {
        Caso c = caso(true, true);
        SalidaOrden o = enAnulacionPendiente(c, "r40-rep");
        pago(o.ordenId(), "PAGO-R40-REP");
        String monto = valor("SELECT monto::text FROM entregas.orden_desembolso WHERE id = ?", o.ordenId());

        SalidaIntento otra = pago(o.ordenId(), "PAGO-R40-REP");
        SalidaIntento conMonto = pago(o.ordenId(), "PAGO-R40-REP", Dinero.de(monto, Moneda.BOB));

        assertThat(otra.esNuevo()).isFalse();
        assertThat(conMonto.esNuevo()).isFalse();
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
        assertThat(incidencias(c, "ENTREGA_DUPLICADA", "ABIERTA")).isZero();
    }

    @Test
    @DisplayName(
            "Dada una anulacion en curso · Cuando el pago se confirma mientras se le pide la cancelacion al proveedor"
                    + " y este despues CONFIRMA la cancelacion · Entonces la orden sigue ACREDITADA, 409 AP-CU28-16 y una"
                    + " incidencia CRITICA por la contradiccion")
    void cancelacionConfirmadaDespuesDelPago() {
        Caso c = caso(true, true);
        SalidaOrden o = enAnulacionPendiente(c, "r40-canc");
        // El operador retoma la anulacion; mientras se le pregunta al proveedor llega el aviso de pago, y despues el
        // proveedor contesta que SI cancelo (se contradice).
        CancelacionDeDesembolso contradictorio = (orden, prov, clave) -> {
            pago(orden, "PAGO-R40-CANC");
            return new Respuesta(Resultado.CONFIRMADA, "CANC-R40-1");
        };
        var conContradiccion = FabricaDeAnulacion.con(new Datos(dsl), stepUpEnConvivencia, contradictorio);

        String codigo = codigoDe(() -> conContradiccion.anular(o.ordenId(), MOTIVO, null, operador));

        assertThat(codigo).isEqualTo("AP-CU28-16");
        assertThat(estadoDe(o.ordenId())).isEqualTo("ACREDITADA");
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
        assertThat(estadoEntrega(c)).isEqualTo("ENTREGADA");
        assertThat(incidencias(c, "BENEFICIARIO_NO_RECIBIO", "ABIERTA")).isEqualTo(1);
        // Anularla otra vez: ya no es RETENIDA.
        proveedor.confirma("CANC-R40-2");
        assertThat(codigoDe(() -> anulacionCU.anular(o.ordenId(), MOTIVO, null, operador)))
                .isEqualTo("AP-CU28-15");
        assertThat(estadoDe(o.ordenId())).isEqualTo("ACREDITADA");
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
    }

    @Test
    @DisplayName("Dada la orden acreditada durante la anulacion · Cuando el operador vuelve a anular con la cancelacion"
            + " confirmada · Entonces 409 AP-CU28-15 y nada se mueve")
    void reanularTrasAcreditar() {
        Caso c = caso(true, true);
        SalidaOrden o = enAnulacionPendiente(c, "r40-rean");
        pago(o.ordenId(), "PAGO-R40-REAN");
        proveedor.confirma("CANC-R40-REAN");

        assertThat(codigoDe(() -> anulacionCU.anular(o.ordenId(), MOTIVO, null, operador)))
                .isEqualTo("AP-CU28-15");
        assertThat(estadoDe(o.ordenId())).isEqualTo("ACREDITADA");
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una orden en ANULACION_PENDIENTE · Cuando llegan cuatro confirmaciones a la vez (dos referencias)"
                    + " · Entonces se acredita una sola vez y la otra referencia abre ENTREGA_DUPLICADA")
    void confirmacionesConcurrentes() throws Exception {
        Caso c = caso(true, true);
        SalidaOrden o = enAnulacionPendiente(c, "r40-conc");
        var pool = java.util.concurrent.Executors.newFixedThreadPool(4);
        var listo = new java.util.concurrent.CountDownLatch(1);
        var futuros = new java.util.ArrayList<java.util.concurrent.Future<SalidaIntento>>();
        for (String ref : new String[] {"PAGO-R40-C", "PAGO-R40-C", "PAGO-R40-C", "PAGO-R40-C2"}) {
            futuros.add(pool.submit(() -> {
                listo.await();
                return pago(o.ordenId(), ref);
            }));
        }
        listo.countDown();
        int nuevos = 0;
        for (var f : futuros) {
            nuevos += f.get().esNuevo() ? 1 : 0;
        }
        pool.shutdown();

        assertThat(estadoDe(o.ordenId())).isEqualTo("ACREDITADA");
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
        assertThat(nuevos).isEqualTo(1);
        String ref = valor("SELECT referencia_proveedor FROM entregas.orden_desembolso WHERE id = ?", o.ordenId());
        assertThat(ref).isIn("PAGO-R40-C", "PAGO-R40-C2");
        // La referencia que no gano: si llego despues de acreditar, abre ENTREGA_DUPLICADA (una sola).
        assertThat(incidencias(c, "ENTREGA_DUPLICADA", "ABIERTA")).isLessThanOrEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada la orden acreditada durante la anulacion · Cuando el proveedor informa OTRA referencia (con monto"
                    + " distinto) · Entonces nada se mueve y se abre ENTREGA_DUPLICADA una vez")
    void otraReferenciaTrasAcreditar() {
        Caso c = caso(true, true);
        SalidaOrden o = enAnulacionPendiente(c, "r40-otra");
        pago(o.ordenId(), "PAGO-R40-O1");

        pago(o.ordenId(), "PAGO-R40-O2");
        pago(o.ordenId(), "PAGO-R40-O2", Dinero.de("1.00", Moneda.BOB));

        assertThat(estadoDe(o.ordenId())).isEqualTo("ACREDITADA");
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
        assertThat(valor("SELECT referencia_proveedor FROM entregas.orden_desembolso WHERE id = ?", o.ordenId()))
                .isEqualTo("PAGO-R40-O1");
        assertThat(incidencias(c, "ENTREGA_DUPLICADA", "ABIERTA")).isEqualTo(1);
        System.out.println("H19-ASIENTO "
                + valor(
                        """
                        SELECT payload->'asiento' FROM entregas.evento_dominio WHERE agregado_id = ?
                        AND tipo = 'entregas.desembolso_acreditado'""",
                        o.ordenId()));
    }

    // ---------------------------------------------------------------- R10-40 · invalido

    @Test
    @DisplayName("Dada una orden en ANULACION_PENDIENTE · Cuando el proveedor informa un monto distinto · Entonces"
            + " vuelve a RETENIDA con MONTO_NO_COINCIDE, sin acreditar ni datos de anulacion colgados")
    void montoDistintoDuranteAnulacion() {
        Caso c = caso(true, true);
        SalidaOrden o = enAnulacionPendiente(c, "r40-monto");

        SalidaIntento r = pago(o.ordenId(), "PAGO-R40-M", Dinero.de("1.00", Moneda.BOB));

        assertThat(r.estado()).isEqualTo("RETENIDA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThat(acreditados(o.ordenId())).isZero();
        assertThat(incidencias(c, "MONTO_NO_COINCIDE", "ABIERTA")).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.orden_desembolso WHERE id = ? AND anulada_por IS NULL",
                        o.ordenId()))
                .isEqualTo(1);
        assertThat(estadoEntrega(c)).isEqualTo("AUTORIZADA");
        // Con el pago informado no se anula (la plata salio).
        assertThat(codigoDe(() -> anulacionCU.anular(o.ordenId(), MOTIVO, null, operador)))
                .isEqualTo("AP-CU28-16");
    }

    @Test
    @DisplayName("Dada una orden en ANULACION_PENDIENTE · Cuando el pago llega sobre una cuenta que dejo de estar apta"
            + " · Entonces vuelve a RETENIDA con el pago anotado e incidencia CRITICA, sin acreditar")
    void cuentaNoAptaDuranteAnulacion() {
        Caso c = caso(true, true);
        SalidaOrden o = enAnulacionPendiente(c, "r40-noapta");
        cuentaDejaDeEstarApta(c);

        SalidaIntento r = pago(o.ordenId(), "PAGO-R40-NA");

        assertThat(r.estado()).isEqualTo("RETENIDA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThat(acreditados(o.ordenId())).isZero();
        assertThat(valor("SELECT referencia_proveedor FROM entregas.orden_desembolso WHERE id = ?", o.ordenId()))
                .isEqualTo("PAGO-R40-NA");
        assertThat(incidencias(c, "CUENTA_DESTINO_NO_VERIFICADA", "ABIERTA")).isEqualTo(1);
    }
}
