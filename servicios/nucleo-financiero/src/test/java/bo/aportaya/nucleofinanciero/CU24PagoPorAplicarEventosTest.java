package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.Resultado;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-173 · la plata que la pasarela confirmo y no se pudo acreditar, en el mayor. Los eventos son los EJEMPLOS de los pactos
 * {@code aportes-nucleo-financiero-pago-por-aplicar-*.json}: la mitad consumidora.
 */
class CU24PagoPorAplicarEventosTest extends BaseDeEventosDeAsientos {

    private UUID pago;

    @BeforeEach
    void mapeo() {
        pago = UUID.randomUUID();
        for (String logica : new String[] {"CUSTODIA_DE_PAGOS", "PAGOS_POR_APLICAR"}) {
            boolean activo = logica.startsWith("CUSTODIA");
            String codigo = "PA." + logica.charAt(0) + "." + pago.toString().substring(0, 6);
            fixtura.cuentaDeMovimiento(codigo, activo ? "ACTIVO" : "PASIVO", activo ? "DEUDORA" : "ACREEDORA", "BOB");
            MAPEO.put(logica + ".BOB", codigo);
        }
    }

    /** El ejemplo del pacto, con el identificador de este pago. */
    private EventoRecibido delPacto(String cual) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        JsonNode pacto = JSON.readTree(Files.readString(
                raiz.resolve("contratos/pactos/aportes-nucleo-financiero-pago-por-aplicar-" + cual + ".json")));
        String ejemplo = pacto.get("ejemplo")
                .toString()
                .replace(pacto.at("/ejemplo/pagoSinAplicarId").asText(), pago.toString());
        return evento(UUID.randomUUID(), pacto.get("tipo").asText(), JSON.readTree(ejemplo));
    }

    private BigDecimal seLeDebeAAlguien() {
        return dsl.fetchOne(
                        """
                        SELECT COALESCE(SUM(m.haber - m.debe), 0) FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE a.origen_id = ? AND c.codigo = ?""",
                        pago,
                        MAPEO.get("PAGOS_POR_APLICAR.BOB"))
                .get(0, BigDecimal.class);
    }

    @Test
    @DisplayName(
            "Dado un pago confirmado que no se pudo acreditar · Cuando el libro lo consume · Entonces queda como plata que se le debe a alguien, y al resolverlo un contra-asiento lo deja en cero")
    void entraYSeResuelve() throws IOException {
        var registrado = delPacto("registrado");
        assertThat(procesar(registrado).resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(procesar(registrado).resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(seLeDebeAAlguien()).isEqualByComparingTo("500.00");

        var resuelto = delPacto("reversada");
        assertThat(procesar(resuelto).resultado()).isEqualTo(Resultado.REVERSADO);
        assertThat(procesar(resuelto).resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(seLeDebeAAlguien()).isZero();
        assertThat(asientos(pago)).as("nada se edita ni se borra").isEqualTo(2);
    }

    @Test
    @DisplayName(
            "fuera de orden: resolverlo antes de que esté asentado se rechaza sin marcarse (AP-CU24-06) y entra al reintentar")
    void seResuelveAntes() throws IOException {
        var resuelto = delPacto("reversada");
        assertThatThrownBy(() -> procesar(resuelto))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU24-06"));
        assertThat(marcas(resuelto.eventoId())).isZero();

        procesar(delPacto("registrado"));
        assertThat(procesar(resuelto).resultado()).isEqualTo(Resultado.REVERSADO);
        assertThat(seLeDebeAAlguien()).isZero();
    }
}
