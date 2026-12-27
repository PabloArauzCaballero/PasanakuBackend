package bo.aportaya.transparencia.infraestructura.clientes;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F4.L5.M52 · la mitad CONSUMIDORA de los pactos {@code transparencia-nucleo-financiero-hechos-del-grupo} y
 * {@code transparencia-aportes-excepciones-del-grupo}: el adaptador REAL contra dos servidores HTTP de verdad que
 * responden los ejemplos de los pactos, en tres niveles (correcto, limite, invalido) mas la caida de cada dueno. Todo lo
 * que no es una respuesta valida es VACIO: CU-72 no sella. Las mitades productoras estan en
 * {@code HechosDelGrupoPactoWebTest} (nucleo-financiero) y {@code ExcepcionesDelGrupoPactoWebTest} (aportes).
 */
class HechosDelMayorPorHttpTest extends BaseDeHechosDelMayorPorHttp {

    @Test
    @DisplayName(
            "CORRECTO · los ejemplos de los dos pactos dan los hechos del mayor y 2 excepciones; va la identidad de servicio")
    void correcto() throws Exception {
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        mayor.cuerpo = ejemplo(NOMBRE_HECHOS, "con-asientos");
        aportes.cuerpo = ejemplo(NOMBRE_EXCEPCIONES, "con-excepciones");

        var periodo = a.de(CON_ASIENTOS, DESDE, HASTA).orElseThrow();

        assertThat(periodo.excepcionesDeConciliacionAbiertas()).isEqualTo(2);
        assertThat(periodo.hechos()).singleElement().satisfies(h -> {
            assertThat(h.tipoEntidad()).isEqualTo("PAGO");
            assertThat(h.entidadId()).isEqualTo(UUID.fromString("f7200000-0000-4000-8000-0000000000b1"));
            assertThat(h.campos())
                    .containsEntry("numero", "101")
                    .containsEntry("debe.BOB", "500.00")
                    .containsEntry("haber.BOB", "500.00");
            assertThat(h.ocurridoEn()).isEqualTo(OffsetDateTime.parse("2026-12-05T15:00:00Z"));
        });
        assertThat(mayor.autorizacion.get()).isEqualTo("Bearer token-de-servicio-transparencia");
        assertThat(aportes.autorizacion.get()).isEqualTo("Bearer token-de-servicio-transparencia");
        // El cliente codifica ':' (%3A): lo que cuenta es lo que el dueno decodifica.
        var enviada = java.net.URLDecoder.decode(mayor.consulta.get(), StandardCharsets.UTF_8);
        assertThat(enviada).isEqualTo("desde=2026-12-01T00:00Z&hasta=2026-12-31T00:00Z");
        assertThat(java.net.URLDecoder.decode(aportes.consulta.get(), StandardCharsets.UTF_8))
                .isEqualTo(enviada);
    }

    @Test
    @DisplayName(
            "LIMITE · un grupo sin asientos ni excepciones es una respuesta valida (lista vacia, 0): decide quien sella")
    void limite() throws Exception {
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        mayor.cuerpo = ejemplo(NOMBRE_HECHOS, "sin-asientos");
        aportes.cuerpo = ejemplo(NOMBRE_EXCEPCIONES, "sin-excepciones");

        var periodo = a.de(SIN_ASIENTOS, DESDE, HASTA).orElseThrow();

        assertThat(periodo.hechos()).isEmpty();
        assertThat(periodo.excepcionesDeConciliacionAbiertas()).isZero();
    }

    @Test
    @DisplayName(
            "INVALIDO · 401, 404, 429, 500, JSON roto, otro grupo, otro periodo, hecho mal formado, abiertas negativas → vacio")
    void invalidos() throws Exception {
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        String hechos = ejemplo(NOMBRE_HECHOS, "con-asientos");
        String excepciones = ejemplo(NOMBRE_EXCEPCIONES, "con-excepciones");
        aportes.cuerpo = excepciones;

        for (int estado : new int[] {401, 404, 429, 500}) {
            mayor.estado = estado;
            mayor.cuerpo = "{}";
            assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as("mayor " + estado).isEmpty();
        }
        mayor.estado = 200;
        for (String malo : java.util.List.of(
                "no es json",
                hechos.replace("f7200000-0000-4000-8000-000000000001", "f7200000-0000-4000-8000-0000000000ff"),
                hechos.replace("2026-12-31T00:00:00Z", "2026-12-30T00:00:00Z"),
                hechos.replace("\"entidadId\":\"f7200000-0000-4000-8000-0000000000b1\"", "\"entidadId\":\"x\""),
                hechos.replace("\"debe.BOB\":\"500.00\"", "\"debe.BOB\":500"),
                hechos.replace("\"hechos\":[", "\"hechos\":{\"a\":["))) {
            mayor.cuerpo = malo;
            assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as(malo).isEmpty();
        }

        mayor.cuerpo = hechos;
        for (String malo : java.util.List.of(
                excepciones.replace("\"abiertas\":2", "\"abiertas\":-1"),
                excepciones.replace("\"abiertas\":2", "\"abiertas\":\"2\""),
                excepciones.replace("f7200000-0000-4000-8000-000000000001", "f7200000-0000-4000-8000-0000000000ff"),
                "{}")) {
            aportes.cuerpo = malo;
            assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as(malo).isEmpty();
        }
        aportes.cuerpo = excepciones;
        aportes.estado = 503;
        assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as("aportes 503").isEmpty();
    }

    @Test
    @DisplayName("INVALIDO · sin credencial no se llama a nadie; un dueno lento (mas que el timeout) → vacio")
    void sinCredencialYLento() throws Exception {
        var sin = adaptador(CredencialDeServicio.ninguna(), ConfiguracionDeCircuito.porOmision());
        mayor.cuerpo = ejemplo(NOMBRE_HECHOS, "con-asientos");
        aportes.cuerpo = ejemplo(NOMBRE_EXCEPCIONES, "con-excepciones");
        assertThat(sin.de(CON_ASIENTOS, DESDE, HASTA)).isEmpty();
        assertThat(mayor.peticiones.get() + aportes.peticiones.get()).isZero();

        var a = construir(SERVICIO, ConfiguracionDeCircuito.porOmision());
        aportes.demoraMs = 1500;
        assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as("aportes lento").isEmpty();
        aportes.demoraMs = 0;
        mayor.demoraMs = 1500;
        assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as("mayor lento").isEmpty();
    }

    @Test
    @DisplayName("CAIDA · con el mayor apagado → vacio y tras la ventana su circuito abre; con aportes apagado tambien")
    void caida() throws Exception {
        var a = adaptador(SERVICIO, new ConfiguracionDeCircuito(4, 50, Duration.ofSeconds(30), 1));
        mayor.cuerpo = ejemplo(NOMBRE_HECHOS, "con-asientos");
        aportes.cuerpo = ejemplo(NOMBRE_EXCEPCIONES, "con-excepciones");
        assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).isPresent();

        aportes.apagar();
        for (int i = 0; i < 4; i++) {
            assertThat(a.de(CON_ASIENTOS, DESDE, HASTA))
                    .as("llamada %s con aportes apagado", i)
                    .isEmpty();
        }
        assertThat(a.estadoDelCircuitoDeAportes()).isEqualTo(OPEN);

        mayor.apagar();
        for (int i = 0; i < 4; i++) {
            assertThat(a.de(CON_ASIENTOS, DESDE, HASTA))
                    .as("llamada %s con el mayor apagado", i)
                    .isEmpty();
        }
        assertThat(a.estadoDelCircuitoDelMayor()).isEqualTo(OPEN);
    }
}
