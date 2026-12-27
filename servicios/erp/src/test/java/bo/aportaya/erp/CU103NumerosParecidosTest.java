package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU102AltaDeTercero.EntradaTercero;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaFactura;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** R-CTB-04 · el mismo numero escrito distinto es el mismo: si no, la factura se paga dos veces. */
class CU103NumerosParecidosTest extends EscenarioDeAnulacion {

    private EntradaFactura conNumero(String numero) {
        var f = factura("100.00", enPeriodo(1));
        return new EntradaFactura(
                f.terceroId(),
                f.ordenCompraId(),
                f.centroCostoId(),
                numero,
                f.emision(),
                f.vencimiento(),
                f.monto(),
                f.moneda(),
                f.cuentaGastoId(),
                false);
    }

    private UUID cargar(String numero) {
        return transaccion
                .execute(t -> facturaCU.registrar(conNumero(numero), cargador))
                .facturaId();
    }

    @Test
    @DisplayName("rechaza por R-CTB-04 la misma factura escrita con otros espacios, signos o mayusculas; otra, no")
    void factura() {
        String n = Long.toString(System.nanoTime());
        UUID primera = cargar("Fa-" + n);
        for (String igual : List.of("fa " + n, "FA" + n, " Fa/" + n + " ")) {
            assertThatThrownBy(() -> cargar(igual)).hasMessageContaining("ya tiene registrada");
        }
        cargar("Fa-" + n + "1");
        cargar(n);
        assertThatThrownBy(() -> cargar("000" + n)).hasMessageContaining("ya tiene registrada");

        anular(Tipo.FACTURA, primera);
        UUID corregida = cargar("FA " + n);
        assertThat(dslFixtura
                        .fetchOne("SELECT correccion_de FROM erp.factura_proveedor WHERE id = ?", corregida)
                        .get(0, UUID.class))
                .isEqualTo(primera);
        assertThatThrownBy(() -> cargar("fa." + n)).hasMessageContaining("ya tiene registrada");
    }

    @Test
    @DisplayName("cuadre · dos series distintas son dos facturas, y la misma serie con otros ceros o signos es una")
    void serieYNumero() {
        for (String distinta : List.of("1-12", "11-2", "112", "001-0046", "0010-046", "A1-2", "A12")) {
            cargar(distinta);
        }
        for (String igual : List.of("01/012", "1 12", "11.2", "0112", "1-46", "10-46", "a-1/2", "a 12")) {
            assertThatThrownBy(() -> cargar(igual)).as(igual).hasMessageContaining("ya tiene registrada");
        }
    }

    private EntradaTercero tercero(String documento) {
        return new EntradaTercero("PROVEEDOR", "Imprenta Sur", documento, null, null);
    }

    @RepeatedTest(5)
    @DisplayName("concurrencia: el mismo documento escrito de dos formas a la vez deja un solo tercero")
    void unDocumento() {
        String n = Long.toString(System.nanoTime());
        var barrera = new CyclicBarrier(2);
        var altas = List.of(n, " 0" + n.substring(0, 4) + "-" + n.substring(4)).stream()
                .map(documento -> CompletableFuture.supplyAsync(() -> {
                    try {
                        barrera.await();
                    } catch (InterruptedException | java.util.concurrent.BrokenBarrierException e) {
                        throw new IllegalStateException(e);
                    }
                    return transaccion.execute(t -> terceroCU.darDeAlta(tercero(documento), cargador));
                }))
                .toList()
                .stream()
                .map(CompletableFuture::join)
                .toList();
        assertThat(altas).extracting(a -> a.id()).containsOnly(altas.get(0).id());
        assertThat(altas).extracting(a -> a.yaExistia()).containsExactlyInAnyOrder(true, false);
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.tercero_comercial (tipo, razon_social, numero_documento, estado, creado_por)
                        SELECT tipo, razon_social, numero_documento || ' ', estado, creado_por
                          FROM erp.tercero_comercial WHERE id = ?
                        """,
                        altas.get(0).id()))
                .contains("R-CTB-04");
    }
}
