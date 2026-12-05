package bo.aportaya.notificaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.notificaciones.aplicacion.DespachoDeAviso;
import bo.aportaya.notificaciones.aplicacion.EncoladoDeEnvio;
import bo.aportaya.notificaciones.aplicacion.RespaldoDeCanales;
import bo.aportaya.notificaciones.consumo.ConsumidorDeMensajesDeChatKafka;
import bo.aportaya.notificaciones.consumo.ConsumidorDeMensajesDeChatKafka.MensajeRecibido;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.PlantillaRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.notificaciones.infraestructura.push.CanalesDePush;
import bo.aportaya.notificaciones.infraestructura.push.EnrutadorDePush;
import bo.aportaya.notificaciones.infraestructura.simulado.MensajeriaSimulada;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * Push del chat (Ola 3, L2, H3.S2.M7) contra PostgreSQL real: consumidor de {@code mensaje_recibido} → CU-80 por PUSH con
 * la plantilla de la SEMILLA 31 real (sql/60_semillas/31-plantillas-del-chat.sql) → CU-83 → {@link EnrutadorDePush} →
 * {@link ProveedorDePush}. El proveedor es un DOBLE DECLARADO en tres niveles (regla 65; FCM/APNs no existen todavia,
 * A4): entregado, token invalido y no disponible. Tokens y usuarios SINTETICOS.
 */
class CU80PushDelChatTest {

    private static final int MAX_INTENTOS = 3;

    private static DSLContext dsl;
    private static DSLContext dslFixtura;
    private static ConsumidorDeMensajesDeChatKafka consumidor;
    private static CU83DespacharLote lote;
    private static final RelojMovible RELOJ = new RelojMovible();
    private static final ProveedorDoble PROVEEDOR = new ProveedorDoble();

    /** DOBLE DECLARADO de FCM/APNs: responde lo que la prueba le pida y guarda lo que recibio. */
    static final class ProveedorDoble implements ProveedorDePush {
        final List<String> tokens = new ArrayList<>();
        final List<AvisoPush> avisos = new ArrayList<>();
        final AtomicReference<Estado> responder = new AtomicReference<>(Estado.ENTREGADO);

        @Override
        public synchronized Entrega entregar(String token, String clave, AvisoPush aviso) {
            tokens.add(token);
            avisos.add(aviso);
            return new Entrega(responder.get(), responder.get() == Estado.ENTREGADO ? "doble-" + clave : null);
        }

        synchronized void reiniciar() {
            tokens.clear();
            avisos.clear();
            responder.set(Estado.ENTREGADO);
        }
    }

    static final class RelojMovible implements Reloj {
        private final AtomicReference<Instant> ahora = new AtomicReference<>(Instant.now());

        @Override
        public Instant ahora() {
            return ahora.get();
        }

        void adelantar(Duration cuanto) {
            ahora.updateAndGet(i -> i.plus(cuanto));
        }
    }

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(fuente, SQLDialect.POSTGRES);
        var transacciones = new DataSourceTransactionManager(fuente);
        Datos datos = new Datos(dsl);
        var notificaciones = new NotificacionRepositorio();
        var supresiones = new SupresionRepositorio();
        Outbox outbox = new Outbox("notificaciones");
        var despacho = new DespachoDeAviso(
                notificaciones,
                new PlantillaRepositorio(),
                supresiones,
                new EncoladoDeEnvio(new EnvioRepositorio(), new ProveedorRepositorio(), 70, MAX_INTENTOS),
                outbox,
                Set.of(Canal.IN_APP, Canal.CORREO, Canal.PUSH));
        var cu80 = new CU80DespacharNotificacion(
                datos,
                notificaciones,
                supresiones,
                despacho,
                RELOJ,
                new VentanaDeEnvio(LocalTime.of(0, 0), LocalTime.of(23, 59)));
        consumidor = new ConsumidorDeMensajesDeChatKafka(datos, notificaciones, cu80, transacciones);
        var enrutador = new EnrutadorDePush(
                new MensajeriaSimulada(),
                PROVEEDOR,
                new CanalesDePush(datos, transacciones),
                "AportaYa",
                "Tenés una novedad en la app.");
        lote = new CU83DespacharLote(
                datos,
                new EnvioRepositorio(),
                new ProveedorRepositorio(),
                outbox,
                RELOJ,
                70,
                Duration.ofMinutes(60),
                Duration.ofMinutes(2),
                Duration.ofSeconds(2),
                enrutador,
                transacciones,
                new RespaldoDeCanales(notificaciones, cu80, RELOJ));
    }

    private UUID destinatario;
    private String token;

    @BeforeEach
    void preparar() throws Exception {
        PROVEEDOR.reiniciar();
        // Otras clases del modulo limpian el catalogo entre pruebas: la semilla real se vuelve a aplicar (idempotente).
        Path semilla = Path.of(System.getProperty("user.dir"))
                .resolve("../../sql/60_semillas/31-plantillas-del-chat.sql")
                .normalize();
        dslFixtura.execute("SET search_path TO notificaciones, public");
        dslFixtura.execute(Files.readString(semilla, StandardCharsets.UTF_8));
        // El contenedor es compartido: otra clase pudo dejar PUSH_APP inactivo o con la salud baja.
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.proveedor_mensajeria
                    (id, codigo, nombre, canales_soportados, url_base, referencia_credenciales,
                     costo_por_mensaje, limite_mensajes_por_segundo, prioridad, activo, salud_porcentaje)
                VALUES (gen_random_uuid(), 'PUSH_APP', 'Push de la app', 'PUSH', 'https://push.test',
                        'secreto/ref', ?, 10, 1, true, 100)
                ON CONFLICT (codigo) DO UPDATE SET activo = true, salud_porcentaje = 100
                """,
                BigDecimal.ZERO);
        destinatario = usuario();
        token = "tok-sintetico-" + UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.canal_vinculado
                    (id, usuario_id, tipo, identificador, verificado, verificado_en, rebotes_consecutivos, estado)
                VALUES (gen_random_uuid(), ?, 'PUSH', ?, true, now(), 0, 'ACTIVO')
                """,
                destinatario,
                token);
    }

    private static UUID usuario() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                     estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Chat', 'Sintetico', ?, DATE '1990-01-01', 'ACTIVO', 'BASICO',
                        'es', 'America/La_Paz', now())
                """,
                id,
                "PSH-" + id.toString().substring(0, 8),
                "+5917" + (1_000_000 + Math.abs(id.hashCode() % 8_999_999)));
        return id;
    }

    private MensajeRecibido mensaje(UUID mensajeId) {
        return new MensajeRecibido(UUID.randomUUID(), mensajeId, "SOCIO", List.of(destinatario));
    }

    private void despacharCola() {
        ContextoSesion sistema = ContextoSesion.de(
                destinatario, "SISTEMA", new Traza(UUID.randomUUID().toString()));
        // Drena la particion: otras clases del modulo comparten el contenedor y pueden dejar envios en la cola.
        int vueltas = 0;
        while (vueltas++ < 100
                && lote.ejecutar(new EntradaLote("COMERCIAL", 50), sistema).tomados() > 0) {
            // hasta vaciarla
        }
        if (pushesA(token) == 0) {
            // Diagnostico si no salio nada: que quedo del aviso de este destinatario (solo ids y estados).
            System.out.println("DIAG notificacion="
                    + dslFixtura.fetch(
                            "SELECT estado, clave_deduplicacion FROM notificaciones.notificacion WHERE usuario_id = ?",
                            destinatario));
            System.out.println("DIAG envio="
                    + dslFixtura.fetch(
                            "SELECT canal, estado, codigo_error FROM notificaciones.envio_notificacion WHERE destinatario = ?",
                            token));
        }
    }

    private int pushesA(String t) {
        return (int) PROVEEDOR.tokens.stream().filter(t::equals).count();
    }

    private String estadoDelCanal() {
        return dslFixtura
                .fetchOne("SELECT estado FROM notificaciones.canal_vinculado WHERE identificador = ?", token)
                .get(0, String.class);
    }

    @Test
    @DisplayName("Escenario: un mensaje nuevo llega por push al destinatario, sin texto ni nombre")
    void llegaElPush() {
        assertThat(consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(UUID.randomUUID())))
                .isTrue();
        despacharCola();

        assertThat(pushesA(token)).isEqualTo(1);
        var aviso = PROVEEDOR.avisos.get(0);
        assertThat(aviso.titulo()).isEqualTo("AportaYa");
        assertThat(aviso.cuerpo()).isEqualTo("Tenés una novedad en la app.");
        assertThat(aviso.datos()).containsOnlyKeys("envioId", "ruta");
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
        assertThat(pushesA(token)).isEqualTo(1);
    }

    @Test
    @DisplayName("Escenario: el mismo mensaje republicado con otro event_id tampoco avisa dos veces")
    void duplicadoPorMensaje() {
        UUID mensajeId = UUID.randomUUID();
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(mensajeId));
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(mensajeId));
        despacharCola();
        assertThat(pushesA(token)).isEqualTo(1);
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
                token);
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(UUID.randomUUID()));
        despacharCola();
        assertThat(pushesA(token)).isZero();
    }

    @Test
    @DisplayName("Escenario: token invalido — el canal queda NO_ALCANZABLE y el siguiente mensaje ya no lo intenta")
    void tokenInvalido() {
        PROVEEDOR.responder.set(ProveedorDePush.Estado.TOKEN_INVALIDO);
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(UUID.randomUUID()));
        despacharCola();
        assertThat(pushesA(token)).isEqualTo(1);
        assertThat(estadoDelCanal()).isEqualTo("NO_ALCANZABLE");

        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(UUID.randomUUID()));
        for (int i = 0; i < MAX_INTENTOS + 2; i++) {
            RELOJ.adelantar(Duration.ofHours(2));
            despacharCola();
        }
        // El primer envio agota su tope (sin reintento infinito) y el segundo mensaje ni se encola por PUSH.
        assertThat(pushesA(token)).isLessThanOrEqualTo(MAX_INTENTOS);
        assertThat(dslFixtura.fetchCount(
                        DSL.table(DSL.name("notificaciones", "cola_envio")).as("c"),
                        DSL.field("c.envio_id")
                                .in(DSL.select(DSL.field("id"))
                                        .from(DSL.table(DSL.name("notificaciones", "envio_notificacion")))
                                        .where(DSL.field("destinatario").eq(token)))))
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
        assertThat(pushesA(token)).isEqualTo(MAX_INTENTOS);
        assertThat(estadoDelCanal()).isEqualTo("ACTIVO");
        assertThat(dslFixtura.fetchCount(
                        DSL.table(DSL.name("notificaciones", "cola_muerta")).as("m"),
                        DSL.field("m.envio_id")
                                .in(DSL.select(DSL.field("id"))
                                        .from(DSL.table(DSL.name("notificaciones", "envio_notificacion")))
                                        .where(DSL.field("destinatario").eq(token)))))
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
