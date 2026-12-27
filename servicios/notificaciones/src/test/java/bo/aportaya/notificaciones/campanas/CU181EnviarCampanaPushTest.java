package bo.aportaya.notificaciones.campanas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush.Entrega;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-181 · el envio masivo: una vez por persona, reanudable, con permiso, tope y descanso. */
class CU181EnviarCampanaPushTest extends BaseDeCampanas {

    private void hastaTerminar() {
        for (int i = 0; i < 50 && envio.enviarLote(10) > 0; i++) {
            // hasta que no quede nadie
        }
    }

    @Test
    @DisplayName(
            "Dada una campaña aprobada · Cuando se envía · Entonces cada persona la recibe una vez, con su texto y su pantalla, y la campaña termina")
    void correcto() {
        for (int i = 0; i < 12; i++) {
            alcanzable();
        }
        var c = aprobada(contenido("TODOS", null));

        assertThat(envio.prepararLasQueTocan()).isEqualTo(1);
        hastaTerminar();

        assertThat(proveedor.telefonos).hasSize(12).doesNotHaveDuplicates();
        assertThat(proveedor.avisos.get(0).titulo()).isEqualTo("Hay ofertas nuevas");
        assertThat(proveedor.avisos.get(0).datos())
                .containsEntry("ruta", "/pasanaku")
                .containsKey("envioId");
        assertThat(gestion.ver(c.id(), autora).estado()).isEqualTo("ENVIADA");
    }

    @Test
    @DisplayName(
            "Dado dos réplicas enviando la misma campaña · Cuando terminan · Entonces cada persona la recibió una sola vez")
    void dosReplicas() throws Exception {
        for (int i = 0; i < 30; i++) {
            alcanzable();
        }
        aprobada(contenido("TODOS", null));
        var salida = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (int r = 0; r < 2; r++) {
                var otra = replica();
                hilos.submit(() -> {
                    salida.await();
                    otra.prepararLasQueTocan();
                    for (int i = 0; i < 20; i++) {
                        otra.enviarLote(4);
                    }
                    return null;
                });
            }
            salida.countDown();
            hilos.shutdown();
            assertThat(hilos.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        }
        hastaTerminar();

        assertThat(proveedor.telefonos).hasSize(30);
        assertThat(new HashSet<>(proveedor.telefonos)).hasSize(30);
    }

    @Test
    @DisplayName("compensacion: si el proceso muere con el lote en la mano, otro lo retoma y nadie queda sin aviso")
    void reanudable() {
        for (int i = 0; i < 5; i++) {
            alcanzable();
        }
        var c = aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        // El proceso reservo a tres y murio antes de mandar.
        en(dsl -> destinatarios.reservar(dsl, 3, ahora, ahora.plusMinutes(6)));

        hastaTerminar();
        assertThat(proveedor.telefonos).hasSize(2);
        assertThat(gestion.ver(c.id(), autora).estado()).isEqualTo("ENVIANDO");

        reloj.adelantar(Duration.ofMinutes(7));
        hastaTerminar();
        assertThat(proveedor.telefonos).hasSize(5).doesNotHaveDuplicates();
        assertThat(gestion.ver(c.id(), autora).estado()).isEqualTo("ENVIADA");
    }

    @Test
    @DisplayName(
            "Dada una campaña que se está enviando · Cuando se la pausa y después se la reanuda · Entonces lo que faltaba espera y sigue donde quedó")
    void pausa() {
        for (int i = 0; i < 6; i++) {
            alcanzable();
        }
        var c = aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        envio.enviarLote(2);
        gestion.pausar(c.id(), autora);

        assertThat(envio.enviarLote(10)).isZero();
        assertThat(proveedor.telefonos).hasSize(2);

        gestion.reanudar(c.id(), autora);
        hastaTerminar();
        assertThat(proveedor.telefonos).hasSize(6).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName(
            "Dado una persona sin permiso de marketing vigente · Cuando sale una campaña para todos · Entonces esa persona no la recibe")
    void sinPermiso() {
        telefono(persona(), "ANDROID");
        UUID seRetiro = alcanzable();
        permiso(seRetiro, false, MEDIODIA.minusSeconds(60));
        UUID conBaja = alcanzable();
        fixtura.execute(
                """
                INSERT INTO notificaciones.lista_supresion (id, identificador, canal, motivo, categoria, activa, agregado_en, permanente)
                VALUES (gen_random_uuid(), ?, 'PUSH', 'SOLICITUD_LEGAL', 'COMERCIAL', true, now(), false)
                """,
                "tel-campana-" + conBaja);
        aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        hastaTerminar();

        assertThat(proveedor.telefonos).isEmpty();
    }

    @Test
    @DisplayName("Dada una campaña ya empezada · Cuando una persona retira su permiso · Entonces no la recibe")
    void retiroEnElMedio() {
        UUID p = alcanzable();
        var c = aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        permiso(p, false, MEDIODIA);
        hastaTerminar();

        assertThat(proveedor.telefonos).isEmpty();
        assertThat(cuantos(c.id(), "OMITIDO")).isEqualTo(1);
        assertThat(motivoDe(c.id())).isEqualTo("SIN_PERMISO_O_TELEFONO");
    }

    @Test
    @DisplayName("fuera de orden: un permiso viejo que llega tarde no revive el que se retiro")
    void eventoTardio() {
        UUID p = alcanzable();
        permiso(p, false, MEDIODIA);
        permiso(p, true, MEDIODIA.minusSeconds(10));
        permiso(p, true, MEDIODIA);

        assertThat(gestion.alcance("TODOS", autora)).isZero();
    }

    @Test
    @DisplayName(
            "Dado una persona que ya recibió el máximo del período · Cuando sale otra campaña · Entonces queda OMITIDO y no la recibe")
    void tope() {
        alcanzable();
        for (int i = 0; i < 3; i++) {
            aprobada(contenido("TODOS", null));
        }
        envio.prepararLasQueTocan();
        hastaTerminar();
        assertThat(proveedor.telefonos).hasSize(2);

        reloj.adelantar(Duration.ofDays(8));
        aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        hastaTerminar();
        assertThat(proveedor.telefonos).hasSize(3);
    }

    @Test
    @DisplayName(
            "Dado el horario de descanso · Cuando hay una campaña por salir · Entonces no sale nada y a la mañana siguiente sigue sola")
    void descanso() {
        alcanzable();
        aprobada(contenido("TODOS", null));
        reloj.adelantar(Duration.ofHours(8)); // 20:00 en La Paz
        envio.prepararLasQueTocan();
        assertThat(envio.enviarLote(10)).isZero();
        assertThat(proveedor.telefonos).isEmpty();

        reloj.adelantar(Duration.ofHours(13)); // 09:00
        hastaTerminar();
        assertThat(proveedor.telefonos).hasSize(1);
    }

    @Test
    @DisplayName("Dada una campaña con fecha · Cuando todavía no llegó su hora · Entonces no empieza")
    void programada() {
        alcanzable();
        aprobada(contenido("TODOS", reloj.ahora().plusSeconds(3600).atOffset(ZoneOffset.UTC)));

        assertThat(envio.prepararLasQueTocan()).isZero();
        reloj.adelantar(Duration.ofHours(1));
        assertThat(envio.prepararLasQueTocan()).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: un telefono que ya no existe se cierra; el proveedor caido se reintenta y para en el tope")
    void proveedorQueNoAcepta() {
        alcanzable();
        var c = aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        proveedor.responder = t -> Entrega.noDisponible();
        for (int i = 0; i < 6; i++) {
            hastaTerminar();
            reloj.adelantar(Duration.ofMinutes(20));
        }
        assertThat(proveedor.telefonos).hasSize(3);
        assertThat(new HashSet<>(proveedor.claves))
                .as("misma clave en cada reintento")
                .hasSize(1);
        assertThat(motivoDe(c.id())).isEqualTo("PROVEEDOR_NO_DISPONIBLE");

        proveedor.responder = t -> Entrega.tokenInvalido();
        var otra = aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        hastaTerminar();
        assertThat(motivoDe(otra.id())).isEqualTo("TELEFONO_INVALIDO");
        assertThat(gestion.alcance("TODOS", autora)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un público elegido · Cuando sale la campaña · Entonces la reciben solo las personas de ese público")
    void publico() {
        alcanzable();
        UUID conIphone = persona();
        String iphone = telefono(conIphone, "IOS");
        permiso(conIphone, true, MEDIODIA.minusSeconds(5));
        assertThat(gestion.alcance("TODOS", autora)).isEqualTo(2);
        assertThat(gestion.alcance("TOCARON_ANTES", autora)).isZero();

        aprobada(contenido("IOS", null));
        envio.prepararLasQueTocan();
        hastaTerminar();
        assertThat(proveedor.telefonos).containsExactly(iphone);
    }
}
