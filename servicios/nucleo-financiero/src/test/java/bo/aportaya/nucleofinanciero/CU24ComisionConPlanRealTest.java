package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ComisionDevueltaEvento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeComisionDevuelta;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Periodo;
import bo.aportaya.plataforma.dominio.Reloj;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** La comision devengada, de punta a punta en el mayor: una vez, con su reversa y sin titulos. Con el plan de cuentas real. */
class CU24ComisionConPlanRealTest extends BaseDeMatrizContable {

    @Test
    @DisplayName(
            "evento duplicado: la comision devengada dos veces asienta una, y devuelta entera deja en cero cada cuenta")
    void idempotenciaYReversa() throws IOException {
        var consumo = consumoCon(configuracionReal());
        var devolucion = new ConsumoDeComisionDevuelta(
                new Datos(dsl), registrar, new AsientoRepositorio(), new CuentaContableRepositorio());
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            sembrarPlan();
            var carga = carga(comision("tarifas.comision_devengada", "4.1.01"));
            UUID devengo =
                    UUID.fromString(carga.path("asiento").path("origenId").asText());
            var evento = new EventoRecibido(UUID.randomUUID(), "tarifas.comision_devengada", UUID.randomUUID(), carga);

            var primera = consumo.procesar(evento);
            assertThat(consumo.procesar(evento).resultado()).isEqualTo(ConsumoDeAsientos.Resultado.DUPLICADO);
            assertThat(asientosDe(devengo)).isEqualTo(1);

            var devuelta = new ComisionDevueltaEvento(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    devengo,
                    new BigDecimal("11.30"),
                    Optional.of(Moneda.BOB),
                    true);
            var reversa = devolucion.procesar(devuelta);
            assertThat(devolucion.procesar(devuelta).resultado())
                    .isEqualTo(ConsumoDeComisionDevuelta.Resultado.DUPLICADO);
            assertThat(asientosDe(devengo)).isEqualTo(2);
            assertThat(dsl.fetchCount(DSL.table(
                            """
                            (SELECT m.cuenta_id FROM nucleo_financiero.movimiento_contable m
                               JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                              WHERE a.origen_id = ? GROUP BY m.cuenta_id HAVING sum(m.debe) <> sum(m.haber)) x
                            """,
                            devengo)))
                    .isZero();
            System.out.println(
                    "MATRIZ | devengo | " + lineas(primera.asientoId().orElseThrow()));
            System.out.println(
                    "MATRIZ | reversa | " + lineas(reversa.asientoId().orElseThrow()));
        });
    }

    @ParameterizedTest(name = "devuelta en {0}: el tablero suma {1}")
    @CsvSource({"11.30, 0.00", "5.65+5.65, 0.00", "5.65, 5.00"})
    @DisplayName("cuadre: la comision devuelta sale del tablero, se devuelva de una vez o en partes")
    void elTableroRestaLoDevuelto(String partes, String esperado) throws IOException {
        var consumo = consumoCon(configuracionReal());
        var devolucion = new ConsumoDeComisionDevuelta(
                new Datos(dsl), registrar, new AsientoRepositorio(), new CuentaContableRepositorio());
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            sembrarPlan();
            BigDecimal antes = comisionesDeHoy();
            long casosAntes = casosDeHoy();
            var carga = carga(comision("tarifas.comision_devengada", "4.1.01"));
            UUID devengo =
                    UUID.fromString(carga.path("asiento").path("origenId").asText());
            consumo.procesar(
                    new EventoRecibido(UUID.randomUUID(), "tarifas.comision_devengada", UUID.randomUUID(), carga));
            for (String parte : partes.split("\\+")) {
                devolucion.procesar(devuelta(devengo, parte));
            }
            assertThat(comisionesDeHoy().subtract(antes)).isEqualByComparingTo(esperado);
            assertThat(casosDeHoy() - casosAntes).isEqualTo(1);
        });
    }

    private static long casosDeHoy() {
        var hoy = Reloj.delSistema().hoy();
        return new IndicadoresDelMayorRepositorio()
                .ingresosPorComision(dsl, new Periodo(hoy, hoy), Moneda.BOB)
                .casos();
    }

    private static BigDecimal comisionesDeHoy() {
        var hoy = Reloj.delSistema().hoy();
        return new IndicadoresDelMayorRepositorio()
                .ingresosPorComision(dsl, new Periodo(hoy, hoy), Moneda.BOB)
                .total()
                .monto();
    }

    private static ComisionDevueltaEvento devuelta(UUID devengo, String monto) {
        return new ComisionDevueltaEvento(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                devengo,
                new BigDecimal(monto),
                Optional.of(Moneda.BOB),
                monto.equals("11.30"));
    }

    @Test
    @DisplayName(
            "evento duplicado: el mismo devengo republicado con otro id de evento no asienta dos veces, ni despues de devolverlo")
    void republicado() throws IOException {
        var consumo = consumoCon(configuracionReal());
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            sembrarPlan();
            var carga = carga(comision("tarifas.comision_devengada", "4.1.01"));
            UUID devengo =
                    UUID.fromString(carga.path("asiento").path("origenId").asText());
            for (int i = 0; i < 2; i++) {
                consumo.procesar(
                        new EventoRecibido(UUID.randomUUID(), "tarifas.comision_devengada", UUID.randomUUID(), carga));
            }
            assertThat(asientosDe(devengo)).isEqualTo(1);
        });
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"4", "1.2", "9.9.99"})
    @DisplayName("rechaza: un titulo que no es la madre de la cuenta mapeada se rechaza: no se corrige en silencio")
    void tituloAjeno(String codigo) throws IOException {
        rechaza(consumoCon(configuracionReal()), codigo);
    }

    @Test
    @DisplayName("rechaza: un titulo sin mapeo se rechaza con AP-CU24-02, sin asiento ni marca de consumido")
    void tituloSinMapeo() {
        rechaza(consumoCon((logica, moneda) -> Optional.empty()), "4.1");
    }

    private static void rechaza(ConsumoDeAsientos consumo, String cuentaDeIngreso) {
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            sembrarPlan();
            var carga = carga(comision("tarifas.comision_devengada", cuentaDeIngreso));
            var id = UUID.randomUUID();
            assertThatThrownBy(() -> consumo.procesar(
                            new EventoRecibido(id, "tarifas.comision_devengada", UUID.randomUUID(), carga)))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU24-02"));
            assertThat(asientosDe(UUID.fromString(
                            carga.path("asiento").path("origenId").asText())))
                    .isZero();
            assertThat(dsl.fetchCount(
                            DSL.table("nucleo_financiero.evento_consumido"), DSL.condition("id_evento = ?", id)))
                    .isZero();
        });
    }
}
