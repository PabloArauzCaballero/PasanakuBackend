package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.ConsumidorDeMiembrosKafka;
import bo.aportaya.conversaciones.infraestructura.chat.MiembrosDelSocioPorReplica;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El aviso de publicidad (CU-145) abre y cierra la bandeja del negocio, contra PostgreSQL real. Datos SINTETICOS. */
class CU155MiembrosPorEventoTest extends BaseDelChat {

    private ConsumidorDeMiembrosKafka consumidor;

    @BeforeEach
    void prepararConsumidor() {
        consumidor = new ConsumidorDeMiembrosKafka(
                new MiembrosDelSocioPorReplica(dsl, transacciones),
                Reloj.delSistema(),
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry());
    }

    private static String aviso(UUID socio, UUID usuario, String rol, boolean activo, long version) {
        return """
                {"socioId":"%s","usuarioId":"%s","rol":"%s","activo":%s,"version":%d}
                """
                .formatted(socio, usuario, rol, activo, version);
    }

    @Test
    @DisplayName("evento duplicado: el mismo aviso dos veces cambia la réplica una sola vez y abre la bandeja")
    void abreLaBandeja() {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID atiende = usuario();
        assertThatThrownBy(() -> cu155.bandeja(socio, null, false, 10, null, como(atiende)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThat(consumidor.procesar(aviso(socio, atiende, "ATENCION", true, 1)))
                .isTrue();
        assertThat(consumidor.procesar(aviso(socio, atiende, "ATENCION", true, 1)))
                .isFalse();
        cu151.iniciar(socio, null, como(usuario()));
        assertThat(cu155.bandeja(socio, null, false, 10, null, como(atiende)).elementos())
                .hasSize(1);
    }

    @Test
    @DisplayName("fuera de orden: un aviso viejo que llega tarde no devuelve el acceso a quien ya se le quitó")
    void elViejoNoPisa() {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID ex = usuario();
        assertThat(consumidor.procesar(aviso(socio, ex, "ADMIN", false, 3))).isTrue();
        assertThat(consumidor.procesar(aviso(socio, ex, "ADMIN", true, 2))).isFalse();
        assertThatThrownBy(() -> cu155.bandeja(socio, null, false, 10, null, como(ex)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
    }

    @Test
    @DisplayName(
            "rechaza la bandeja de otro negocio: quien atiende uno no ve nada del otro, y al quitarle el acceso deja de ver también el suyo")
    void otroNegocioYBaja() {
        UUID suyo = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID ajeno = socios.socio("Otro socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID atiende = usuario();
        consumidor.procesar(aviso(suyo, atiende, "ATENCION", true, 1));
        consumidor.procesar(aviso(ajeno, usuario(), "ADMIN", true, 1));
        cu151.iniciar(suyo, null, como(usuario()));
        cu151.iniciar(ajeno, null, como(usuario()));
        assertThat(cu155.bandeja(suyo, null, false, 10, null, como(atiende)).elementos())
                .hasSize(1);
        assertThatThrownBy(() -> cu155.bandeja(ajeno, null, false, 10, null, como(atiende)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        // Ventas no atiende, y sin acceso no queda nada.
        consumidor.procesar(aviso(suyo, atiende, "VENTAS", true, 2));
        assertThatThrownBy(() -> cu155.bandeja(suyo, null, false, 10, null, como(atiende)))
                .isInstanceOf(RuntimeException.class);
        consumidor.procesar(aviso(suyo, atiende, "ATENCION", false, 3));
        assertThatThrownBy(() -> cu155.bandeja(suyo, null, false, 10, null, como(atiende)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
    }

    @Test
    @DisplayName(
            "cuadre de la bandeja: el negocio contesta y el cliente lo lee; al quitarle el acceso no lee ni contesta, y lo dicho queda")
    void contestaHastaQueLeQuitanElAcceso() {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID atiende = usuario();
        UUID cliente = usuario();
        consumidor.procesar(aviso(socio, atiende, "ATENCION", true, 1));
        UUID conversacion = cu151.iniciar(socio, null, como(cliente)).conversacionId();
        enviarTexto(conversacion, cliente, "¿Tienen talla 40?");
        enviarTexto(conversacion, atiende, "Sí, tenemos");
        assertThat(textos(conversacion, cliente)).containsExactlyInAnyOrder("¿Tienen talla 40?", "Sí, tenemos");
        assertThat(textos(conversacion, atiende)).containsExactlyInAnyOrder("¿Tienen talla 40?", "Sí, tenemos");

        consumidor.procesar(aviso(socio, atiende, "ATENCION", false, 2));
        assertThatThrownBy(() -> textos(conversacion, atiende)).isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu151.ver(conversacion, como(atiende)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> enviarTexto(conversacion, atiende, "sigo acá"))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThat(miembros.atendedores(socio, 10))
                .as("tampoco le llega el aviso")
                .isEmpty();
        assertThat(textos(conversacion, cliente)).containsExactlyInAnyOrder("¿Tienen talla 40?", "Sí, tenemos");
    }

    private java.util.List<String> textos(UUID conversacion, UUID quien) {
        return cu152.listar(conversacion, null, null, 50, como(quien)).elementos().stream()
                .map(bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaMensaje::texto)
                .toList();
    }

    @Test
    @DisplayName("cuadre con el pacto: el ejemplo que publica publicidad se aplica tal cual")
    void pacto() throws Exception {
        java.nio.file.Path p = java.nio.file.Path.of("").toAbsolutePath();
        while (!java.nio.file.Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        var pacto = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(java.nio.file.Files.readString(
                        p.resolve("contratos/pactos/publicidad-conversaciones-miembro-de-socio.json")));
        assertThat(ConsumidorDeMiembrosKafka.class
                        .getMethod("alRecibir", org.apache.kafka.clients.consumer.ConsumerRecord.class)
                        .getAnnotation(org.springframework.kafka.annotation.KafkaListener.class)
                        .topics())
                .containsExactly(pacto.path("topico").asText());
        UUID usuario = usuario();
        var ejemplo = (com.fasterxml.jackson.databind.node.ObjectNode) pacto.path("ejemplo");
        ejemplo.put("usuarioId", usuario.toString());
        ejemplo.put("socioId", UUID.randomUUID().toString());
        assertThat(consumidor.procesar(ejemplo.toString())).isTrue();
    }

    @Test
    @DisplayName("rechaza un aviso sin versión, con un rol desconocido o ilegible: va a la cola muerta")
    void ilegibles() {
        UUID a = UUID.randomUUID();
        for (String malo : new String[] {
            null,
            "{",
            "{}",
            aviso(a, a, "DUENO", true, 1),
            aviso(a, a, "ADMIN", true, 1).replace("\"version\":1", "\"version\":\"x\"")
        }) {
            assertThatThrownBy(() -> consumidor.procesar(malo)).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
