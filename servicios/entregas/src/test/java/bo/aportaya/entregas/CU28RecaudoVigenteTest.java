package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo.Recaudo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-20b · R20-01: CU-28 relee el recaudo del periodo a su dueño ({@code aportes}) justo antes de emitir la orden de
 * desembolso (reglas 98.4.2 y 91.3). Los tres niveles del contrato {@code GET /aportes/periodos/{id}/recaudo} (regla
 * 65), contra el DOBLE declarado {@link DoblesDelPozo.Aportes}: el contrato real del adaptador se ejercita en
 * {@code AdaptadoresDelPozoTest}; ninguna prueba de aca verifica al servicio real.
 */
class CU28RecaudoVigenteTest extends EscenarioDeDesembolso {

    private Recaudo conConfirmado(String confirmado) {
        Recaudo antes = aportesDoble.consultar(UUID.randomUUID()).orElseThrow();
        return new Recaudo(
                antes.periodoId(),
                antes.grupoId(),
                OffsetDateTime.now(),
                bob("6000.00"),
                Dinero.de(confirmado, Moneda.BOB),
                bob("0.00"));
    }

    private int ordenesDe(UUID entregaId) {
        return dslFixtura
                .fetchOne("SELECT count(*) FROM entregas.orden_desembolso WHERE entrega_id = ?", entregaId)
                .get(0, Integer.class);
    }

    private void rechaza(Caso c, String clave, String codigo) {
        assertThatThrownBy(() -> transaccion.execute(t -> desembolsoCU.emitir(orden(c, clave), tesoreria)))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo(codigo);
        assertThat(ordenesDe(c.entregaId())).as("ninguna orden nace").isZero();
    }

    @Test
    @DisplayName(
            "Dada una entrega autorizada cuyo período aportes informa recaudado completo · Cuando Tesorería emite la orden · Entonces CU-28 le pregunta el recaudo a aportes justo antes · Y la orden nace por el pozo")
    void recaudoCompletoEmite() {
        Caso c = caso(true, true);
        int antes = aportesDoble.consultas.get();

        SalidaOrden orden = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "rv-completo"), tesoreria));

        assertThat(orden.esNueva()).isTrue();
        assertThat(aportesDoble.consultas.get()).as("una consulta al dueño").isEqualTo(antes + 1);
        assertThat(dslFixtura
                        .fetchOne("SELECT monto::text FROM entregas.orden_desembolso WHERE id = ?", orden.ordenId())
                        .get(0, String.class))
                .isEqualTo("6000.00");
    }

    @Test
    @DisplayName("Rechaza emitir con un centavo de faltante segun aportes (limite, R20-01, AP-CU28-23)")
    void unCentavoDeFaltanteNoEmite() {
        Caso c = caso(true, true);
        aportesDoble.responde(conConfirmado("5999.99"));
        rechaza(c, "rv-centavo", "AP-CU28-23");
    }

    @Test
    @DisplayName(
            "Dada una entrega autorizada cuyo período aportes informa con sobrante · Cuando Tesorería emite la orden · Entonces la orden nace")
    void sobranteEmite() {
        Caso c = caso(true, true);
        aportesDoble.responde(conConfirmado("6000.01"));

        SalidaOrden orden = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "rv-sobrante"), tesoreria));

        assertThat(orden.esNueva()).isTrue();
    }

    @Test
    @DisplayName(
            "Reintento con la misma clave tras una reversa: devuelve la MISMA orden, sin volver a preguntar ni duplicar (limite, R20-01)")
    void reintentoIdempotenteTrasReversa() {
        Caso c = caso(true, true);
        SalidaOrden primera = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "rv-idem"), tesoreria));
        aportesDoble.responde(conConfirmado("5500.00"));

        SalidaOrden segunda = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "rv-idem"), tesoreria));

        assertThat(segunda.ordenId()).isEqualTo(primera.ordenId());
        assertThat(segunda.esNueva()).isFalse();
        assertThat(ordenesDe(c.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName("Rechaza emitir con aportes caido: no se puede confirmar el recaudo (invalido, R20-01, AP-CU28-24)")
    void aportesCaidoNoEmite() {
        Caso c = caso(true, true);
        aportesDoble.seCae();
        rechaza(c, "rv-caido", "AP-CU28-24");
    }

    @Test
    @DisplayName(
            "Rechaza emitir con el recaudo de OTRO periodo: no confirma el de la entrega (invalido, R20-01, AP-CU28-24)")
    void recaudoDeOtroPeriodoNoEmite() {
        Caso c = caso(true, true);
        Recaudo completo = conConfirmado("6000.00");
        aportesDoble.responde(new Recaudo(
                UUID.randomUUID(),
                completo.grupoId(),
                completo.corteEn(),
                completo.pozo(),
                completo.confirmado(),
                completo.cubiertoMutual()));
        rechaza(c, "rv-ajeno", "AP-CU28-24");
    }

    @Test
    @DisplayName("Rechaza emitir con un recaudo en otra moneda: no confirma el pozo (invalido, R20-01, AP-CU28-23)")
    void recaudoEnOtraMonedaNoEmite() {
        Caso c = caso(true, true);
        Recaudo completo = conConfirmado("6000.00");
        aportesDoble.responde(new Recaudo(
                completo.periodoId(),
                completo.grupoId(),
                completo.corteEn(),
                Dinero.de("6000.00", Moneda.USD),
                Dinero.de("5000.00", Moneda.USD),
                Dinero.de("0.00", Moneda.USD)));
        rechaza(c, "rv-moneda", "AP-CU28-23");
    }
}
