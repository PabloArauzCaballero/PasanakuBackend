package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaIntento;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-37 (REV-10, 8.ª pasada) · el desenlace desconocido que se resuelve como PAGADO. Una orden que se quedo sin intentos
 * con algun TIMEOUT queda RETENIDA (R10-33); si despues el proveedor confirma que SI pago, antes no habia salida: seguia
 * RETENIDA, la entrega AUTORIZADA, sin {@code desembolso_acreditado}, y se abria una incidencia que mandaba «gestionar el
 * recupero» de plata bien pagada. Ahora el pago confirmado sobre una cuenta APTA recorre el mismo camino del exito en vuelo.
 * Base real y rol real; el proveedor es un DOBLE declarado (regla 65, P-14). Tres niveles: correcto (caso E del informe),
 * limite (la misma confirmacion dos veces; cuenta que dejo de estar apta; retenida por cuenta y no por desenlace) e invalido
 * (otra referencia sobre una ya acreditada; monto distinto).
 */
class CU28PagoTardioRetenidaTest extends EscenarioDeDesembolso {

    String estadoDe(UUID ordenId) {
        return String.valueOf(
                dslFixtura.fetchValue("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", ordenId));
    }

    String estadoEntrega(Caso c) {
        return String.valueOf(
                dslFixtura.fetchValue("SELECT estado FROM entregas.entrega_fondo WHERE id = ?", c.entregaId()));
    }

    int acreditados(UUID ordenId) {
        return contar(
                """
                SELECT count(*)::int FROM entregas.evento_dominio
                 WHERE tipo = 'entregas.desembolso_acreditado' AND agregado_id = ?""",
                ordenId);
    }

    int incidencias(Caso c, String tipo, String estado) {
        return contar(
                "SELECT count(*)::int FROM entregas.incidencia_entrega WHERE entrega_id = ? AND tipo = ? AND estado = ?",
                c.entregaId(),
                tipo,
                estado);
    }

    void contesta(UUID ordenId, String codigo) {
        transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(ordenId, arranco(), false, null, codigo, "respuesta del banco"), tesoreria));
    }

    SalidaIntento pago(UUID ordenId, String referencia) {
        return transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(ordenId, arranco(), true, referencia, null, "pagado"), tesoreria));
    }

    /** Caso E del informe: cuatro respuestas sin desenlace dejan la orden RETENIDA (R10-33). */
    SalidaOrden retenidaPorDesenlace(Caso c, String clave) {
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, clave), tesoreria));
        contesta(o.ordenId(), null);
        contesta(o.ordenId(), "SIN_RESPUESTA");
        contesta(o.ordenId(), null);
        contesta(o.ordenId(), "SIN_RESPUESTA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThat(incidencias(c, "DESEMBOLSO_RECHAZADO", "ABIERTA")).isEqualTo(1);
        return o;
    }

    @Test
    @DisplayName("Dada una orden RETENIDA por desenlace desconocido · Cuando el proveedor confirma el pago sobre una"
            + " cuenta apta · Entonces la orden queda ACREDITADA, la entrega ENTREGADA, sale un desembolso_acreditado"
            + " cuyo asiento cuadra y la incidencia de desenlace queda resuelta, sin incidencia de recupero")
    void pagoTardioSobreCuentaAptaAcredita() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "r37-e");

        SalidaIntento r = pago(o.ordenId(), "PAGO-R37-E");

        assertThat(r.estado()).isEqualTo("ACREDITADA");
        assertThat(r.esNuevo()).isTrue();
        assertThat(estadoDe(o.ordenId())).isEqualTo("ACREDITADA");
        assertThat(dslFixtura.fetchValue(
                        "SELECT referencia_proveedor FROM entregas.orden_desembolso WHERE id = ?", o.ordenId()))
                .isEqualTo("PAGO-R37-E");
        assertThat(estadoEntrega(c)).isEqualTo("ENTREGADA");
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.intento_desembolso
                         WHERE orden_desembolso_id = ? AND resultado = 'EXITOSO'""",
                        o.ordenId()))
                .isEqualTo(1);
        assertThat(incidencias(c, "DESEMBOLSO_RECHAZADO", "ABIERTA")).isZero();
        assertThat(incidencias(c, "DESEMBOLSO_RECHAZADO", "RESUELTA")).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.incidencia_entrega WHERE entrega_id = ? AND tipo <> ?",
                        c.entregaId(),
                        "DESEMBOLSO_RECHAZADO"))
                .as("no se abre la incidencia de recupero (R10-37)")
                .isZero();

        // El mayor (doble de nucleo, regla 65): un asiento, que cuadra.
        var mayor = new MayorDeDoble();
        mayor.consumirOutbox(dslFixtura, o.ordenId());
        assertThat(mayor.asientos()).isEqualTo(1);
        assertThat(mayor.sumaDeSaldos()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("Dada una orden RETENIDA acreditada por el pago tardío · Cuando el proveedor repite la misma"
            + " confirmación · Entonces no se acredita dos veces ni sale un segundo evento")
    void mismaConfirmacionDosVeces() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "r37-doble");
        pago(o.ordenId(), "PAGO-R37-D");

        SalidaIntento otra = pago(o.ordenId(), "PAGO-R37-D");

        assertThat(otra.estado()).isEqualTo("ACREDITADA");
        assertThat(otra.esNuevo()).isFalse();
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
        var mayor = new MayorDeDoble();
        mayor.consumirOutbox(dslFixtura, o.ordenId());
        assertThat(mayor.asientos()).isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una orden RETENIDA por desenlace cuya cuenta destino dejó de estar apta · Cuando el proveedor"
            + " confirma el pago · Entonces sigue RETENIDA, sin acreditar, con incidencia CRITICA")
    void pagoTardioSobreCuentaNoAptaSigueRetenida() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "r37-noapta");
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario
                   SET estado_verificacion = 'PENDIENTE', verificada_en = NULL
                 WHERE id = ?""",
                c.cuentaId());

        SalidaIntento r = pago(o.ordenId(), "PAGO-R37-N");

        assertThat(r.estado()).isEqualTo("RETENIDA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThat(estadoEntrega(c)).isEqualTo("AUTORIZADA");
        assertThat(acreditados(o.ordenId())).isZero();
        assertThat(incidencias(c, "CUENTA_DESTINO_NO_VERIFICADA", "ABIERTA")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una orden RETENIDA porque su cuenta dejó de estar apta (R10-18, no por desenlace) · Cuando la"
                    + " cuenta vuelve a estar apta y el proveedor informa un pago · Entonces sigue RETENIDA: la decide una persona")
    void retenidaPorCuentaNoSeAcreditaSola() {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r37-r18"), tesoreria));
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'PENDIENTE' WHERE id = ?",
                c.cuentaId());
        contesta(o.ordenId(), "SIN_RESPUESTA"); // reintentable hacia cuenta no apta → RETENIDA (R10-18)
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'VERIFICADA' WHERE id = ?",
                c.cuentaId());

        SalidaIntento r = pago(o.ordenId(), "PAGO-R37-R18");

        assertThat(r.estado()).isEqualTo("RETENIDA");
        assertThat(acreditados(o.ordenId())).isZero();
        assertThat(estadoEntrega(c)).isEqualTo("AUTORIZADA");
    }

    @Test
    @DisplayName("rechaza · Dada una orden ya acreditada por el pago tardío · Cuando el proveedor informa OTRA"
            + " referencia · Entonces no se mueve nada y se abre una sola incidencia CRITICA de posible doble pago")
    void otraReferenciaSobreAcreditada() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "r37-otra");
        pago(o.ordenId(), "PAGO-R37-O1");

        SalidaIntento r = pago(o.ordenId(), "PAGO-R37-O2");
        pago(o.ordenId(), "PAGO-R37-O2");

        assertThat(r.estado()).isEqualTo("ACREDITADA");
        assertThat(r.esNuevo()).isFalse();
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
        assertThat(dslFixtura.fetchValue(
                        "SELECT referencia_proveedor FROM entregas.orden_desembolso WHERE id = ?", o.ordenId()))
                .isEqualTo("PAGO-R37-O1");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.incidencia_entrega
                         WHERE entrega_id = ? AND tipo = 'ENTREGA_DUPLICADA' AND severidad = 'CRITICA'
                           AND estado = 'ABIERTA'""",
                        c.entregaId()))
                .isEqualTo(1);
    }

    SalidaIntento pagoPor(UUID ordenId, String referencia, String monto) {
        return transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(ordenId, arranco(), true, referencia, null, "pagado", bob(monto)), tesoreria));
    }

    int incidenciasDeMonto(Caso c) {
        return contar(
                """
                SELECT count(*)::int FROM entregas.incidencia_entrega
                 WHERE entrega_id = ? AND tipo = 'MONTO_NO_COINCIDE' AND severidad = 'CRITICA' AND estado = 'ABIERTA'""",
                c.entregaId());
    }

    @Test
    @DisplayName("rechaza · Dada una orden RETENIDA por desenlace · Cuando el proveedor confirma un pago por un monto"
            + " distinto · Entonces no se acredita, queda RETENIDA con una incidencia MONTO_NO_COINCIDE · Y repetir la"
            + " misma referencia (con o sin monto) no la acredita ni duplica la incidencia")
    void montoDistintoSobreRetenida() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "r37-monto");

        SalidaIntento r = pagoPor(o.ordenId(), "PAGO-R37-M", "1.00");
        pagoPor(o.ordenId(), "PAGO-R37-M", "1.00");
        SalidaIntento sinMonto = pago(o.ordenId(), "PAGO-R37-M");

        assertThat(r.estado()).isEqualTo("RETENIDA");
        assertThat(sinMonto.estado()).isEqualTo("RETENIDA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThat(acreditados(o.ordenId())).isZero();
        assertThat(estadoEntrega(c)).isEqualTo("AUTORIZADA");
        assertThat(incidenciasDeMonto(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · Dada una orden en vuelo · Cuando el proveedor confirma un pago por un monto distinto"
            + " · Entonces no se acredita: queda RETENIDA con una incidencia MONTO_NO_COINCIDE")
    void montoDistintoEnVuelo() {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r37-monto-vuelo"), tesoreria));

        SalidaIntento r = pagoPor(o.ordenId(), "PAGO-R37-MV", "1.00");

        assertThat(r.estado()).isEqualTo("RETENIDA");
        assertThat(acreditados(o.ordenId())).isZero();
        assertThat(incidenciasDeMonto(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una orden RETENIDA por desenlace · Cuando el proveedor confirma el pago con el monto exacto"
            + " de la orden · Entonces se acredita una vez")
    void montoExactoAcredita() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "r37-exacto");
        String monto = String.valueOf(
                dslFixtura.fetchValue("SELECT monto::text FROM entregas.orden_desembolso WHERE id = ?", o.ordenId()));

        assertThat(pagoPor(o.ordenId(), "PAGO-R37-X", monto).estado()).isEqualTo("ACREDITADA");
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
        assertThat(incidenciasDeMonto(c)).isZero();
    }
}
