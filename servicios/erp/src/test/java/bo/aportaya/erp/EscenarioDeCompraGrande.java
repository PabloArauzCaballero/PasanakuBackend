package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra;
import bo.aportaya.erp.infraestructura.ListadosDeTercerosRepositorio;
import bo.aportaya.erp.infraestructura.ListadosDeTercerosRepositorio.Factura;
import bo.aportaya.erp.infraestructura.TopesDeCompraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** Lo que comparten las pruebas de la segunda aprobacion y de su tope, que aca es de Bs 5.000. */
abstract class EscenarioDeCompraGrande extends EscenarioDeAnulacion {

    protected final CU211FijarTopeDeCompra topes =
            new CU211FijarTopeDeCompra(new Datos(dsl), new TopesDeCompraRepositorio(), Reloj.delSistema());
    protected ContextoSesion direccion;

    /** El sembrado y ninguno mas: otra prueba de esta clase pudo dejar uno confirmado. */
    @BeforeEach
    void topeDeCincoMil() {
        direccion = contextoDe(fixtura.usuario());
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute("DELETE FROM erp.resolucion_de_tope");
            dslFixtura.execute("DELETE FROM erp.tope_de_compra");
            dslFixtura.execute(
                    """
                    INSERT INTO erp.tope_de_compra (monto, moneda, vigente_desde, provisorio, motivo, propuesto_en)
                    VALUES (5000, 'BOB', DATE '2000-01-01', TRUE, 'Provisorio de prueba', now() - interval '1 day')
                    """);
        });
    }

    protected static void rechazaCon(String codigo, ThrowingCallable accion) {
        assertThatThrownBy(accion)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo(codigo));
    }

    protected UUID cargada(String monto) {
        return transaccion
                .execute(t -> facturaCU.registrar(factura(monto, enPeriodo(1)), cargador))
                .facturaId();
    }

    protected boolean primera(UUID id) {
        return transaccion.execute(t -> aprobacionCU.aprobar(id, aprobador)).esperaSegundaAprobacion();
    }

    protected String segunda(UUID id, ContextoSesion quien) {
        return transaccion.execute(t -> aprobacionCU.aprobarOtraVez(id, quien)).estado();
    }

    protected void pagar(UUID id, String monto, ContextoSesion quien) {
        transaccion.execute(t -> facturaCU.pagar(
                new EntradaPago(id, new BigDecimal(monto), "BOB", "TRANSFERENCIA", comprobante(), UUID.randomUUID()),
                quien));
    }

    protected int informados(UUID id) {
        return contar(
                "SELECT count(*)::int FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable' AND agregado_id = ?",
                id);
    }

    protected Factura enLista(UUID id) {
        return new ListadosDeTercerosRepositorio()
                        .facturas(
                                dslFixtura,
                                direccion.usuarioId(),
                                List.of("REGISTRADA", "APROBADA", "PAGADA_PARCIAL", "PAGADA", "ANULADA"),
                                LocalDate.of(anio + 1, 1, 1),
                                UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff"),
                                50,
                                false)
                        .stream()
                        .filter(f -> f.id().equals(id))
                        .findFirst()
                        .orElseThrow();
    }

    /** Sin tope, como nace la base: las demas pruebas cargan compras de cualquier importe. */
    @AfterEach
    void sinDejarTope() {
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute("DELETE FROM erp.resolucion_de_tope");
            dslFixtura.execute("DELETE FROM erp.tope_de_compra");
        });
    }
}
