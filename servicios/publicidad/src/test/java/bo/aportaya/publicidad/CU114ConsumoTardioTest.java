package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes;
import bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes.Pendiente;
import bo.aportaya.publicidad.trabajos.ControlDiarioDeLiquidaciones;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-114 · el consumo que llega despues de liquidar un mes se cobra igual, sin tocar la factura (condicion 104). */
class CU114ConsumoTardioTest extends EscenarioDeLiquidacion {

    @Test
    @DisplayName(
            "Dado un mes ya liquidado que recibe consumo después · Cuando se liquida el mes siguiente · Entonces la factura nueva lo cobra en una línea con su mes y la anterior queda igual")
    void vaEnLaSiguiente() {
        consumir(ENERO, "100", "BOB");
        var enero = liquidar(ENERO);
        assertThat(pendientes()).isEmpty();
        consumir(ENERO, "100", "BOB");
        consumir(FEBRERO, "30", "BOB");
        assertThat(pendientes())
                .extracting(
                        p -> p.mes() + " " + p.pendiente().stripTrailingZeros().toPlainString() + " " + p.liquidado())
                .containsExactly("2026-01 100 true", "2026-02 30 false");
        var antes = comoServicio(() -> liquidacionCU.consumoDelPeriodo(cuentaId, FEBRERO.toString(), operaciones));
        assertThat(antes.total()).isEqualByComparingTo("30.00");
        assertThat(antes.aFacturar()).as("lo que se muestra es lo que se cobra").isEqualByComparingTo("130.00");

        var febrero = liquidar(FEBRERO);

        assertThat(febrero.montoTotal()).isEqualByComparingTo("130.00");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM publicidad.linea_factura_publicidad
                         WHERE factura_publicidad_id = ? AND campana_publicitaria_id = ?
                           AND (periodo_consumo, monto) IN (('2026-01', 100.00), ('2026-02', 30.00))
                        """,
                        febrero.facturaPublicidadId(),
                        enAire.campanaId()))
                .isEqualTo(2);
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.factura_publicidad WHERE id = ? AND monto_total = 100.00",
                        enero.facturaPublicidadId()))
                .isEqualTo(1);
        assertThat(pendientes()).isEmpty();
    }

    @Test
    @DisplayName("cuadre · sin consumo propio, el mes siguiente se factura solo con lo que quedo afuera, una sola vez")
    void soloAtraso() {
        consumir(ENERO, "100", "BOB");
        liquidar(ENERO);
        consumir(ENERO, "0.75", "BOB");
        assertThat(liquidar(FEBRERO).montoTotal()).isEqualByComparingTo("0.75");
        assertThatThrownBy(() -> liquidar(MARZO)).hasMessageContaining("no se factura cero");

        // Febrero no tuvo linea propia y ya esta liquidado: lo que le llegue despues tampoco se pierde.
        consumir(FEBRERO, "2", "BOB");
        assertThat(liquidar(MARZO).montoTotal()).isEqualByComparingTo("2.00");
    }

    @Test
    @DisplayName(
            "Dada una factura_publicidad sin líneas y más consumo que su total · Cuando se consultan las liquidaciones pendientes · Entonces aparece ese mes con la diferencia y la factura siguiente la cobra")
    void facturaDeAntesIncompleta() {
        consumir(ENERO, "100", "BOB");
        facturaDeAntes(ENERO, "100.00");
        consumir(ENERO, "100", "BOB");
        assertThat(pendientes()).singleElement().satisfies(p -> {
            assertThat(p.facturado()).isEqualByComparingTo("100");
            assertThat(p.pendiente()).isEqualByComparingTo("100");
            assertThat(p.liquidado()).isTrue();
        });
        assertThat(liquidar(FEBRERO).montoTotal()).isEqualByComparingTo("100.00");
        // Lo atrasado ya se cobro: los meses que siguen cobran solo lo suyo.
        consumir(MARZO, "5", "BOB");
        assertThat(liquidar(MARZO).montoTotal()).isEqualByComparingTo("5.00");
        YearMonth abril = MARZO.plusMonths(1);
        consumir(abril, "7", "BOB");
        assertThat(liquidar(abril).montoTotal()).isEqualByComparingTo("7.00");
        assertThat(pendientes()).isEmpty();
    }

    @Test
    @DisplayName("cuadre · un consumo viejo en otra moneda no traba los meses siguientes ni se suma")
    void otraMonedaVieja() {
        consumir(ENERO, "100", "BOB");
        liquidar(ENERO);
        consumir(ENERO, "3", "USD");
        consumir(FEBRERO, "10", "BOB");
        assertThat(liquidar(FEBRERO).montoTotal()).isEqualByComparingTo("10.00");
    }

    @Test
    @DisplayName("rechaza · R-PUB-51 · una linea no cobra un mes posterior al de su factura")
    void lineaDeUnMesPosterior() {
        consumir(ENERO, "100", "BOB");
        var enero = liquidar(ENERO);
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO publicidad.linea_factura_publicidad
                            (factura_publicidad_id, campana_publicitaria_id, periodo_consumo, consumo, monto, moneda)
                        VALUES (?, ?, '2026-02', 0, 0, 'BOB')
                        """,
                        enero.facturaPublicidadId(),
                        enAire.campanaId()))
                .contains("R-PUB-51");
    }

    @Test
    @DisplayName("rechaza · R-PUB-52 · la cuenta por cobrar es por el importe y la moneda de su factura")
    void cuentaQueNoCoincide() {
        consumir(ENERO, "100", "BOB");
        UUID factura = liquidar(ENERO).facturaPublicidadId();
        String cuenta =
                """
                INSERT INTO erp.cuenta_por_cobrar
                    (origen_tipo, origen_id, monto, moneda, monto_cobrado, fecha_vencimiento, estado,
                     abierta_por)
                VALUES ('FACTURA_PUBLICIDAD', ?, ?::numeric, ?, 0, current_date + 30, 'PENDIENTE', gen_random_uuid())
                """;
        assertThat(rechazaLaBase(cuenta, factura, "99.99", "BOB")).contains("R-PUB-52");
        assertThat(rechazaLaBase(cuenta, factura, "100.00", "USD")).contains("R-PUB-52");
        assertThat(rechazaLaBase(cuenta, UUID.randomUUID(), "100.00", "BOB")).contains("R-PUB-52");
        assertThat(rechazaLaBase(cuenta, factura, "100.00", "BOB")).isEmpty();
    }

    @Test
    @DisplayName("rechaza · un cursor a medias")
    void cursorAMedias() {
        assertThatThrownBy(() -> consulta.pendientes(5, Optional.of("2026-01"), Optional.empty(), operaciones))
                .hasMessageContaining("a medias");
    }

    @Test
    @DisplayName("cuadre · el control diario avisa por lo que no cierra y calla cuando cierra")
    void controlDiario() {
        consumir(ENERO, "100", "BOB");
        liquidar(ENERO);
        dslFixtura.execute(
                "UPDATE publicidad.campana_publicitaria SET presupuesto_consumido = 100 WHERE id = ?",
                enAire.campanaId());
        var sano = controlar();
        assertThat(cuentasDe(sano.consumoPosterior())).doesNotContain(cuentaId);
        assertThat(sano.campanasDescuadradas()).doesNotContain(enAire.campanaId());

        dslFixtura.execute(
                "UPDATE publicidad.campana_publicitaria SET presupuesto_consumido = 99.9999 WHERE id = ?",
                enAire.campanaId());
        assertThat(controlar().campanasDescuadradas())
                .as("una diezmilesima ya no cierra")
                .contains(enAire.campanaId());
        dslFixtura.execute(
                "UPDATE publicidad.campana_publicitaria SET presupuesto_total = 60, presupuesto_consumido = 60 WHERE id = ?",
                enAire.campanaId());
        assertThat(controlar().campanasDescuadradas())
                .as("quien ya habia pasado su presupuesto quedo en el tope")
                .doesNotContain(enAire.campanaId());
        dslFixtura.execute(
                "UPDATE publicidad.campana_publicitaria SET presupuesto_total = 5000, presupuesto_consumido = 100 WHERE id = ?",
                enAire.campanaId());

        consumir(ENERO, "40", "BOB");
        consumir(FEBRERO, "1", "USD");
        consumir(FEBRERO, "5", "BOB");
        facturaDeAntes(MARZO, "9.00");
        var roto = controlar();
        assertThat(cuentasDe(roto.consumoPosterior())).contains(cuentaId);
        assertThat(cuentasDe(roto.sinLiquidar())).contains(cuentaId);
        assertThat(cuentasDe(roto.facturadoDeMas())).contains(cuentaId);
        assertThat(roto.campanasDescuadradas()).contains(enAire.campanaId());
        assertThat(roto.campanasEnOtraMoneda()).contains(enAire.campanaId());

        var metricas = new SimpleMeterRegistry();
        comoServicio(() -> {
            new ControlDiarioDeLiquidaciones(consulta, metricas, 24).correr();
            return null;
        });
        for (String hallazgo : List.of(
                "sin_liquidar", "consumo_posterior", "facturado_de_mas", "campana_descuadrada", "otra_moneda")) {
            assertThat(metricas.get("aportaya.publicidad.liquidacion.control")
                            .tag("hallazgo", hallazgo)
                            .counter()
                            .count())
                    .as(hallazgo)
                    .isPositive();
        }
    }

    private ConsultarLiquidacionesPendientes.Control controlar() {
        return comoServicio(() -> consulta.controlar(operaciones));
    }

    private static List<UUID> cuentasDe(List<Pendiente> filas) {
        return filas.stream().map(Pendiente::cuentaId).toList();
    }
}
