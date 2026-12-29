package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo.EntradaCierre;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio;
import bo.aportaya.erp.infraestructura.ListadosDeTercerosRepositorio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** CU-103 · desde el tope hace falta otra persona mas (R-CTB-55). */
class CU103SegundaAprobacionTest extends EscenarioDeCompraGrande {

    @Test
    @DisplayName("Dada una compra que llega al tope · Cuando la aprueba una sola persona · Entonces no se paga ni va al"
            + " libro hasta que la aprueba otra que no intervino")
    void desdeElTope() {
        UUID justo = cargada("5000.00");
        assertThat(primera(justo)).isTrue();
        assertThat(informados(justo)).isZero();
        assertThat(enLista(justo).estado()).isEqualTo("REGISTRADA");
        assertThat(enLista(justo).esperaSegunda()).isTrue();
        assertThat(new HechosPorInformarRepositorio().sinInformar(dslFixtura, Optional.empty(), 100000))
                .noneMatch(p -> p.id().equals(justo));
        rechazaCon("AP-CU103-14", () -> pagar(justo, "10.00", tesoreria));

        for (var quien : List.of(aprobador, cargador)) {
            rechazaCon("AP-CU103-15", () -> segunda(justo, quien));
        }
        assertThat(segunda(justo, direccion)).isEqualTo("APROBADA");
        assertThat(informados(justo)).isEqualTo(1);
        assertThat(enLista(justo).estado()).isEqualTo("APROBADA");
        assertThat(enLista(justo).aprobadaPorLaSesion()).isTrue();
        rechazaCon("AP-CU103-08", () -> segunda(justo, contextoDe(fixtura.usuario())));
        rechazaCon("AP-CU103-02", () -> pagar(justo, "10.00", direccion));
        pagar(justo, "5000.00", tesoreria);

        UUID menor = cargada("4999.99");
        assertThat(primera(menor)).isFalse();
        assertThat(informados(menor)).isEqualTo(1);
        rechazaCon("AP-CU103-08", () -> segunda(menor, direccion));
    }

    @Test
    @DisplayName(
            "Dado quien solo da la segunda firma de las compras grandes · Cuando quien solo firma mira las facturas, sus"
                    + " pagos o su archivo · Entonces ve las que piden segunda firma, antes y después de darla, y ninguna otra")
    void alcanceDeQuienFirma() {
        UUID grande = cargada("5000.00");
        UUID menor = cargada("4999.99");
        var repositorio = new ListadosDeTercerosRepositorio();
        assertThat(repositorio.pideSegundaFirma(dslFixtura, grande)).isFalse();
        primera(grande);
        primera(menor);
        assertThat(repositorio.pideSegundaFirma(dslFixtura, grande)).isTrue();
        assertThat(repositorio.pideSegundaFirma(dslFixtura, menor)).isFalse();
        assertThat(repositorio.pideSegundaFirma(dslFixtura, UUID.randomUUID())).isFalse();
        assertThat(acotada()).contains(grande).doesNotContain(menor);
        segunda(grande, direccion);
        assertThat(repositorio.pideSegundaFirma(dslFixtura, grande)).isTrue();
        assertThat(acotada()).contains(grande).doesNotContain(menor);
    }

    private List<UUID> acotada() {
        return new ListadosDeTercerosRepositorio()
                        .facturas(
                                dslFixtura,
                                direccion.usuarioId(),
                                List.of("REGISTRADA", "APROBADA", "PAGADA_PARCIAL", "PAGADA", "ANULADA"),
                                LocalDate.of(anio + 1, 1, 1),
                                UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff"),
                                500,
                                true)
                        .stream()
                        .map(ListadosDeTercerosRepositorio.Factura::id)
                        .toList();
    }

    @Test
    @DisplayName("reintento de la segunda firma: la misma persona recibe lo ya hecho, sin otra fila ni otro hecho")
    void reintento() {
        UUID grande = cargada("5000.00");
        primera(grande);
        assertThat(segunda(grande, direccion)).isEqualTo("APROBADA");
        assertThat(segunda(grande, direccion)).isEqualTo("APROBADA");
        assertThat(informados(grande)).isEqualTo(1);
        pagar(grande, "2000.00", tesoreria);
        assertThat(segunda(grande, direccion)).isEqualTo("PAGADA_PARCIAL");
        rechazaCon("AP-CU103-08", () -> segunda(grande, contextoDe(fixtura.usuario())));
    }

    @Test
    @DisplayName(
            "rechaza por R-CTB-55 en la base: pagar sin la segunda firma, firmar dos veces o firmar lo que no la pide")
    void laBase() {
        UUID grande = cargada("7000.00");
        primera(grande);
        String pago =
                """
                INSERT INTO erp.pago_a_proveedor (factura_proveedor_id, monto, moneda, fecha_pago, forma_pago,
                                                  numero_comprobante, autorizado_por)
                VALUES (?, 10, 'BOB', now(), 'TRANSFERENCIA', ?, ?)
                """;
        assertThat(rechazaLaBase(pago, grande, comprobante(), tesoreria.usuarioId()))
                .contains("R-CTB-55");
        String firma =
                """
                INSERT INTO erp.segunda_aprobacion_factura (factura_proveedor_id, aprobada_por, aprobada_en)
                VALUES (?, ?, now())
                """;
        assertThat(rechazaLaBase(firma, grande, aprobador.usuarioId())).contains("R-CTB-55");
        segunda(grande, direccion);
        assertThat(rechazaLaBase(firma, grande, fixtura.usuario())).contains("R-CTB-55");
        assertThat(rechazaLaBase(pago, grande, comprobante(), direccion.usuarioId()))
                .contains("R-CTB-55");
    }

    @Test
    @DisplayName(
            "Dada una compra que espera la segunda firma · Cuando cierra su mes · Entonces el cierre lo muestra, no se"
                    + " frena, y al firmarla su gasto se informa con su fecha original")
    void antesDelCierre() {
        UUID grande = cargada("6000.00");
        primera(grande);
        var enero = transaccion.execute(t -> periodoCU.periodosDelEjercicio(ejercicioId, cargador)).periodos().stream()
                .filter(p -> p.mes() == 1)
                .findFirst()
                .orElseThrow();
        assertThat(enero.facturasSinSegunda()).isEqualTo(1);
        assertThat(enero.facturasSinAprobar()).isZero();
        transaccion.execute(t -> periodoCU.cerrarPeriodo(new EntradaCierre(enero.periodoId(), "Cierre"), cargador));
        assertThat(segunda(grande, direccion)).isEqualTo("APROBADA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM erp.evento_dominio
                         WHERE tipo = 'erp.hecho_contable' AND agregado_id = ? AND payload->>'fecha' = ?
                        """,
                        grande,
                        enPeriodo(1).toString()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dadas dos compras del mismo proveedor en siete días que juntas llegan al tope · Cuando van a aprobarse ·"
                    + " Entonces cada una lo avisa y pide la segunda aprobación")
    void compraPartida() {
        UUID una = cargada("3000.00");
        assertThat(enLista(una).compraPartida()).as("sola no llega").isNull();
        UUID otra = cargada("2000.00");
        assertThat(enLista(una).compraPartida()).isEqualByComparingTo("5000.00");
        assertThat(enLista(otra).compraPartida()).isEqualByComparingTo("5000.00");
        assertThat(primera(una)).as("partida: tambien pide la segunda").isTrue();
        assertThat(enLista(otra).compraPartida()).as("la aprobada tambien suma").isEqualByComparingTo("5000.00");
        anular(bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo.FACTURA, una);
        assertThat(enLista(otra).compraPartida()).as("la anulada no suma").isNull();
    }

    @Test
    @DisplayName(
            "Dadas dos compras del mismo proveedor cargadas la misma semana con fechas de emisión alejadas · Cuando"
                    + " se aprueba la segunda · Entonces pide la segunda aprobación")
    void partidaPorElDiaDeCarga() {
        cargada("3000.00");
        UUID otra = transaccion
                .execute(t -> facturaCU.registrar(factura("2000.00", enPeriodo(3)), cargador))
                .facturaId();
        assertThat(primera(otra)).isTrue();
    }

    @RepeatedTest(5)
    @DisplayName("concurrencia: dos personas firman a la vez, queda una y un solo hecho para el libro")
    void dosFirmas() {
        UUID grande = cargada("5000.00");
        primera(grande);
        var barrera = new CyclicBarrier(2);
        long entraron = List.of(direccion, contextoDe(fixtura.usuario())).stream()
                .map(quien -> CompletableFuture.supplyAsync(() -> {
                    try {
                        barrera.await();
                        segunda(grande, quien);
                        return true;
                    } catch (ErrorDeNegocio e) {
                        return false;
                    } catch (InterruptedException | java.util.concurrent.BrokenBarrierException e) {
                        throw new IllegalStateException(e);
                    }
                }))
                .toList()
                .stream()
                .filter(CompletableFuture::join)
                .count();
        assertThat(entraron).isEqualTo(1);
        assertThat(informados(grande)).isEqualTo(1);
    }
}
