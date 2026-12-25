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
        consumidor =
                new ConsumidorDeMiembrosKafka(new MiembrosDelSocioPorReplica(dsl, transacciones), Reloj.delSistema());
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
