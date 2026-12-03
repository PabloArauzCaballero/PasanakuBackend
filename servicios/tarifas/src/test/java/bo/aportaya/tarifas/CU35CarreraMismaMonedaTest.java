package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion.EntradaLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion.SalidaLiquidacion;
import bo.aportaya.tarifas.infraestructura.LiquidacionRepositorio;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jooq.DSLContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-35 · bajas de REV-7 (sexta pasada) sobre P-27, contra la base real.
 *
 * <p>R7-33: dos cierres concurrentes del mismo (mes, moneda) leían los dos «no existe» y el segundo moría en el
 * índice único con un 409 AP-BD-01 que el contrato no declara. Ahora el segundo recibe la liquidación del primero,
 * como un reintento (AP-CU35-04). La carrera se fuerza con una barrera en la lectura (ataque de REV-7,
 * {@code CU35Rev7SextaTest}). R7-34: el agregado del descuadre distingue la moneda. R7-32: la base rechaza un cargo
 * cobrado en otra moneda que la de su devengo (R-TAR-20).
 *
 * <p>Periodos propios ({@code 2241-nn}): los devengos son append-only y no se limpian entre pruebas. Datos sintéticos.
 */
class CU35CarreraMismaMonedaTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private UUID devengo(String periodo, String moneda) {
        UUID tarifario = fixtura.tarifarioVigente("TAR-" + corto(), moneda);
        UUID hecho = fixtura.hechoGenerador("ENTREGA-" + corto());
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        UUID concepto = fixtura.conceptoPorcentual(
                tarifario,
                hecho,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                null,
                null,
                false,
                false);
        fixtura.activar(tarifario);
        return facturacion.devengoCobrado(concepto, tarifario, fixtura.usuario(), "18.00", periodo, moneda);
    }

    /** Ambos hilos leen «no existe» antes de que cualquiera inserte. */
    static class RepoConBarrera extends LiquidacionRepositorio {
        final CyclicBarrier barrera = new CyclicBarrier(2);

        @Override
        public Optional<Liquidacion> delPeriodo(DSLContext dsl, String periodo, String moneda) {
            var r = super.delPeriodo(dsl, periodo, moneda);
            // Solo la lectura que no encuentra nada espera: la relectura del perdedor (R7-33) ya ve la del ganador.
            if (r.isEmpty()) {
                try {
                    barrera.await(20, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
            return r;
        }
    }

    private List<Object> carrera(String periodo, String monedaA, String monedaB, String saldo) throws Exception {
        ContextoSesion ctx = contextoDe(fixtura.usuario());
        var repo = new RepoConBarrera();
        var cierre = new CU35CerrarLiquidacion(new Datos(dsl), repo, new Outbox("tarifas"), Reloj.delSistema());
        var hilos = Executors.newFixedThreadPool(2);
        List<Object> res = new ArrayList<>();
        try {
            List<Future<SalidaLiquidacion>> fs = new ArrayList<>();
            for (String m : List.of(monedaA, monedaB)) {
                fs.add(hilos.submit(() -> transaccion.execute(
                        t -> cierre.cerrar(new EntradaLiquidacion(periodo, 0, 0, new BigDecimal(saldo), m), ctx))));
            }
            for (var f : fs) {
                try {
                    res.add(f.get(60, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    res.add(raizDe(e.getCause()));
                }
            }
        } finally {
            hilos.shutdownNow();
        }
        return res;
    }

    private int cerradas(String periodo) {
        return contar(
                "SELECT count(*)::int FROM tarifas.evento_dominio WHERE tipo = 'tarifas.liquidacion_cerrada' AND payload->>'periodo' = ?",
                periodo);
    }

    @Test
    @DisplayName(
            "R7-33 · Dado un mes en BOB · Cuando dos cierres de (mes, BOB) leen «no existe» a la vez · Entonces una fila, un evento, y el segundo recibe la misma liquidación con yaExistia, sin error")
    void mismaMonedaEnCarrera() throws Exception {
        String periodo = "2241-01";
        devengo(periodo, "BOB");

        var res = carrera(periodo, "BOB", "BOB", "18.00");

        System.out.println("R7-33 misma moneda en carrera: " + res);
        assertThat(res).allSatisfy(r -> assertThat(r).isInstanceOf(SalidaLiquidacion.class));
        var a = (SalidaLiquidacion) res.get(0);
        var b = (SalidaLiquidacion) res.get(1);
        assertThat(a.liquidacionId()).isEqualTo(b.liquidacionId());
        assertThat(List.of(a.yaExistia(), b.yaExistia())).containsExactlyInAnyOrder(false, true);
        assertThat(a.moneda()).isEqualTo("BOB");
        assertThat(b.totalCobrado()).isEqualByComparingTo(a.totalCobrado());
        assertThat(contar("SELECT count(*)::int FROM tarifas.liquidacion_ingresos WHERE periodo = ?", periodo))
                .isEqualTo(1);
        assertThat(cerradas(periodo)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "R7-33 límite · Dado un mes con BOB y USD · Cuando se cierran las dos monedas a la vez · Entonces dos liquidaciones distintas, ninguna adopta la otra")
    void dosMonedasEnCarrera() throws Exception {
        String periodo = "2241-02";
        devengo(periodo, "BOB");
        devengo(periodo, "USD");

        var res = carrera(periodo, "BOB", "USD", "18.00");

        assertThat(res).allSatisfy(r -> assertThat(r).isInstanceOf(SalidaLiquidacion.class));
        var a = (SalidaLiquidacion) res.get(0);
        var b = (SalidaLiquidacion) res.get(1);
        assertThat(a.liquidacionId()).isNotEqualTo(b.liquidacionId());
        assertThat(List.of(a.moneda(), b.moneda())).containsExactly("BOB", "USD");
        assertThat(List.of(a.yaExistia(), b.yaExistia())).containsOnly(false);
        assertThat(cerradas(periodo)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "R7-33 inválido · Dado un mes ya cerrado sin movimientos (moneda NULL) · Cuando se cierra en BOB · Entonces se devuelve el mes cerrado, sin otra fila")
    void mesVacioCubreLaMoneda() {
        String periodo = "2241-03";
        ContextoSesion ctx = contextoDe(fixtura.usuario());
        var vacio = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, BigDecimal.ZERO), ctx));
        assertThat(vacio.moneda()).isNull();

        var otra = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, BigDecimal.ZERO, "BOB"), ctx));

        assertThat(otra.liquidacionId()).isEqualTo(vacio.liquidacionId());
        assertThat(otra.yaExistia()).isTrue();
        assertThat(contar("SELECT count(*)::int FROM tarifas.liquidacion_ingresos WHERE periodo = ?", periodo))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("R7-34 · el agregado del descuadre distingue BOB de USD del mismo mes; sin moneda, el del periodo")
    void agregadoDelDescuadrePorMoneda() {
        UUID bob = CU35CerrarLiquidacion.agregadoDelDescuadre("2241-04", "BOB");
        UUID usd = CU35CerrarLiquidacion.agregadoDelDescuadre("2241-04", "USD");
        UUID sinMoneda = CU35CerrarLiquidacion.agregadoDelDescuadre("2241-04", null);

        assertThat(bob).isNotEqualTo(usd);
        assertThat(bob).isNotEqualTo(sinMoneda);
        assertThat(sinMoneda).isEqualTo(UUID.nameUUIDFromBytes("2241-04".getBytes(StandardCharsets.UTF_8)));
        assertThat(CU35CerrarLiquidacion.agregadoDelDescuadre("2241-04", "BOB")).isEqualTo(bob);
    }

    @Test
    @DisplayName(
            "R7-32 · Dado un devengo en BOB · Cuando se escribe un cargo cobrado en USD sobre él · Entonces la base lo rechaza (R-TAR-20); en BOB entra")
    void cargoEnOtraMonedaQueSuDevengo() {
        String periodo = "2241-05";
        UUID modelo = devengo("2241-09", "BOB");
        UUID d = UUID.randomUUID();
        // Un devengo BOB del periodo sin cargo propio (copia del modelo con otra clave), para colgarle cargos.
        dslFixtura.execute(
                """
                INSERT INTO tarifas.devengo_comision
                    (id, concepto_tarifa_id, tarifario_id, usuario_obligado_id, referencia_tipo, referencia_id,
                     monto_base, monto_comision, monto_descuento, monto_impuesto, monto_total, moneda, estado,
                     fecha_devengo, periodo_contable, clave_idempotencia)
                SELECT ?, concepto_tarifa_id, tarifario_id, usuario_obligado_id, referencia_tipo, gen_random_uuid(),
                       monto_base, monto_comision, monto_descuento, monto_impuesto, monto_total, 'BOB', estado,
                       fecha_devengo, ?, ?
                  FROM tarifas.devengo_comision WHERE id = ?
                """,
                d,
                periodo,
                "r7-32-" + d,
                modelo);
        String cargo =
                """
                INSERT INTO tarifas.cargo_comision
                    (id, devengo_id, forma_cobro, monto_cobrado, moneda, estado, intentos, cobrado_en)
                VALUES (gen_random_uuid(), '%s', 'DEDUCCION_DE_ENTREGA', 7.00, '%s', '%s', 1, now())
                """;

        // Inválido: cobrado en USD sobre un devengo BOB.
        assertThat(rechazaLaBase(cargo.formatted(d, "USD", "COBRADO"))).contains("R-TAR-20");
        // Correcto: en la moneda del devengo entra.
        dslFixtura.execute(cargo.formatted(d, "BOB", "COBRADO"));
        // Límite: cambiarle la moneda después tampoco.
        assertThat(rechazaLaBase("UPDATE tarifas.cargo_comision SET moneda = 'USD' WHERE devengo_id = '" + d + "'"))
                .contains("R-TAR-20");

        // El cobro queda en la liquidación de su moneda y el mes no tiene USD: nada queda afuera de las dos.
        ContextoSesion ctx = contextoDe(fixtura.usuario());
        var bob = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, new BigDecimal("7.00"), "BOB"), ctx));
        assertThat(bob.totalCobrado()).isEqualByComparingTo("7.00");
        assertThat(bob.consolidado().monedas()).containsExactly("BOB");
        assertThatThrownBy(() -> transaccion.execute(t -> liquidacionCU.cerrar(
                        new EntradaLiquidacion(periodo, 0, 0, new BigDecimal("0.00"), "USD"), ctx)))
                .hasMessageContaining("no esta entre las del mes");
    }
}
