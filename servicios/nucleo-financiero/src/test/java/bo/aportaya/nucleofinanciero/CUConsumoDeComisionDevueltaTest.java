package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ComisionDevueltaEvento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeComisionDevuelta;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeComisionDevuelta.Resultado;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.jooq.Record;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regla 91.6.4 · el contra-asiento de {@code tarifas.comision_devuelta}, contra PostgreSQL real.
 *
 * <p>El devengo entra al mayor por el camino REAL ({@link ConsumoDeAsientos} con {@code tarifas.comision_devengada}). El
 * productor de los dos eventos (tarifas) es un doble de CONTRATO: las cargas tienen la forma exacta de {@code
 * AsientoDeComision.comoCarga} y de {@code CU33DevolverComision.autorizar} (regla 65). Importes, cuentas e ids
 * sinteticos. Las lineas {@code EVIDENCIA} son la evidencia 91.6 del reporte.
 */
class CUConsumoDeComisionDevueltaTest extends BaseDeEventosDeAsientos {

    private static ConsumoDeComisionDevuelta devolucion;
    private static String cxc;
    private static String ingreso;
    private static String impuesto;

    @BeforeAll
    static void armar() {
        String s = UUID.randomUUID().toString().substring(0, 6);
        cxc = "L.DCX.BOB." + s;
        ingreso = "L.DIN.BOB." + s;
        impuesto = "L.DIM.BOB." + s;
        fixtura.cuentaDeMovimiento(cxc, "ACTIVO", "DEUDORA", "BOB");
        fixtura.cuentaDeMovimiento(ingreso, "INGRESO", "ACREEDORA", "BOB");
        fixtura.cuentaDeMovimiento(impuesto, "PASIVO", "ACREEDORA", "BOB");
        MAPEO.put("COMISIONES_POR_COBRAR.BOB", cxc);
        MAPEO.put("INGRESO_COMISIONES.BOB", ingreso);
        MAPEO.put("IMPUESTO_POR_PAGAR.BOB", impuesto);
        devolucion = new ConsumoDeComisionDevuelta(
                new Datos(dsl), registrar, new AsientoRepositorio(), new CuentaContableRepositorio());
    }

    // ---------------------------------------------------------------- armado

    /** El devengo, por el camino real: {@code tarifas.comision_devengada} con la carga de AsientoDeComision. */
    private UUID devengoAsentado(String total, String imp) {
        UUID devengo = UUID.randomUUID();
        var asiento = JSON.createObjectNode().put("origenTipo", "COMISION").put("origenId", devengo.toString());
        var ps = asiento.putArray("partidas");
        ps.addObject()
                .put("cuenta", "COMISIONES_POR_COBRAR")
                .put("debe", total)
                .put("haber", "0.00")
                .put("moneda", "BOB");
        BigDecimal neto = new BigDecimal(total).subtract(new BigDecimal(imp));
        if (neto.signum() > 0) {
            ps.addObject()
                    .put("cuenta", "INGRESO_COMISIONES")
                    .put("debe", "0.00")
                    .put("haber", neto.toPlainString())
                    .put("moneda", "BOB");
        }
        if (new BigDecimal(imp).signum() > 0) {
            ps.addObject()
                    .put("cuenta", "IMPUESTO_POR_PAGAR")
                    .put("debe", "0.00")
                    .put("haber", imp)
                    .put("moneda", "BOB");
        }
        JsonNode carga = JSON.createObjectNode().put("moneda", "BOB").set("asiento", asiento);
        var r = procesar(evento(UUID.randomUUID(), "tarifas.comision_devengada", carga));
        assertThat(r.resultado()).isEqualTo(ConsumoDeAsientos.Resultado.REGISTRADO);
        return devengo;
    }

    /** La carga de CU33DevolverComision.autorizar: devengoId, monto, moneda, motivo, total (clave = devolucion). */
    private static ComisionDevueltaEvento devuelta(UUID devengo, String monto, boolean total) {
        return new ComisionDevueltaEvento(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                devengo,
                new BigDecimal(monto),
                Optional.of(Moneda.BOB),
                total);
    }

    private ConsumoDeComisionDevuelta.Salida devolver(ComisionDevueltaEvento e) {
        return transaccion.execute(t -> devolucion.procesar(e));
    }

    /** Saldo (debe - haber) del devengo en una cuenta, sumando TODOS sus asientos: el original y sus correcciones. */
    private BigDecimal saldo(UUID devengo, String codigo) {
        return (BigDecimal) dsl.fetchValue(
                """
                SELECT COALESCE(SUM(m.debe - m.haber), 0)
                  FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                 WHERE a.origen_tipo = 'COMISION' AND a.origen_id = ? AND c.codigo = ?
                """,
                devengo,
                codigo);
    }

    private List<Record> lineas(UUID asiento) {
        return new ArrayList<>(dsl.fetch(
                """
                SELECT c.codigo, m.debe, m.haber, m.moneda
                  FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                 WHERE m.asiento_id = ? ORDER BY c.codigo
                """,
                asiento));
    }

    /** Suma del debe ({@code debe = true}) o del haber de un asiento: la columna sale de una lista cerrada, sin concatenar. */
    private BigDecimal suma(UUID asiento, String columna) {
        boolean debe =
                switch (columna) {
                    case "debe" -> true;
                    case "haber" -> false;
                    default -> throw new IllegalArgumentException("columna no admitida: " + columna);
                };
        return (BigDecimal) dsl.fetchValue(
                """
                SELECT SUM(CASE WHEN ? THEN debe ELSE haber END)
                  FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?
                """,
                debe,
                asiento);
    }

    private void evidencia(String caso, UUID asiento) {
        for (Record l : lineas(asiento)) {
            String rol =
                    l.get(0).equals(cxc) ? "1.2.01 CxC" : l.get(0).equals(ingreso) ? "4.1 ingreso" : "2.2.01 impuesto";
            System.out.printf("EVIDENCIA %s · %s debe=%s haber=%s %s%n", caso, rol, l.get(1), l.get(2), l.get(3));
        }
        System.out.printf(
                "EVIDENCIA %s · SUMA debe=%s haber=%s%n", caso, suma(asiento, "debe"), suma(asiento, "haber"));
    }

    // ---------------------------------------------------------------- correcto

    @Test
    @DisplayName(
            "correcto + duplicado: devolver TODO (11.30, impuesto 1.30) dos veces deja UNA reversa enlazada y el devengo en cero")
    void devolucionTotalUnaVez() {
        UUID devengo = devengoAsentado("11.30", "1.30");
        var e = devuelta(devengo, "11.30", true);

        var primera = devolver(e);
        var segunda = devolver(e);

        assertThat(primera.resultado()).isEqualTo(Resultado.REVERSADO);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(segunda.asientoId()).isEmpty();
        assertThat(asientos(devengo)).isEqualTo(2); // el devengo + UNA reversa
        assertThat(marcas(e.eventoId())).isEqualTo(1);
        UUID reversa = primera.asientoId().orElseThrow();
        assertThat(dsl.fetchValue(
                        """
                        SELECT o.origen_id FROM nucleo_financiero.asiento_contable r
                          JOIN nucleo_financiero.asiento_contable o ON o.id = r.asiento_reversa_id
                         WHERE r.id = ?
                        """,
                        reversa))
                .isEqualTo(devengo);
        assertThat(suma(reversa, "debe")).isEqualByComparingTo("11.30").isEqualByComparingTo(suma(reversa, "haber"));
        for (String c : List.of(cxc, ingreso, impuesto)) {
            assertThat(saldo(devengo, c)).isEqualByComparingTo("0.00");
        }
        evidencia("reversa-total", reversa);
        System.out.printf(
                "EVIDENCIA idempotencia · 1ra=%s 2da=%s asientos_del_devengo=%d marcas=%d%n",
                primera.resultado(), segunda.resultado(), asientos(devengo), marcas(e.eventoId()));
    }

    @Test
    @DisplayName(
            "correcto: devolver 5.00 de 11.30 asienta D ingreso 4.42 + D impuesto 0.58 / H por cobrar 5.00 (proporcional)")
    void devolucionParcial() {
        UUID devengo = devengoAsentado("11.30", "1.30");

        var r = devolver(devuelta(devengo, "5.00", false));

        assertThat(r.resultado()).isEqualTo(Resultado.REGISTRADO);
        UUID a = r.asientoId().orElseThrow();
        assertThat(suma(a, "debe")).isEqualByComparingTo("5.00").isEqualByComparingTo(suma(a, "haber"));
        assertThat(saldo(devengo, cxc)).isEqualByComparingTo("6.30");
        assertThat(saldo(devengo, ingreso)).isEqualByComparingTo("-5.58"); // 10.00 - 4.42, acreedora
        assertThat(saldo(devengo, impuesto)).isEqualByComparingTo("-0.72"); // 1.30 - 0.58
        assertThat(dsl.fetchValue("SELECT asiento_reversa_id FROM nucleo_financiero.asiento_contable WHERE id = ?", a))
                .isNull();
        evidencia("parcial-5.00", a);
    }

    // ---------------------------------------------------------------- limite

    @Test
    @DisplayName(
            "limite: tres devoluciones (3.33 + 3.33 + 4.64) dejan el devengo en CERO en cada cuenta: la ultima toma el remanente")
    void variasParcialesCuadranACero() {
        UUID devengo = devengoAsentado("11.30", "1.30");

        devolver(devuelta(devengo, "3.33", false));
        devolver(devuelta(devengo, "3.33", false));
        var ultima = devolver(devuelta(devengo, "4.64", true));

        assertThat(ultima.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(asientos(devengo)).isEqualTo(4);
        for (String c : List.of(cxc, ingreso, impuesto)) {
            assertThat(saldo(devengo, c)).as(c).isEqualByComparingTo("0.00");
        }
        evidencia("ultima-de-tres-4.64", ultima.asientoId().orElseThrow());
        System.out.printf(
                "EVIDENCIA cuadre · tras 3 devoluciones: saldo CxC=%s ingreso=%s impuesto=%s%n",
                saldo(devengo, cxc), saldo(devengo, ingreso), saldo(devengo, impuesto));
    }

    @Test
    @DisplayName(
            "limite: fuera de orden — llega primero la 'total' (6.30) y despues la previa (5.00): igual queda en cero")
    void fueraDeOrden() {
        UUID devengo = devengoAsentado("11.30", "1.30");

        var total = devolver(devuelta(devengo, "6.30", true));
        var previa = devolver(devuelta(devengo, "5.00", false));

        assertThat(total.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(previa.resultado()).isEqualTo(Resultado.REGISTRADO);
        for (String c : List.of(cxc, ingreso, impuesto)) {
            assertThat(saldo(devengo, c)).as(c).isEqualByComparingTo("0.00");
        }
    }

    @Test
    @DisplayName(
            "limite: residuo de redondeo — devengo 0.60 (impuesto 0.10), devolver 0.03: HALF_EVEN da 0.00 + 0.02, el centavo va al ingreso")
    void residuoDeRedondeo() {
        UUID devengo = devengoAsentado("0.60", "0.10");

        var r = devolver(devuelta(devengo, "0.03", false));

        UUID a = r.asientoId().orElseThrow();
        assertThat(suma(a, "debe")).isEqualByComparingTo("0.03").isEqualByComparingTo(suma(a, "haber"));
        assertThat(lineas(a)).extracting(l -> l.get(0)).containsExactlyInAnyOrder(cxc, ingreso); // sin linea de 0.00
        assertThat(saldo(devengo, ingreso)).isEqualByComparingTo("-0.47");
        assertThat(saldo(devengo, impuesto)).isEqualByComparingTo("-0.10");
        evidencia("residuo-0.03", a);
    }

    @Test
    @DisplayName("limite: devengo sin impuesto (dos lineas) y devolucion de un centavo")
    void sinImpuestoUnCentavo() {
        UUID devengo = devengoAsentado("10.00", "0.00");

        var r = devolver(devuelta(devengo, "0.01", false));

        UUID a = r.asientoId().orElseThrow();
        assertThat(lineas(a)).hasSize(2);
        assertThat(saldo(devengo, cxc)).isEqualByComparingTo("9.99");
    }

    @Test
    @DisplayName(
            "limite (concurrencia): devengo 0.10 (impuesto 0.01) devuelto en dos mitades de 0.05 EN PARALELO queda en cero:"
                    + " sin serializar, las dos calculan 0.00 de impuesto y quedaria un centavo sin devolver")
    void dosDevolucionesEnParalelo() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            UUID devengo = devengoAsentado("0.10", "0.01");
            var largada = new CountDownLatch(1);
            var a = CompletableFuture.supplyAsync(() -> {
                esperar(largada);
                return devolver(devuelta(devengo, "0.05", false));
            });
            var b = CompletableFuture.supplyAsync(() -> {
                esperar(largada);
                return devolver(devuelta(devengo, "0.05", true));
            });
            largada.countDown();

            assertThat(a.get(20, TimeUnit.SECONDS).resultado()).isEqualTo(Resultado.REGISTRADO);
            assertThat(b.get(20, TimeUnit.SECONDS).resultado()).isEqualTo(Resultado.REGISTRADO);
            for (String c : List.of(cxc, ingreso, impuesto)) {
                assertThat(saldo(devengo, c)).as(c + " vuelta " + vuelta).isEqualByComparingTo("0.00");
            }
        }
    }

    private static void esperar(CountDownLatch l) {
        try {
            l.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    // ---------------------------------------------------------------- invalido

    @Test
    @DisplayName(
            "invalido: el devengo todavia no esta en el mayor -> AP-CU24-06, sin asiento y SIN marca (se reintenta)")
    void sinDevengo() {
        var e = devuelta(UUID.randomUUID(), "5.00", false);

        assertThatThrownBy(() -> devolver(e)).isInstanceOf(ErrorDeNegocio.class).satisfies(x -> assertThat(codigo(x))
                .isEqualTo("AP-CU24-06"));
        assertThat(asientos(e.devengoId())).isZero();
        assertThat(marcas(e.eventoId())).isZero();
    }

    @Test
    @DisplayName("invalido: devolver mas de lo que queda (12.00 de 11.30, o algo tras la reversa total) -> AP-CU24-05")
    void excede() {
        UUID devengo = devengoAsentado("11.30", "1.30");
        var demas = devuelta(devengo, "12.00", false);
        assertThatThrownBy(() -> devolver(demas))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-05"));
        assertThat(marcas(demas.eventoId())).isZero();

        devolver(devuelta(devengo, "11.30", true));
        var trasLaReversa = devuelta(devengo, "0.01", false);
        assertThatThrownBy(() -> devolver(trasLaReversa))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-05"));
        assertThat(asientos(devengo)).isEqualTo(2);
        assertThat(marcas(trasLaReversa.eventoId())).isZero();
    }

    @Test
    @DisplayName("invalido: moneda distinta de la del devengo, monto cero, negativo o con tres decimales -> AP-CU24-07")
    void ilegibles() {
        UUID devengo = devengoAsentado("11.30", "1.30");
        var otraMoneda = new ComisionDevueltaEvento(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                devengo,
                new BigDecimal("1.00"),
                Optional.of(Moneda.USD),
                false);
        for (var e : List.of(
                otraMoneda,
                devuelta(devengo, "0.00", false),
                devuelta(devengo, "-1.00", false),
                devuelta(devengo, "1.005", false))) {
            assertThatThrownBy(() -> devolver(e))
                    .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-07"));
            assertThat(marcas(e.eventoId())).isZero();
        }
        assertThat(asientos(devengo)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: un evento anterior al campo moneda usa la del devengo")
    void sinMonedaEnElEvento() {
        UUID devengo = devengoAsentado("11.30", "1.30");
        var viejo = new ComisionDevueltaEvento(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                devengo,
                new BigDecimal("1.00"),
                Optional.empty(),
                false);

        var r = devolver(viejo);

        assertThat(r.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(lineas(r.asientoId().orElseThrow()))
                .allSatisfy(l -> assertThat(l.get(3)).isEqualTo("BOB"));
    }
}
