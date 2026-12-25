package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Resultado;
import bo.aportaya.notificaciones.consumo.MovimientosDeEnsayo;
import bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta;
import bo.aportaya.notificaciones.dominio.Canal;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-55 · a quien alcanzo un incidente le queda un aviso, y {@code cumplimiento} recibe la constancia de esa persona. */
class AvisoALosAfectadosRepositorioTest extends BaseDeCuentaRestringida {

    private static final Instant AHORA = Instant.parse("2026-12-28T14:00:00.123456789Z");

    @BeforeEach
    void alaHoraDelAviso() {
        hora = AHORA;
    }

    @Test
    @DisplayName(
            "pacto con cumplimiento · un aviso por persona, con que tipo de datos y que hacer, y su constancia; repetido, sigue uno")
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
                .contains(
                        "estos datos tuyos: contacto, documento y contraseña; desde el 20/12/2026.",
                        "Cambiá tu contraseña",
                        "en la app, en Ayuda",
                        "INC-20261225-A1B2C3")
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
    @DisplayName("invalido · sin persona, codigo o tipos de datos no se adivina: va a la cola de fallos")
    void incompleto() throws Exception {
        for (String campo : List.of("usuarioId", "codigo", "datos")) {
            ObjectNode cuerpo = pacto("cumplimiento-notificaciones-titular-afectado")
                    .path("ejemplo")
                    .deepCopy();
            cuerpo.remove(campo);
            assertThatThrownBy(() -> avisar(UUID.randomUUID(), UUID.randomUUID(), cuerpo))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName(
            "limite · con todos los tipos entra en la bandeja; sin fecha dice que no se sabe; un tipo desconocido se rechaza")
    void todosLosTipos() throws Exception {
        UUID persona = fixtura.usuario();
        ObjectNode cuerpo = pacto("cumplimiento-notificaciones-titular-afectado")
                .path("ejemplo")
                .deepCopy();
        cuerpo.put("usuarioId", persona.toString());
        cuerpo.put("datos", "NOMBRE,CONTACTO,DOCUMENTO,FOTOS,CUENTA_BANCARIA,MOVIMIENTOS,CONTRASENA");
        assertThat(avisar(UUID.randomUUID(), UUID.randomUUID(), cuerpo)).isEqualTo(Resultado.AVISADO);
        cuerpo.put("datos", "NOMBRE,CONTACTO,DOCUMENTO,FOTOS,CUENTA_BANCARIA,MOVIMIENTOS");
        cuerpo.put("desde", "");
        assertThat(avisar(UUID.randomUUID(), UUID.randomUUID(), cuerpo)).isEqualTo(Resultado.AVISADO);
        assertThat(bandeja(persona)).hasSize(2).anySatisfy(aviso -> assertThat(aviso.toString())
                .contains("no sabemos desde cuándo", "Desconfiá de quien te llame"));

        cuerpo.put("datos", "NOMBRE,Ana Perez");
        assertThatThrownBy(() -> avisar(UUID.randomUUID(), UUID.randomUUID(), cuerpo))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("Ana");
    }

    @Test
    @DisplayName(
            "cuenta bloqueada · el push aceptado no es constancia: ese telefono puede estar en otras manos; el correo si")
    void cuentaBloqueada() throws Exception {
        fixtura.proveedor("CORREO_DE_PRUEBA", "CORREO", 1, new BigDecimal("0.00"), 100, true);
        for (Canal canal : List.of(Canal.PUSH, Canal.CORREO)) {
            UUID persona = personaConTelefono();
            if (canal == Canal.CORREO) {
                // Con los dos canales sale primero el correo, tambien con la cuenta bloqueada.
                fixtura.canalVerificado(persona, "CORREO", persona + "@example.com");
            }
            UUID incidente = UUID.randomUUID();
            restringir(persona, AccesoDeLaCuenta.NINGUNO, AHORA.minusSeconds(60));
            ObjectNode cuerpo = pacto("cumplimiento-notificaciones-titular-afectado")
                    .path("ejemplo")
                    .deepCopy();
            cuerpo.put("usuarioId", persona.toString());

            assertThat(avisar(UUID.randomUUID(), incidente, cuerpo)).isEqualTo(Resultado.AVISADO_SIN_CONSTANCIA);
            assertThat(constancias(incidente)).isEmpty();
            loAcepta(persona, canal);

            assertThat(contar(
                            "SELECT count(*)::int FROM notificaciones.evento_dominio WHERE tipo = 'notificaciones.aviso_guardado' AND agregado_id = ?",
                            incidente))
                    .as(canal.name())
                    .isEqualTo(canal == Canal.CORREO ? 1 : 0);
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
