package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion.EntradaLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion.SalidaLiquidacion;
import bo.aportaya.tarifas.infraestructura.LiquidacionRepositorio;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.jooq.DSLContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R7-22/R7-25 (EJEC-7b) · CU-35 bajo concurrencia REAL contra PostgreSQL: dos transacciones en dos hilos.
 *
 * <p>El cierre lee el mes con READ COMMITTED: cada sentencia ve su propia foto. Si las monedas, el consolidado y el
 * costo de proveedores salen de sentencias distintas, un costo en otra moneda confirmado ENTRE esas lecturas entra
 * en una suma y no en la otra: la liquidacion quedaba CERRADA en BOB con un costo de proveedores que incluia USD
 * (regla 91.1.2), sin que nadie lo viera.
 *
 * <p>El hilo A cierra el mes; apenas termina la lectura del consolidado se detiene (latch) y el hilo B, en otra
 * conexion, inserta y CONFIRMA un costo de proveedor en USD del mismo periodo. Recien entonces A sigue y confirma.
 * Sin esperas por tiempo: los latches marcan el orden exacto.
 */
class CU35CarreraDeMonedaTest extends BaseDeTarifas {

    private static final long ESPERA_MAXIMA_SEGUNDOS = 30;

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /** Devenga y cobra uno por 18.00 en la moneda dada. */
    private BigDecimal cobrado(String periodo, String moneda) {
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
        facturacion.devengoCobrado(concepto, tarifario, fixtura.usuario(), "18.00", periodo, moneda);
        return new BigDecimal("18.00");
    }

    /** Un costo de proveedor del periodo, confirmado en su propia conexion (autocommit). */
    private void costoDeProveedor(String periodo, String total, String moneda) {
        UUID proveedor = UUID.randomUUID();
        dslFixtura.execute(
                """
                insert into aportes.proveedor_pago
                  (id, codigo, nombre, tipo, url_base, referencia_credenciales, comision_fija, comision_porcentual,
                   soporta_webhook, soporta_consulta_estado, activo, prioridad)
                values (?, ?, 'sintetico', 'PASARELA', 'https://pasarela.test', 'vault://x', 0, 0, false, false, true, 99)
                """,
                proveedor,
                "C" + proveedor.toString().substring(0, 8));
        dslFixtura.execute(
                """
                insert into tarifas.costo_proveedor_operacion (proveedor_id, tipo_operacion, costo_total, moneda, periodo)
                values (?, 'COBRO_QR', ?::numeric, ?, ?)
                """,
                proveedor,
                total,
                moneda,
                periodo);
    }

    /** El repositorio real, con una pausa despues de leer el consolidado: ahi entra el otro hilo. */
    private static final class RepositorioConPausa extends LiquidacionRepositorio {
        private final CountDownLatch leyo = new CountDownLatch(1);
        private final CountDownLatch otroConfirmo = new CountDownLatch(1);

        @Override
        public Consolidado consolidar(DSLContext dsl, String periodo, String moneda) {
            Consolidado consolidado = super.consolidar(dsl, periodo, moneda);
            leyo.countDown();
            try {
                if (!otroConfirmo.await(ESPERA_MAXIMA_SEGUNDOS, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("el otro hilo no confirmo a tiempo");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
            return consolidado;
        }
    }

    @Test
    @DisplayName(
            "Dado un mes en BOB que se está cerrando · Cuando otra transacción confirma un costo de proveedor en USD entre las lecturas del cierre · Entonces la liquidación no suma el costo en USD a los importes en BOB")
    void costoEnOtraMonedaEntreLecturas() throws Exception {
        String periodo = "2230-01";
        BigDecimal cobrado = cobrado(periodo, "BOB");
        costoDeProveedor(periodo, "0.40", "BOB");
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        var repositorio = new RepositorioConPausa();
        var cierre = new CU35CerrarLiquidacion(new Datos(dsl), repositorio, new Outbox("tarifas"), Reloj.delSistema());
        var hilos = Executors.newSingleThreadExecutor();
        try {
            var hiloA = hilos.submit(() -> transaccion.execute(
                    t -> cierre.cerrar(new EntradaLiquidacion(periodo, 0, 0, cobrado, "BOB"), ctx)));

            assertThat(repositorio.leyo.await(ESPERA_MAXIMA_SEGUNDOS, TimeUnit.SECONDS))
                    .as("el cierre llego a leer el consolidado")
                    .isTrue();
            // Hilo B (este): otra conexion, confirma el costo en USD con A todavia abierto.
            costoDeProveedor(periodo, "0.25", "USD");
            repositorio.otroConfirmo.countDown();

            SalidaLiquidacion salida = hiloA.get(ESPERA_MAXIMA_SEGUNDOS, TimeUnit.SECONDS);

            BigDecimal costoGuardado = (BigDecimal) dslFixtura
                    .fetchOne(
                            "SELECT total_costo_proveedores FROM tarifas.liquidacion_ingresos WHERE periodo = ?",
                            periodo)
                    .get(0);
            System.out.printf(
                    "R7-25 carrera: moneda=%s cobrado=%s ingresoNeto=%s costoGuardado=%s (BOB del mes=0.40, USD"
                            + " concurrente=0.25)%n",
                    salida.moneda(), salida.totalCobrado(), salida.ingresoNeto(), costoGuardado);

            // La liquidacion sale de UNA foto del mes: el costo en USD confirmado despues no entra en ninguna suma.
            assertThat(salida.moneda()).isEqualTo("BOB");
            assertThat(costoGuardado).isEqualByComparingTo("0.40");
            assertThat(salida.ingresoNeto())
                    .isEqualByComparingTo(cobrado.subtract(salida.consolidado().devuelto())
                            .subtract(salida.consolidado().impuestos())
                            .subtract(new BigDecimal("0.40")));
        } finally {
            repositorio.otroConfirmo.countDown();
            hilos.shutdownNow();
        }
    }
}
