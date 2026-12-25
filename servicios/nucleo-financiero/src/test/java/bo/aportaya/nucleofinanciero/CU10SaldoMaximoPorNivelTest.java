package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 92 · la carga ya pagada que pasa el maximo. Los importes son sinteticos. */
class CU10SaldoMaximoPorNivelTest extends BaseDeSaldoMaximo {

    @Test
    @DisplayName(
            "Dada una carga ya pagada · Cuando otra plata entró antes y con ella se pasa el máximo · Entonces se acredita igual, Cumplimiento recibe el aviso sin importes y no se puede cargar más hasta bajar")
    void pagadaSeAcredita() throws IOException {
        maximo(NIVEL, "600.00");
        UUID cuenta = billeteraCon("0.00");
        UUID orden = cargar(cuenta, "500.00");
        acreditarPagada(cuenta, orden);
        assertThat(avisos(cuenta)).isZero();

        UUID segunda = cargar(cuenta, "100.00");
        fixtura.acreditar(cuenta, new java.math.BigDecimal("300.00")); // su turno, mientras pagaba
        acreditarPagada(cuenta, segunda);

        assertThat(saldo(cuenta)).isEqualByComparingTo("900.00");
        assertThat(avisos(cuenta)).isEqualTo(1);
        var carga = new ObjectMapper()
                .readTree(dslFixtura
                        .fetchOne(
                                "SELECT payload::text FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.saldo_maximo_superado' AND agregado_id = ?",
                                cuenta)
                        .get(0, String.class));
        assertThat(carga.path("cuentaBilleteraId").asText()).isEqualTo(cuenta.toString());
        assertThat(carga.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(camposDelPacto());

        assertThat(rechazo(() -> cargar(cuenta, "1.00")).codigo().valor()).isEqualTo("AP-CU10-02");
        transferir(cuenta, billeteraCon("0.00"), "350.00");
        assertThatCode(() -> cargar(cuenta, "50.00")).doesNotThrowAnyException();
    }

    private void acreditarPagada(UUID cuenta, UUID orden) {
        var ctx = contextoDe(fixtura.titular(cuenta));
        transaccion.executeWithoutResult(t -> recargas.acreditar(orden, ConfirmacionesDePrueba.para(dsl, orden), ctx));
    }

    private int avisos(UUID cuenta) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.saldo_maximo_superado' AND agregado_id = ?",
                cuenta);
    }

    private static Iterable<String> camposDelPacto() throws IOException {
        String archivo = "contratos/pactos/nucleo-financiero-cumplimiento-saldo-maximo-superado.json";
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(archivo))) {
            raiz = raiz.getParent();
        }
        var pacto = new ObjectMapper().readTree(Files.readString(raiz.resolve(archivo)));
        return () -> pacto.path("campos").fieldNames();
    }
}
