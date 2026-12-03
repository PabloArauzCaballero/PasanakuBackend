package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaIntento;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H19 (REV-10, 9.ª pasada) · barrido de la maquina de estados de la orden frente a un pago informado: RECHAZADA + pago
 * (antes se perdia en silencio), R10-43 (pago sobre una CANCELADA no frenaba la orden siguiente: ahora 409 AP-CU28-22) y
 * R10-42 (la incidencia de «recupero» quedaba abierta sobre una orden acreditada, y decia «recupero» con la cuenta apta).
 * Base real y rol real; el proveedor es un DOBLE declarado (regla 65, P-14).
 */
class CU28PagoSobreOrdenCerradaTest extends EscenarioDePagoTardio {

    // ---------------------------------------------------------------- barrido: RECHAZADA

    @Test
    @DisplayName("Dada una orden RECHAZADA (fallo definitivo) · Cuando el proveedor informa despues que pago · Entonces"
            + " queda anotado con una incidencia CRITICA de posible doble pago (una sola), sin acreditar")
    void pagoSobreRechazadaNoSePierde() {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r40-rech"), tesoreria));
        contesta(o.ordenId(), "CUENTA_CERRADA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RECHAZADA");

        pago(o.ordenId(), "PAGO-R40-RECH");
        pago(o.ordenId(), "PAGO-R40-RECH");

        assertThat(estadoDe(o.ordenId())).isEqualTo("RECHAZADA");
        assertThat(acreditados(o.ordenId())).isZero();
        assertThat(valor("SELECT referencia_proveedor FROM entregas.orden_desembolso WHERE id = ?", o.ordenId()))
                .isEqualTo("PAGO-R40-RECH");
        assertThat(incidencias(c, "ENTREGA_DUPLICADA", "ABIERTA")).isEqualTo(1);
        // R10-43: con ese pago sin conciliar, la entrega no admite otra orden.
        assertThat(codigoDe(() -> transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r40-rech-2"), tesoreria))))
                .isEqualTo("AP-CU28-22");
    }

    // ---------------------------------------------------------------- R10-43

    @Test
    @DisplayName("Dada una orden CANCELADA con la cancelacion confirmada · Cuando el proveedor informa despues un pago"
            + " · Entonces la orden siguiente se frena con 409 AP-CU28-22")
    void pagoSobreCanceladaFrenaLaSiguiente() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "r43-j2");
        proveedor.confirma("CANC-R43");
        assertThat(anulacionCU.anular(o.ordenId(), MOTIVO, null, operador).estado())
                .isEqualTo("CANCELADA");

        pago(o.ordenId(), "PAGO-R43");

        assertThat(estadoDe(o.ordenId())).isEqualTo("CANCELADA");
        assertThat(codigoDe(() -> transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r43-j2-2"), tesoreria))))
                .isEqualTo("AP-CU28-22");
    }

    @Test
    @DisplayName(
            "Dada una orden CANCELADA sin pago informado · Cuando se emite otra · Entonces se emite (control R10-23)")
    void canceladaSinPagoDejaEmitir() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "r43-ok");
        proveedor.confirma("CANC-R43-OK");
        anulacionCU.anular(o.ordenId(), MOTIVO, null, operador);

        SalidaOrden otra = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "r43-ok-2"), tesoreria));

        assertThat(otra.esNueva()).isTrue();
    }

    // ---------------------------------------------------------------- R10-42

    @Test
    @DisplayName(
            "Dada una RETENIDA por desenlace con un pago retenido por cuenta no apta · Cuando la cuenta vuelve a"
                    + " estar apta y el proveedor reenvia el pago · Entonces se acredita y la incidencia de recupero se resuelve")
    void recuperoSeResuelveAlAcreditar() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "r42-i");
        cuentaDejaDeEstarApta(c);
        pago(o.ordenId(), "PAGO-R42-I");
        assertThat(incidencias(c, "CUENTA_DESTINO_NO_VERIFICADA", "ABIERTA")).isEqualTo(1);
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'VERIFICADA', verificada_en = now()
                WHERE id = ?""",
                c.cuentaId());

        SalidaIntento r = pago(o.ordenId(), "PAGO-R42-I");

        assertThat(r.estado()).isEqualTo("ACREDITADA");
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
        assertThat(incidencias(c, "CUENTA_DESTINO_NO_VERIFICADA", "ABIERTA")).isZero();
        assertThat(incidencias(c, "CUENTA_DESTINO_NO_VERIFICADA", "RESUELTA")).isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una RETENIDA con monto en discusion sobre cuenta apta · Cuando llega otra referencia · Entonces"
            + " la incidencia no manda «gestionar el recupero»")
    void otraReferenciaConCuentaAptaNoDiceRecupero() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "r42-g2");
        String monto = valor("SELECT monto::text FROM entregas.orden_desembolso WHERE id = ?", o.ordenId());
        pago(o.ordenId(), "PAGO-R42-M", Dinero.de("1.00", Moneda.BOB));

        pago(o.ordenId(), "PAGO-R42-M2", Dinero.de(monto, Moneda.BOB));

        assertThat(acreditados(o.ordenId())).isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.incidencia_entrega WHERE entrega_id = ?
                        AND descripcion ILIKE '%recupero%'""",
                        c.entregaId()))
                .isZero();
    }
}
