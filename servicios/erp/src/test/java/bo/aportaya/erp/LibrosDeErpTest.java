package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.erp.aplicacion.ConsultarLibrosDeErp;
import bo.aportaya.erp.dominio.RenglonDeLibro;
import bo.aportaya.erp.infraestructura.LibrosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El libro de compras y ventas sale de los documentos del ERP, por mes. */
class LibrosDeErpTest extends EscenarioDeAnulacion {

    private ConsultarLibrosDeErp libros() {
        return new ConsultarLibrosDeErp(new Datos(dsl), new LibrosRepositorio(), 5000);
    }

    private UUID cuentaPorCobrar(String monto) {
        var abre = contextoDe(fixtura.usuario());
        return transaccion.execute(t -> cobroCU.abrir(
                new EntradaCuenta("OTRO", UUID.randomUUID(), null, new BigDecimal(monto), "BOB", enPeriodo(2)), abre));
    }

    @Test
    @DisplayName("el libro de ventas trae la cuenta abierta en el mes, con su importe y moneda")
    void ventaDelMes() {
        UUID cuenta = cuentaPorCobrar("100.00");
        var hoy = LocalDate.now(ZoneId.of("America/La_Paz"));

        var libro = transaccion.execute(t -> libros().del(false, hoy.getYear(), hoy.getMonthValue(), pide));

        assertThat(libro.renglones())
                .filteredOn(r -> r.documentoId().equals(cuenta))
                .singleElement()
                .satisfies(r -> {
                    assertThat(r.monto()).isEqualByComparingTo("100.00");
                    assertThat(r.moneda()).isEqualTo("BOB");
                    assertThat(r.anulada()).isFalse();
                });
    }

    @Test
    @DisplayName("el libro de compras de un mes sin facturas sale vacío")
    void comprasDeUnMesSinFacturas() {
        var libro = transaccion.execute(t -> libros().del(true, 2000, 1, pide));

        assertThat(libro.renglones()).isEmpty();
        assertThat(libro.truncado()).isFalse();
    }

    @Test
    @DisplayName("el libro de otro mes no la trae")
    void otroMes() {
        UUID cuenta = cuentaPorCobrar("50.00");

        var libro = transaccion.execute(t -> libros().del(false, 2000, 1, pide));

        assertThat(libro.renglones()).extracting(RenglonDeLibro::documentoId).doesNotContain(cuenta);
    }
}
