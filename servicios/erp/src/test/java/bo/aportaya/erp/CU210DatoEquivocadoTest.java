package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Caso;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.EntradaAnulacion;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Movimiento;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-210 · Un pago que salio y se cargo mal (R-CTB-57), con el rol real del servicio. */
class CU210DatoEquivocadoTest extends EscenarioDeAnulacion {

    private UUID facturaDeCien() {
        return aprobada(factura("100.00", enPeriodo(1))).facturaId();
    }

    private void pedirCorreccion(UUID pago, ContextoSesion quien, boolean sinOtraPersona) {
        transaccion.execute(t -> cu210.pedir(
                new EntradaAnulacion(
                        Tipo.PAGO,
                        pago,
                        "Importe mal copiado",
                        Optional.of(Caso.DATO_EQUIVOCADO),
                        Optional.empty(),
                        sinOtraPersona),
                quien));
    }

    /** Paga, lo anula por un dato equivocado entre dos personas y devuelve el pago anulado. */
    private UUID malCargado(UUID factura, EntradaPago pago) {
        pagar(pago);
        UUID id = pagoDe(factura);
        pedirCorreccion(id, pide, false);
        resolver(Tipo.PAGO, id, Resultado.CONFIRMADA, confirma);
        return id;
    }

    private static EntradaPago con(UUID factura, String monto, String comprobante, boolean corrige) {
        return new EntradaPago(
                factura, new BigDecimal(monto), "BOB", "TRANSFERENCIA", comprobante, UUID.randomUUID(), corrige);
    }

    private List<Movimiento> pagos(UUID factura) {
        return transaccion.execute(t -> cu210.pagosDe(factura, tesoreria));
    }

    private static void rechazaElPago(int numero, ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU103-%02d".formatted(numero)));
    }

    @Test
    @DisplayName(
            "Dado un pago que salió y se cargó con un dato equivocado · Cuando se anula entre dos personas y se vuelve a"
                    + " cargar con su comprobante · Entonces el nuevo dice a cuál reemplaza, el anulado se sigue viendo y el"
                    + " libro recibe la reversa de uno y el hecho del otro")
    void seVuelveACargar() {
        UUID factura = facturaDeCien();
        var original = pago(factura, "10.00");
        UUID anulado = malCargado(factura, original);
        assertThat(pagos(factura)).singleElement().satisfies(p -> {
            assertThat(p.estado()).isEqualTo("ANULADO");
            assertThat(p.porReemplazar()).isTrue();
            assertThat(p.registradoPorLaSesion()).isTrue();
        });

        assertThat(pagar(con(factura, "100.00", original.numeroComprobante(), true)))
                .isEqualTo("PAGADA");

        var quedaron = pagos(factura);
        assertThat(quedaron).hasSize(2);
        var nuevo = quedaron.get(0);
        assertThat(nuevo.reemplazaA()).contains(anulado);
        assertThat(nuevo.estado()).isEqualTo("VIGENTE");
        assertThat(quedaron.get(1).id()).isEqualTo(anulado);
        assertThat(quedaron.get(1).porReemplazar()).isFalse();
        assertThat(anulados(anulado)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable' AND agregado_id = ?",
                        nuevo.id()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un pago anulado por un dato equivocado · Cuando se paga otra cosa antes de volver a cargarlo · Entonces"
                    + " se rechaza, la factura no se anula y su comprobante no sirve para otra")
    void primeroSeVuelveACargar() {
        UUID factura = facturaDeCien();
        UUID otra = facturaDeCien();
        var original = pago(factura, "10.00");
        UUID anulado = malCargado(factura, original);

        rechazaElPago(16, () -> pagar(pago(factura, "100.00")));
        rechazaElPago(9, () -> pagar(con(otra, "10.00", original.numeroComprobante(), false)));
        rechazaElPago(16, () -> pagar(con(otra, "10.00", original.numeroComprobante(), true)));
        rechaza(3, () -> pedir(Tipo.FACTURA, factura, pide));
        // Salteando el servicio, la base dice lo mismo.
        assertThat(directo(factura, "ZZ-" + anio, null)).contains("R-CTB-57");
        assertThat(directo(otra, original.numeroComprobante(), anulado)).contains("R-CTB-57");
        assertThat(directo(otra, original.numeroComprobante(), null)).contains("R-CTB-16");

        // Si lo equivocado era el comprobante, se corrige con el bueno: el viejo queda ocupado.
        assertThat(pagar(con(factura, "10.00", comprobante(), true))).isEqualTo("PAGADA_PARCIAL");
        rechazaElPago(9, () -> pagar(con(factura, "10.00", original.numeroComprobante(), false)));
    }

    @Test
    @DisplayName(
            "Dado un pago que ya es la corrección de otro · Cuando se pide corregirlo de nuevo · Entonces el sistema"
                    + " devuelve YA_CORREGIDO y su comprobante no se libera otra vez")
    void unaSolaVez() {
        UUID factura = facturaDeCien();
        var original = pago(factura, "10.00");
        UUID anulado = malCargado(factura, original);
        pagar(con(factura, "50.00", original.numeroComprobante(), true));
        UUID correccion = pagoDe(factura);

        rechaza(12, () -> pedirCorreccion(correccion, pide, false));
        assertThat(directo(factura, original.numeroComprobante(), anulado)).contains("R-CTB-57");

        // Si el dinero no salio, se anula como cualquiera, y el comprobante sigue ocupado.
        anular(Tipo.PAGO, correccion);
        rechazaElPago(9, () -> pagar(con(factura, "50.00", original.numeroComprobante(), false)));
        rechazaElPago(16, () -> pagar(con(factura, "50.00", original.numeroComprobante(), true)));
    }

    @Test
    @DisplayName("Dado un pago mal cargado · Cuando pide corregirlo quien lo registró · Entonces el sistema devuelve"
            + " LO_PIDE_OTRA, salvo que deje dicho que no hay otra persona, y la confirma alguien que no fue")
    void quienLoCargoMal() {
        UUID factura = facturaDeCien();
        pagar(pago(factura, "10.00"));
        UUID pago = pagoDe(factura);

        rechaza(13, () -> pedirCorreccion(pago, tesoreria, false));
        pedirCorreccion(pago, tesoreria, true);
        assertThat(transaccion
                        .execute(t -> cu210.pendientes(Optional.empty(), Optional.empty(), 100, confirma))
                        .items())
                .filteredOn(a -> a.documentoId().equals(pago))
                .singleElement()
                .satisfies(a -> assertThat(a.sinOtraPersona()).isTrue());
        rechaza(4, () -> resolver(Tipo.PAGO, pago, Resultado.CONFIRMADA, tesoreria));
        resolver(Tipo.PAGO, pago, Resultado.CONFIRMADA, confirma);
        assertThat(anulados(pago)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza por R-CTB-57: una factura o un cobro no se anulan por un dato equivocado")
    void soloUnPago() {
        UUID factura = facturaDeCien();
        rechaza(
                5,
                () -> transaccion.execute(t -> cu210.pedir(
                        new EntradaAnulacion(
                                Tipo.FACTURA, factura, "Error", Optional.of(Caso.DATO_EQUIVOCADO), Optional.empty()),
                        pide)));
    }

    @Test
    @DisplayName("concurrencia: dos cargas a la vez del pago corregido, gana una sola (x10)")
    void dosCargasALaVez() {
        for (int i = 0; i < 10; i++) {
            UUID factura = facturaDeCien();
            var original = pago(factura, "10.00");
            malCargado(factura, original);
            var barrera = new CyclicBarrier(2);
            var una = CompletableFuture.supplyAsync(() -> entra(barrera, factura, original.numeroComprobante()));
            var otra = CompletableFuture.supplyAsync(() -> entra(barrera, factura, original.numeroComprobante()));

            assertThat(List.of(una.join(), otra.join())).as("vuelta %d", i).containsExactlyInAnyOrder(true, false);
            assertThat(pagos(factura))
                    .filteredOn(p -> p.estado().equals("VIGENTE"))
                    .hasSize(1);
        }
    }

    private boolean entra(CyclicBarrier barrera, UUID factura, String comprobante) {
        try {
            barrera.await();
            pagar(con(factura, "40.00", comprobante, true));
            return true;
        } catch (ErrorDeNegocio e) {
            return false;
        } catch (InterruptedException | java.util.concurrent.BrokenBarrierException e) {
            throw new IllegalStateException(e);
        }
    }

    private String directo(UUID factura, String comprobante, UUID reemplazaA) {
        return rechazaLaBase(
                """
                INSERT INTO erp.pago_a_proveedor
                    (factura_proveedor_id, monto, moneda, forma_pago, numero_comprobante, fecha_pago, autorizado_por,
                     reemplaza_a)
                VALUES (?, 10, 'BOB', 'TRANSFERENCIA', ?, now(), ?, ?::uuid)
                """,
                factura,
                comprobante,
                tesoreria.usuarioId(),
                reemplazaA);
    }
}
