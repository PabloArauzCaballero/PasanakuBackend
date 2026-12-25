package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente;
import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Resultado;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.consumo.MovimientosDeEnsayo;
import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.infraestructura.BandejaAlAlcanceRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.datos.CalendarioDelCatalogo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-55 · a quien alcanzo un incidente le queda un aviso, y {@code cumplimiento} recibe la constancia de esa persona. */
class AvisoALosAfectadosRepositorioTest extends BaseDeMovimientos {

    private static final Instant AHORA = Instant.parse("2026-12-28T14:00:00.123456789Z");

    private AvisosDelExpediente avisos;

    @BeforeEach
    void armarAvisos() {
        Datos datos = new Datos(dsl);
        var notificaciones = new NotificacionRepositorio();
        Reloj reloj = () -> AHORA;
        avisos = new AvisosDelExpediente(
                datos,
                notificaciones,
                new CU80DespacharNotificacion(
                        datos,
                        notificaciones,
                        new SupresionRepositorio(),
                        despachoDeAviso,
                        reloj,
                        new VentanaDeEnvio(LocalTime.of(8, 0), LocalTime.of(20, 0))),
                new BandejaAlAlcanceRepositorio(),
                new CalendarioDelCatalogo(dsl),
                new Outbox("notificaciones"),
                reloj,
                "notificaciones");
    }

    @Test
    @DisplayName(
            "pacto con cumplimiento · un aviso por persona, sin contar que paso, y su constancia; repetido, sigue uno")
    void avisoYConstancia() throws Exception {
        UUID persona = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID incidente = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        ObjectNode cuerpo = pacto("cumplimiento-notificaciones-titular-afectado")
                .path("ejemplo")
                .deepCopy();
        cuerpo.put("usuarioId", persona.toString());

        assertThat(avisar(evento, incidente, cuerpo)).isEqualTo(Resultado.AVISADO);
        assertThat(avisar(evento, incidente, cuerpo)).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(avisar(UUID.randomUUID(), incidente, cuerpo)).isEqualTo(Resultado.YA_AVISADO);
        cuerpo.put("usuarioId", otra.toString());
        assertThat(avisar(UUID.randomUUID(), incidente, cuerpo)).isEqualTo(Resultado.AVISADO);

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .contains("alcanzó datos tuyos", "cambiá tu contraseña", "Ayuda", "INC-20261225-A1B2C3")
                .doesNotContainIgnoringCase("fuga", "phishing", "malware", "{{");
        assertThat(bandeja(otra)).hasSize(1);

        JsonNode constancia = new ObjectMapper()
                .readTree(dslFixtura
                        .fetchOne(
                                "SELECT payload::text FROM notificaciones.evento_dominio WHERE tipo = 'notificaciones.aviso_guardado' AND agregado_id = ? AND payload->>'usuarioId' = ? LIMIT 1",
                                incidente,
                                persona.toString())
                        .get(0, String.class));
        var esperado = pacto("notificaciones-cumplimiento-aviso-guardado");
        assertThat(constancia.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> esperado.path(
                        "campos")
                .fieldNames());
        assertThat(constancia.path("tipo")).isEqualTo(esperado.path("ejemplo").path("tipo"));
        assertThat(constancia.path("referenciaId").asText()).isEqualTo(incidente.toString());
    }

    @Test
    @DisplayName("invalido · sin persona o sin codigo no se adivina: va a la cola de fallos")
    void incompleto() throws Exception {
        for (String campo : List.of("usuarioId", "codigo")) {
            ObjectNode cuerpo = pacto("cumplimiento-notificaciones-titular-afectado")
                    .path("ejemplo")
                    .deepCopy();
            cuerpo.remove(campo);
            assertThatThrownBy(() -> avisar(UUID.randomUUID(), UUID.randomUUID(), cuerpo))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    private Resultado avisar(UUID evento, UUID incidente, JsonNode cuerpo) {
        var n = MovimientosDeEnsayo.leerAfectado(evento, incidente, AHORA, cuerpo.toString());
        return comoServicio(() -> avisos.avisar(n, sistema()));
    }

    private static JsonNode pacto(String nombre) throws Exception {
        return new ObjectMapper()
                .readTree(Files.readString(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../contratos/pactos/" + nombre + ".json")
                        .normalize()));
    }
}
