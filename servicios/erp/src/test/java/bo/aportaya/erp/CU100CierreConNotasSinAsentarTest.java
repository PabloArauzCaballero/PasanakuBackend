package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-CTB-61 · H3.S1.M9: una nota de credito sin asentar frena el cierre de su mes y no el de otro. */
class CU100CierreConNotasSinAsentarTest extends EscenarioDeAnulacion {

    private UUID mes(UUID ejercicio, int mes) {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM erp.periodo_contable WHERE ejercicio_fiscal_id = ? AND mes = ?", ejercicio, mes)
                .get(0, UUID.class);
    }

    private String cerrar(UUID periodo) {
        return transaccion
                .execute(t -> periodoCU.cerrarPeriodo(
                        new CU100AbrirCerrarPeriodo.EntradaCierre(periodo, "Cierre de prueba"),
                        contextoDe(fixtura.usuario())))
                .toString();
    }

    @Test
    @DisplayName("cuadre: una correccion recibida sin su nota frena el cierre de su mes, y el de otro mes no")
    void correccionSinNota() {
        var ejercicio = transaccion.execute(t -> periodoCU.abrirEjercicio(1550, contextoDe(fixtura.usuario())));
        dslFixtura.execute(
                """
                INSERT INTO erp.correccion_de_publicidad (id, factura_publicidad_id, recibida_en)
                VALUES (gen_random_uuid(), ?, CAST('1550-02-28T23:30:00-04:00' AS timestamptz))
                """,
                fixtura.facturaDePublicidad(UUID.randomUUID(), "10.00", "BOB"));

        assertThat(cerrar(mes(ejercicio.ejercicioId(), 1))).isNotBlank();
        assertThatThrownBy(() -> cerrar(mes(ejercicio.ejercicioId(), 2)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU100-13"));
    }

    @Test
    @DisplayName("cuadre: una nota emitida que el libro no tiene frena su mes hasta que entra su asiento")
    void notaSinAsiento() {
        var ejercicio = transaccion.execute(t -> periodoCU.abrirEjercicio(1551, contextoDe(fixtura.usuario())));
        UUID factura = fixtura.facturaDePublicidad(UUID.randomUUID(), "50.00", "BOB");
        UUID cuenta = transaccion.execute(t -> cobroCU.abrir(
                new EntradaCuenta(
                        "FACTURA_PUBLICIDAD", factura, null, new BigDecimal("50.00"), "BOB", LocalDate.of(1551, 6, 1)),
                cargador));
        UUID nota = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO erp.nota_de_credito (id, cuenta_por_cobrar_id, monto, moneda, emitida_en)
                VALUES (?, ?, 50.00, 'BOB', CAST('1551-01-10T10:00:00-04:00' AS timestamptz))
                """,
                nota,
                cuenta);
        UUID enero = mes(ejercicio.ejercicioId(), 1);

        assertThatThrownBy(() -> cerrar(enero))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU100-13"));
        enlazar("NOTA_DE_CREDITO", nota, "NOTA_DE_CREDITO_EMITIDA");
        assertThat(cerrar(enero)).isNotBlank();
    }
}
