package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.tarifas.aplicacion.CU32EmitirFactura.EntradaFactura;
import bo.aportaya.tarifas.infraestructura.DevengoRepositorio;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-32 · R-TAR-09: un devengo, una factura viva, y lo devuelto por completo no se factura. */
class CU32UnaSolaFacturaTest extends BaseDeTarifas {

    private static final int HILOS = 8;

    /** Condicion 155: el IVA lo calcula el servidor con el metodo cargado; sin el, no se factura (AP-CU32-06). */
    @BeforeEach
    void cargarIva() {
        facturacion.impuesto("IVA", "0.13");
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private record Cobrado(UUID devengo, UUID usuario) {}

    private Cobrado cobrado() {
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
                true,
                true);
        fixtura.activar(tarifario);
        UUID usuario = fixtura.usuario();
        return new Cobrado(facturacion.devengoCobrado(concepto, tarifario, usuario, "30.00", "2026-08"), usuario);
    }

    private void emitir(UUID devengo, ContextoSesion ctx) {
        var consulta = facturaCU.consultarAlServicio();
        transaccion.execute(t -> facturaCU.emitir(
                new EntradaFactura(devengo, Dinero.de("3.45", Moneda.BOB), "https://f.test/x.pdf"),
                consulta,
                ComoElServicio.operador(ctx)));
    }

    private int facturas(UUID devengo) {
        return contar("SELECT count(*)::int FROM tarifas.factura_electronica WHERE devengo_id = ?", devengo);
    }

    @Test
    @DisplayName("concurrencia: ocho emisiones a la vez del mismo cobro dejan una factura y siete rechazos de negocio")
    void unaSolaALaVez() throws Exception {
        for (int vuelta = 0; vuelta < 3; vuelta++) {
            Cobrado c = cobrado();
            facturacion.datosDeFacturacion(c.usuario());
            ContextoSesion ctx = contextoDe(c.usuario());
            var largada = new CountDownLatch(1);
            var hilos = Executors.newFixedThreadPool(HILOS);
            var rechazos = new ArrayList<Throwable>();
            try {
                var futuros = new ArrayList<Future<?>>();
                for (int i = 0; i < HILOS; i++) {
                    futuros.add(hilos.submit(() -> {
                        largada.await();
                        emitir(c.devengo(), ctx);
                        return null;
                    }));
                }
                largada.countDown();
                for (var f : futuros) {
                    try {
                        f.get();
                    } catch (ExecutionException e) {
                        rechazos.add(e.getCause());
                    }
                }
            } finally {
                hilos.shutdown();
            }
            assertThat(facturas(c.devengo())).isEqualTo(1);
            assertThat(rechazos).hasSize(HILOS - 1).allSatisfy(e -> assertThat(e)
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("ya tiene factura"));
        }
    }

    @Test
    @DisplayName("Dado un devengo ya facturado · Cuando se inserta otra factura sin anular sin tomar el candado · "
            + "Entonces la base la rechaza por unicidad")
    void laBaseNoAdmiteDos() {
        Cobrado c = cobrado();
        UUID datosDelUsuario = facturacion.datosDeFacturacion(c.usuario());
        facturacion.factura(c.devengo(), c.usuario(), datosDelUsuario, "30.00", "VALIDADA", null);

        assertThatThrownBy(
                        () -> facturacion.factura(c.devengo(), c.usuario(), datosDelUsuario, "30.00", "VALIDADA", null))
                .hasMessageContaining("uq_factura_devengo_viva");
        assertThat(facturas(c.devengo())).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un devengo devuelto · Cuando se devolvió por completo o solo en parte · "
            + "Entonces se lee DEVUELTO y no se factura, o sigue COBRADO")
    void devuelto() {
        Cobrado c = cobrado();
        facturacion.datosDeFacturacion(c.usuario());
        devolucion(c.devengo(), "10.00");
        assertThat(estado(c.devengo())).isEqualTo("COBRADO");

        devolucion(c.devengo(), "20.00");

        assertThat(estado(c.devengo())).isEqualTo("DEVUELTO");
        assertThatThrownBy(() -> emitir(c.devengo(), contextoDe(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("DEVUELTO");
    }

    private String estado(UUID devengo) {
        return new DevengoRepositorio().ver(dslFixtura, devengo).orElseThrow().estado();
    }

    private void devolucion(UUID devengo, String monto) {
        dslFixtura.execute(
                """
                INSERT INTO tarifas.devolucion_comision
                    (id, devengo_id, solicitada_por, autorizada_por, monto_devuelto, motivo, detalle, forma,
                     estado, solicitada_en, ejecutada_en, clave_idempotencia)
                VALUES (gen_random_uuid(), ?, ?, ?, ?::numeric, 'RECLAMO_PROCEDENTE', 'prueba', 'ABONO_BILLETERA',
                        'EJECUTADA', now(), now(), ?)
                """,
                devengo,
                fixtura.usuario(),
                fixtura.usuario(),
                monto,
                "dev-" + corto());
    }
}
