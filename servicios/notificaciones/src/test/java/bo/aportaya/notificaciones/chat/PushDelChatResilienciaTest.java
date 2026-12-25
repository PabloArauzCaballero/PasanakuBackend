package bo.aportaya.notificaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.infraestructura.push.EnrutadorDePush;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Push del chat (Ola 3, L2, H3.S2.M7) contra PostgreSQL real: consumidor de {@code mensaje_recibido} → CU-80 por PUSH con
 * la plantilla de la SEMILLA 31 real (sql/60_semillas/31-plantillas-del-chat.sql) → CU-83 → {@link EnrutadorDePush} →
 * {@link ProveedorDePush}. El proveedor es un DOBLE DECLARADO en tres niveles (regla 65; FCM/APNs no existen todavia,
 * A4): entregado, tokenSintetico invalido y no disponible. Tokens y usuarios SINTETICOS.
 */
class PushDelChatResilienciaTest extends BaseDePushDelChat {

    @Test
    @DisplayName("Escenario: un mensaje nuevo llega por push al destinatario, sin texto ni nombre")
    void llegaElPush() {
        assertThat(consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(UUID.randomUUID())))
                .isTrue();
        despacharCola();

        assertThat(pushesA(tokenSintetico)).isEqualTo(1);
        var aviso = PROVEEDOR.avisos.get(0);
        assertThat(aviso.titulo()).isEqualTo("Tenés un mensaje nuevo");
        assertThat(aviso.cuerpo()).isEqualTo("Leelo en tus conversaciones.");
        assertThat(aviso.datos()).containsOnlyKeys("envioId", "ruta").containsEntry("ruta", "/conversaciones");
        // La bandeja lleva a la misma pantalla que el push.
        assertThat(dslFixtura.fetchValue(
                        "SELECT url_accion FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", destinatario))
                .isEqualTo("/conversaciones");
        assertThat(dslFixtura.fetchCount(
                        DSL.table(DSL.name("notificaciones", "envio_notificacion")),
                        DSL.field("canal")
                                .eq("PUSH")
                                .and(DSL.field("estado").in("ACEPTADO_POR_PROVEEDOR", "ENVIADO", "ENTREGADO"))))
                .isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("Escenario: el mismo evento consumido dos veces deja un solo push (idempotente por event_id)")
    void duplicadoPorEventId() {
        UUID evento = UUID.randomUUID();
        UUID mensajeId = UUID.randomUUID();
        assertThat(consumidor.procesar(evento, UUID.randomUUID(), mensaje(mensajeId)))
                .isTrue();
        assertThat(consumidor.procesar(evento, UUID.randomUUID(), mensaje(mensajeId)))
                .isFalse();
        despacharCola();
        despacharCola();
        assertThat(pushesA(tokenSintetico)).isEqualTo(1);
    }

    @Test
    @DisplayName("Escenario: el mismo mensaje republicado con otro event_id tampoco avisa dos veces")
    void duplicadoPorMensaje() {
        UUID mensajeId = UUID.randomUUID();
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(mensajeId));
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(mensajeId));
        despacharCola();
        assertThat(pushesA(tokenSintetico)).isEqualTo(1);
    }

    @Test
    @DisplayName("Escenario: quien silencio los avisos de la categoria no recibe push")
    void silenciada() {
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.lista_supresion
                    (id, identificador, canal, motivo, categoria, activa, agregado_en, permanente)
                VALUES (gen_random_uuid(), ?, 'PUSH', 'SOLICITUD_LEGAL', 'SOPORTE', true, now(), false)
                """,
                tokenSintetico);
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(UUID.randomUUID()));
        despacharCola();
        assertThat(pushesA(tokenSintetico)).isZero();
    }

    @Test
    @DisplayName(
            "Escenario: tokenSintetico invalido — el canal queda NO_ALCANZABLE y el siguiente mensaje ya no lo intenta")
    void tokenInvalido() {
        PROVEEDOR.responder.set(ProveedorDePush.Estado.TOKEN_INVALIDO);
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(UUID.randomUUID()));
        despacharCola();
        assertThat(pushesA(tokenSintetico)).isEqualTo(1);
        assertThat(estadoDelCanal()).isEqualTo("NO_ALCANZABLE");

        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(UUID.randomUUID()));
        for (int i = 0; i < MAX_INTENTOS + 2; i++) {
            RELOJ.adelantar(Duration.ofHours(2));
            despacharCola();
        }
        // El primer envio agota su tope (sin reintento infinito) y el segundo mensaje ni se encola por PUSH.
        assertThat(pushesA(tokenSintetico)).isLessThanOrEqualTo(MAX_INTENTOS);
        assertThat(dslFixtura.fetchCount(
                        DSL.table(DSL.name("notificaciones", "cola_envio")).as("c"),
                        DSL.field("c.envio_id")
                                .in(DSL.select(DSL.field("id"))
                                        .from(DSL.table(DSL.name("notificaciones", "envio_notificacion")))
                                        .where(DSL.field("destinatario").eq(tokenSintetico)))))
                .isZero();
    }

    @Test
    @DisplayName("Escenario: proveedor caido — CU-83 reintenta con backoff y para en el tope (cola muerta)")
    void proveedorCaido() {
        PROVEEDOR.responder.set(ProveedorDePush.Estado.NO_DISPONIBLE);
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(UUID.randomUUID()));
        AtomicInteger vueltas = new AtomicInteger();
        for (int i = 0; i < MAX_INTENTOS + 3; i++) {
            despacharCola();
            RELOJ.adelantar(Duration.ofHours(2));
            vueltas.incrementAndGet();
        }
        assertThat(pushesA(tokenSintetico)).isEqualTo(MAX_INTENTOS);
        assertThat(estadoDelCanal()).isEqualTo("ACTIVO");
        assertThat(dslFixtura.fetchCount(
                        DSL.table(DSL.name("notificaciones", "cola_muerta")).as("m"),
                        DSL.field("m.envio_id")
                                .in(DSL.select(DSL.field("id"))
                                        .from(DSL.table(DSL.name("notificaciones", "envio_notificacion")))
                                        .where(DSL.field("destinatario").eq(tokenSintetico)))))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Escenario: una carga con mas de 20 destinatarios o sin el tipo del sobre se rechaza (no se adivina)")
    void cargaInvalida() {
        var muchos = new StringBuilder("[");
        for (int i = 0; i < 21; i++) {
            muchos.append(i == 0 ? "" : ",")
                    .append('"')
                    .append(UUID.randomUUID())
                    .append('"');
        }
        muchos.append(']');
        String carga = "{\"conversacionId\":\"" + UUID.randomUUID() + "\",\"mensajeId\":\"" + UUID.randomUUID()
                + "\",\"ladoDestino\":\"SOCIO\",\"destinatarios\":" + muchos
                + ",\"ocurridoEn\":\"2026-12-05T00:00:00Z\"}";
        var conTipo = new ConsumerRecord<String, String>("t", 0, 0, "k", carga);
        conTipo.headers()
                .add(new RecordHeader("type", "conversaciones.mensaje_recibido".getBytes(StandardCharsets.UTF_8)));
        conTipo.headers()
                .add(new RecordHeader("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8)));
        assertThatThrownBy(() -> consumidor.alRecibir(conTipo))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("20");
        var sinTipo = new ConsumerRecord<String, String>("t", 0, 0, "k", carga);
        assertThatThrownBy(() -> consumidor.alRecibir(sinTipo)).isInstanceOf(IllegalArgumentException.class);
    }
}
