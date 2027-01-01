package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisoDeAdmisionResuelta;
import bo.aportaya.notificaciones.consumo.ConsumidorDeAdmisionesKafka;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-68 · el resultado de la admision llega a la bandeja, desde el ejemplo de cada pacto. */
class CU68AvisoDeAdmisionTest extends BaseDeAvisosDelCiclo {

    private static ConsumidorDeAdmisionesKafka consumidor() {
        return new ConsumidorDeAdmisionesKafka(
                new AvisoDeAdmisionResuelta(new Datos(dsl), new NotificacionRepositorio(), despachoCU));
    }

    private static ObjectNode ejemplo(String pacto, UUID persona) throws IOException {
        var json = (ObjectNode) new ObjectMapper()
                .readTree(Files.readString(Path.of("../../contratos/pactos/grupos-notificaciones-" + pacto + ".json")))
                .path("ejemplo");
        return json.put("usuarioId", persona.toString());
    }

    private static void entregar(
            BiConsumer<ConsumidorDeAdmisionesKafka, ConsumerRecord<String, String>> oyente,
            UUID evento,
            ObjectNode cuerpo) {
        var registro = new ConsumerRecord<>("t", 0, 0L, "k", cuerpo.toString());
        registro.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        registro.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        comoServicio(() -> {
            oyente.accept(consumidor(), registro);
            return null;
        });
    }

    private List<String> bandeja(UUID persona) {
        return dslFixtura
                .fetch(
                        "SELECT titulo || ' | ' || resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?",
                        persona)
                .getValues(0, String.class);
    }

    /** Lo que abre la campana al tocar el aviso: la lista de grupos, que la app publica. */
    private List<String> destinos(UUID persona) {
        return dslFixtura
                .fetch("SELECT url_accion FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", persona)
                .getValues(0, String.class);
    }

    @Test
    @DisplayName(
            "Dada una solicitud rechazada · Cuando el resultado llega dos veces · Entonces la persona recibe un solo aviso neutro")
    void rechazadaUnaVez() throws IOException {
        UUID persona = fixtura.usuario();
        var cuerpo = ejemplo("admision-resuelta", persona);
        UUID evento = UUID.randomUUID();

        entregar(ConsumidorDeAdmisionesKafka::resuelta, evento, cuerpo);
        entregar(ConsumidorDeAdmisionesKafka::resuelta, evento, cuerpo);

        assertThat(bandeja(persona))
                .containsExactly("Tu solicitud para un grupo | Tu solicitud para entrar al grupo Los Pinos no fue"
                        + " aceptada esta vez. Podés buscar otro grupo cuando quieras.");
        assertThat(destinos(persona)).containsExactly("/pasanaku");
    }

    @Test
    @DisplayName(
            "Dada una solicitud aceptada · Cuando llega el resultado, por backoffice o por el camino directo · Entonces la persona recibe el aviso de que la aceptaron")
    void aceptada() throws IOException {
        UUID persona = fixtura.usuario();
        UUID otra = fixtura.usuario();

        entregar(
                ConsumidorDeAdmisionesKafka::resuelta,
                UUID.randomUUID(),
                ejemplo("admision-resuelta", persona).put("resultado", "ACEPTAR"));
        entregar(ConsumidorDeAdmisionesKafka::aceptado, UUID.randomUUID(), ejemplo("ingreso-aceptado", otra));

        assertThat(bandeja(persona)).singleElement().asString().startsWith("Te aceptaron en el grupo");
        assertThat(bandeja(otra)).singleElement().asString().startsWith("Te aceptaron en el grupo");
        assertThat(destinos(persona)).containsExactly("/pasanaku");
        assertThat(destinos(otra)).containsExactly("/pasanaku");
    }

    @Test
    @DisplayName(
            "Dado un rechazo por el camino directo · Cuando el evento trae el motivo, o es anterior y no dice a quién avisar · Entonces el motivo no sale y sin persona no hay aviso")
    void rechazoDirecto() throws IOException {
        UUID persona = fixtura.usuario();

        entregar(ConsumidorDeAdmisionesKafka::rechazado, UUID.randomUUID(), ejemplo("ingreso-rechazado", persona));
        var viejo = ejemplo("ingreso-rechazado", persona);
        viejo.remove("usuarioId");
        entregar(ConsumidorDeAdmisionesKafka::rechazado, UUID.randomUUID(), viejo);

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .contains("no fue aceptada")
                .doesNotContain("texto interno");
    }
}
