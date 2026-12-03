package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion.EntradaLiquidacion;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-31 · R-TAR-20 (REV-7 R7-32), contra la base real: un cargo se cobra en la moneda de su devengo.
 *
 * <p>Con P-27 cada liquidación filtra devengos y cargos por SU moneda; un cargo USD sobre un devengo BOB no caía en
 * ninguna de las dos y, con saldos en cero, las dos cerraban con ese cobro en ningún lado. CU-31 siempre escribió la
 * moneda del devengo, pero la invariante vivía en la aplicación (regla 91.2). Ahora la decide la base. Periodo propio
 * ({@code 2241-05}); datos sintéticos (ataque de REV-7, {@code CU35Rev7SextaTest.cobroEnOtraMonedaQueSuDevengo}).
 */
class CU31CargoEnOtraMonedaTest extends BaseDeTarifas {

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

    @Test
    @DisplayName(
            "rechaza · R7-32 · R-TAR-20 · Dado un devengo en BOB · Cuando se escribe un cargo cobrado en USD sobre él · Entonces la base lo rechaza (R-TAR-20); en BOB entra")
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
        assertThat(rechazaLaBase(
                        "UPDATE tarifas.cargo_comision SET moneda = 'USD' WHERE devengo_id = '%s'".formatted(d)))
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
