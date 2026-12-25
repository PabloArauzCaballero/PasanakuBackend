package bo.aportaya.transparencia.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.transparencia.dominio.puertos.HechosRechazados;
import java.time.Duration;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-72 · lo que el dueno rechaza y desde cuando hay hechos, leidos por el cliente real. */
class HechosRechazadosYPrimeroPorHttpTest extends BaseDeHechosDelMayorPorHttp {

    @Test
    @DisplayName("RECHAZO · 403, 400 y 422 del mayor o de aportes no son una caida: salen con su dueno y su codigo")
    void rechazos() throws Exception {
        var a = adaptador(SERVICIO, new ConfiguracionDeCircuito(4, 50, Duration.ofSeconds(30), 1));
        mayor.cuerpo = "{\"codigo\":\"AP-CU72-08\",\"mensaje\":\"cuenta 4821934 de Ana\"}";
        for (int estado : new int[] {400, 403, 422, 422, 422}) {
            mayor.estado = estado;
            assertThatThrownBy(() -> a.de(CON_ASIENTOS, DESDE, HASTA))
                    .isInstanceOf(HechosRechazados.class)
                    .hasMessageContaining("nucleo-financiero")
                    .hasMessageContaining("AP-CU72-08")
                    .hasMessageNotContaining("Ana");
        }
        assertThat(a.estadoDelCircuitoDelMayor())
                .as("un rechazo no abre el circuito")
                .isEqualTo(io.github.resilience4j.circuitbreaker.CircuitBreaker.State.CLOSED);

        mayor.estado = 200;
        mayor.cuerpo = ejemplo(NOMBRE_HECHOS, "con-asientos");
        aportes.estado = 422;
        aportes.cuerpo = "no es json";
        assertThatThrownBy(() -> a.de(CON_ASIENTOS, DESDE, HASTA))
                .isInstanceOf(HechosRechazados.class)
                .hasMessageContaining("aportes")
                .hasMessageContaining("HTTP 422");
    }

    @Test
    @DisplayName(
            "PRIMER HECHO · la fecha del pacto; sin asientos es «ninguno»; otro grupo, fecha ilegible o 404 → vacio")
    void primerHecho() throws Exception {
        String pacto = "transparencia-nucleo-financiero-primer-hecho";
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        mayor.cuerpo = ejemplo(pacto, "con-asientos");
        assertThat(a.primero(CON_ASIENTOS).orElseThrow().ocurridoEn())
                .contains(OffsetDateTime.parse("2026-12-05T15:00:00Z"));
        assertThat(a.primero(SIN_ASIENTOS)).as("respuesta de otro grupo").isEmpty();

        mayor.cuerpo = ejemplo(pacto, "sin-asientos");
        assertThat(a.primero(SIN_ASIENTOS).orElseThrow().ocurridoEn()).isEmpty();

        mayor.cuerpo = ejemplo(pacto, "con-asientos").replace("2026-12-05T15:00:00Z", "ayer");
        assertThat(a.primero(CON_ASIENTOS)).isEmpty();
        mayor.estado = 404;
        assertThat(a.primero(CON_ASIENTOS)).as("el nucleo todavia sin la ruta").isEmpty();
    }

    @Test
    @DisplayName("CONTEO · el ejemplo del pacto; 403, 500, JSON roto o un conteo ilegible → vacio, nunca «ninguno»")
    void conteo() throws Exception {
        adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        var c = new ConteoDeHechosPorHttp(
                org.springframework.web.client.RestClient.builder(),
                mayor.url(),
                ConfiguracionDeCircuito.porOmision(),
                SERVICIO);
        String bueno = ejemplo("transparencia-nucleo-financiero-conteo-de-hechos", "con-grupos");
        mayor.cuerpo = bueno;
        assertThat(c.pagina(DESDE, java.util.Optional.of(CON_ASIENTOS), 500).orElseThrow())
                .containsExactly(java.util.Map.entry(CON_ASIENTOS, 3), java.util.Map.entry(SIN_ASIENTOS, 1));
        assertThat(java.net.URLDecoder.decode(mayor.consulta.get(), java.nio.charset.StandardCharsets.UTF_8))
                .isEqualTo("limite=500&antesDe=2026-12-01T00:00Z&despuesDe=" + CON_ASIENTOS);
        for (String malo :
                new String[] {"no es json", "{}", bueno.replace(":3", ":\"3\""), bueno.replace("f72", "x")}) {
            mayor.cuerpo = malo;
            assertThat(c.pagina(DESDE, java.util.Optional.empty(), 500))
                    .as(malo)
                    .isEmpty();
        }
        mayor.cuerpo = bueno;
        for (int estado : new int[] {403, 500}) {
            mayor.estado = estado;
            assertThat(c.pagina(DESDE, java.util.Optional.empty(), 500)).isEmpty();
        }
    }
}
