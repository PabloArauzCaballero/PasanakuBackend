package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision.EntradaDevolucion;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R1-01 (revision REV-1) · R-TAR-11 bajo concurrencia: lo devuelto de un devengo nunca supera lo cobrado, aunque
 * lleguen varias devoluciones a la vez con CLAVES DISTINTAS (no son reintentos: son pedidos distintos). Antes, con
 * READ COMMITTED, cada transaccion sumaba lo devuelto sin ver las filas sin confirmar de las otras: 8 pedidos de Bs 18
 * sobre un cobro de Bs 18 dejaban 6 filas y Bs 108 devueltos.
 */
class CU33TopeConcurrenteTest extends BaseDeTarifas {

    private static final int HILOS = 8;

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /** Un devengo cobrado por Bs 18, con su factura VALIDADA. */
    private UUID devengoCobrado() {
        UUID tarifario = fixtura.tarifarioVigente("TAR-" + corto());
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
        UUID usuario = fixtura.usuario();
        UUID devengo = facturacion.devengoCobrado(concepto, tarifario, usuario, "18.00", "2026-08");
        // REV1-R2-01: sin factura CU-33 no devuelve (la plata sale con su nota de credito o no sale).
        facturacion.factura(devengo, usuario, facturacion.datosDeFacturacion(usuario), "18.00", "VALIDADA", null);
        return devengo;
    }

    private BigDecimal devuelto(UUID devengo) {
        return (BigDecimal) dsl.fetchOne(
                        """
                        SELECT COALESCE(SUM(monto_devuelto), 0) FROM tarifas.devolucion_comision
                         WHERE devengo_id = ? AND estado = 'EJECUTADA'
                        """,
                        devengo)
                .get(0);
    }

    private int filas(UUID devengo) {
        return contar("SELECT count(*)::int FROM tarifas.devolucion_comision WHERE devengo_id = ?", devengo);
    }

    /** Lanza las tareas a la vez (todas esperan la misma largada) y cuenta las que terminaron bien. */
    private int enParalelo(List<Callable<Void>> tareas) throws Exception {
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(tareas.size());
        int exitos = 0;
        try {
            var futuros = new ArrayList<java.util.concurrent.Future<Void>>();
            for (var tarea : tareas) {
                futuros.add(hilos.submit(() -> {
                    largada.await();
                    return tarea.call();
                }));
            }
            largada.countDown();
            for (var f : futuros) {
                try {
                    f.get();
                    exitos++;
                } catch (ExecutionException rechazada) {
                    // Rechazos esperados del tope (AP-CU33-01 o R-TAR-11): se cuentan por diferencia.
                }
            }
        } finally {
            hilos.shutdown();
        }
        return exitos;
    }

    @Test
    @DisplayName("concurrencia: ocho devoluciones de Bs 18 con claves distintas sobre un cobro de Bs 18 devuelven Bs 18"
            + " una sola vez (R-TAR-11, por el caso de uso)")
    void porElCasoDeUso() throws Exception {
        UUID devengo = devengoCobrado();
        ContextoSesion soporte = contextoDe(fixtura.usuario());
        List<Callable<Void>> tareas = new ArrayList<>();
        for (int i = 0; i < HILOS; i++) {
            String clave = "tope-cu-" + i + "-" + corto();
            tareas.add(() -> {
                transaccion.execute(t -> devolucionCU.devolver(
                        new EntradaDevolucion(
                                devengo,
                                "RECLAMO_PROCEDENTE",
                                "Pedido paralelo",
                                Dinero.de("18.00", Moneda.BOB),
                                "ABONO_BILLETERA",
                                Optional.empty(),
                                soporte.usuarioId(),
                                clave),
                        soporte));
                return null;
            });
        }

        int exitos = enParalelo(tareas);

        System.out.printf(
                "R1-01 caso de uso: exitos=%d filas=%d devuelto=%s cobrado=18.00%n",
                exitos, filas(devengo), devuelto(devengo));
        assertThat(devuelto(devengo)).isEqualByComparingTo("18.00");
        assertThat(filas(devengo)).isEqualTo(1);
        assertThat(exitos).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: ocho INSERT directos de Bs 18 sobre un cobro de Bs 18, salteando la aplicacion: la base"
            + " sola sostiene el tope (R-TAR-11)")
    void porLaBaseSola() throws Exception {
        // Regla 91.2: la invariante vive en la base. Se escribe sin el caso de uso, como lo haria un script o un
        // servicio que se olvida del candado: tg_devolucion_maxima tiene que serializar por su cuenta.
        UUID devengo = devengoCobrado();
        UUID autoriza = fixtura.usuario();
        List<Callable<Void>> tareas = new ArrayList<>();
        for (int i = 0; i < HILOS; i++) {
            String clave = "tope-bd-" + i + "-" + corto();
            tareas.add(() -> {
                transaccion.execute(t -> dsl.execute(
                        """
                        INSERT INTO tarifas.devolucion_comision (devengo_id, autorizada_por, motivo, detalle,
                               monto_devuelto, forma, estado, solicitada_en, ejecutada_en, clave_idempotencia)
                        VALUES (?, ?, 'RECLAMO_PROCEDENTE', 'Directo', 18.00, 'ABONO_BILLETERA', 'EJECUTADA',
                                now(), now(), ?)
                        """,
                        devengo,
                        autoriza,
                        clave));
                return null;
            });
        }

        int exitos = enParalelo(tareas);

        System.out.printf(
                "R1-01 base sola: exitos=%d filas=%d devuelto=%s cobrado=18.00%n",
                exitos, filas(devengo), devuelto(devengo));
        assertThat(devuelto(devengo)).isEqualByComparingTo("18.00");
        assertThat(filas(devengo)).isEqualTo(1);
        assertThat(exitos).isEqualTo(1);
    }
}
