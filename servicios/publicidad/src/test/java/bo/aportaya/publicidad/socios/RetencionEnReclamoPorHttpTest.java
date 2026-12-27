package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.infraestructura.RetencionEnReclamoPorHttp;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El consumidor de {@code congelarRetencionDeCompra} y {@code resolverReclamoDeCompra} (nucleo-financiero) contra
 * un doble HTTP declarado (regla 65): correcto, limite e invalido. Falta correrlo contra el nucleo real.
 */
class RetencionEnReclamoPorHttpTest {

    private static final UUID RETENCION = UUID.fromString("b9000000-0000-4000-8000-0000000000a1");
    private static final UUID RECLAMO = UUID.fromString("b9000000-0000-4000-8000-0000000000a3");
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio");

    private static RetencionEnReclamoPorHttp contra(ServidorHttpDePrueba nucleo, CredencialDeServicio credencial) {
        return new RetencionEnReclamoPorHttp(
                ServidorHttpDePrueba.cliente(),
                nucleo.url(),
                new ConfiguracionDeCircuito(10, 50, Duration.ofSeconds(30), 1),
                credencial);
    }

    @Test
    @DisplayName(
            "correcto · congela y resuelve con la ruta, el cuerpo, la clave y la identidad de servicio del contrato")
    void correcto() throws IOException {
        try (var nucleo = new ServidorHttpDePrueba(200, "{}", 0)) {
            assertThat(contra(nucleo, SERVICIO)
                            .congelar(RETENCION, RECLAMO, "clave-1")
                            .resultado())
                    .isEqualTo(Resultado.HECHO);
            assertThat(nucleo.ruta.get()).isEqualTo("/billetera/retenciones/" + RETENCION + "/reclamo");
            assertThat(nucleo.cuerpoRecibido.get()).isEqualTo("{\"reclamoId\":\"" + RECLAMO + "\"}");
            assertThat(nucleo.clave.get()).isEqualTo("clave-1");
            assertThat(nucleo.autorizacion.get()).isEqualTo("Bearer token-de-servicio");

            contra(nucleo, SERVICIO).resolver(RETENCION, RECLAMO, "CLIENTE", "clave-2");
            assertThat(nucleo.ruta.get()).isEqualTo("/billetera/retenciones/" + RETENCION + "/reclamo/resolucion");
            assertThat(nucleo.cuerpoRecibido.get()).contains("\"aFavorDe\":\"CLIENTE\"", RECLAMO.toString());
        }
    }

    @Test
    @DisplayName("limite · ya resuelto al reves es definitivo; clave en curso se reintenta")
    void limite() throws IOException {
        try (var nucleo = new ServidorHttpDePrueba(422, "{\"codigo\":\"AP-CU13-03\"}", 0)) {
            assertThat(contra(nucleo, SERVICIO)
                            .resolver(RETENCION, RECLAMO, "NEGOCIO", "c")
                            .resultado())
                    .isEqualTo(Resultado.YA_CERRADA);
        }
        try (var nucleo = new ServidorHttpDePrueba(409, "{\"codigo\":\"AP-CU00-01\"}", 0)) {
            assertThat(contra(nucleo, SERVICIO)
                            .congelar(RETENCION, RECLAMO, "c")
                            .resultado())
                    .isEqualTo(Resultado.NO_DISPONIBLE);
        }
    }

    @Test
    @DisplayName("invalido · 500, sin respuesta a tiempo o sin credencial no dan nada por hecho")
    void invalido() throws IOException {
        try (var nucleo = new ServidorHttpDePrueba(500, "", 0)) {
            assertThat(contra(nucleo, SERVICIO)
                            .congelar(RETENCION, RECLAMO, "c")
                            .resultado())
                    .isEqualTo(Resultado.NO_DISPONIBLE);
        }
        try (var nucleo = new ServidorHttpDePrueba(200, "{}", 3_000)) {
            assertThat(contra(nucleo, SERVICIO)
                            .congelar(RETENCION, RECLAMO, "c")
                            .resultado())
                    .isEqualTo(Resultado.NO_DISPONIBLE);
            assertThat(contra(nucleo, CredencialDeServicio.fija(""))
                            .congelar(RETENCION, RECLAMO, "c")
                            .resultado())
                    .isEqualTo(Resultado.NO_DISPONIBLE);
        }
    }
}
