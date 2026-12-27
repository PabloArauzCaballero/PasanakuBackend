package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-139 · una entrega sin pagar porque otro servicio se cayo: se paga en cuanto vuelve, una vez, y si tarda se avisa. */
class CU139PagoAlVolverTest extends BaseDeCompras {

    @Test
    @DisplayName(
            "compensa: con tarifas o núcleo caídos la entrega se prueba siempre al mismo ritmo, se paga al volver y a los 10 minutos cuenta como trabada")
    void alVolverSePaga() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        nucleo.alPagar = Resultado.NO_DISPONIBLE;
        assertThatThrownBy(() -> confirmar(compra, UUID.randomUUID().toString(), representante))
                .isInstanceOf(BilleteraNoDisponible.class);
        int antes = cu139.trabadas();
        for (int minuto = 2; minuto <= 9; minuto++) {
            adelanto = Duration.ofMinutes(minuto);
            cu139.retomar(500);
            assertThat(contar(
                            "SELECT round(extract(epoch FROM proximo_intento_en - now()))::int FROM publicidad.compra_a_aliado WHERE id = ?",
                            compra.compraId()))
                    .as("a los %s minutos, el proximo es en uno", minuto)
                    .isCloseTo((minuto + 1) * 60, org.assertj.core.data.Offset.offset(5));
        }
        assertThat(cu139.trabadas()).as("todavia no lleva 10 minutos").isEqualTo(antes);
        adelanto = Duration.ofMinutes(11);
        assertThat(cu139.trabadas()).isGreaterThan(antes);

        nucleo.alPagar = Resultado.HECHO;
        cu139.retomar(500);
        cu139.retomar(500);
        assertThat(estado(compra.compraId())).isEqualTo("PAGADA");
        assertThat(nucleo.pagos)
                .as("un solo pago")
                .containsOnlyKeys(dslFixtura
                        .fetchOne("SELECT retencion_id FROM publicidad.compra_a_aliado WHERE id = ?", compra.compraId())
                        .get(0, UUID.class));
    }
}
