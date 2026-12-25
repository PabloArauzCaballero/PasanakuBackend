package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.SalidaLote;
import bo.aportaya.notificaciones.aplicacion.RespaldoDeCanales;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.notificaciones.infraestructura.correo.ContenidoDelEnvio;
import bo.aportaya.notificaciones.infraestructura.correo.CorreoPorGmail;
import bo.aportaya.notificaciones.infraestructura.correo.EnrutadorDeCorreo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * L4 · CU-83 end to end with the REAL e-mail chain: a CORREO envio in {@code cola_envio} (real PostgreSQL), routed to
 * {@code CORREO_GMAIL_API} by {@link ProveedorRepositorio} with the environment switch, read by
 * {@link ContenidoDelEnvio} and sent by {@link CorreoPorGmail} to a local HTTP DOUBLE of Gmail (rule 65: no real
 * credentials here). Correct, boundary (switch off; other channel) and invalid (Gmail down, then retried with the same
 * Message-ID). Synthetic data only.
 */
class CU83CorreoPorGmailTest extends BaseDeNotificaciones {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final BigDecimal GRATIS = new BigDecimal("0.00");
    private static final String DESTINO = "persona.sintetica@ejemplo.invalid";

    private HttpServer gmailDoble;
    private final List<String> mensajes = new CopyOnWriteArrayList<>();
    private volatile int estadoDelEnvio = 200;

    @BeforeEach
    void levantarGmail() throws IOException {
        adaptador.reiniciar();
        gmailDoble = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        gmailDoble.createContext("/token", e -> responder(e, 200, "{\"access_token\":\"a\",\"expires_in\":3599}"));
        gmailDoble.createContext("/gmail/v1/users/me/messages/send", e -> {
            String raw = JSON.readTree(e.getRequestBody()).path("raw").asText();
            mensajes.add(new String(Base64.getUrlDecoder().decode(raw), StandardCharsets.UTF_8));
            responder(e, estadoDelEnvio, estadoDelEnvio == 200 ? "{\"id\":\"gmail-" + mensajes.size() + "\"}" : "{}");
        });
        gmailDoble.start();
    }

    @AfterEach
    void bajar() {
        gmailDoble.stop(0);
        fixtura.limpiar();
    }

    /** A CU-83 wired like production: push is not involved, so the e-mail router sits right in front of the spy. */
    private CU83DespacharLote lote(boolean correoHabilitado) {
        var contenedor = BaseDePrueba.contenedor();
        var fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        var gestor = new DataSourceTransactionManager(fuente);
        var datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        String base = "http://127.0.0.1:" + gmailDoble.getAddress().getPort();
        var gmail = new CorreoPorGmail(
                base,
                base + "/token",
                "cliente",
                "secreto",
                "refresco",
                "avisos@aportaya.example",
                Duration.ofSeconds(1),
                Clock.systemUTC());
        var enrutador = new EnrutadorDeCorreo(adaptador, Optional.of(gmail), new ContenidoDelEnvio(datos, gestor));
        var notificaciones = new NotificacionRepositorio();
        return new CU83DespacharLote(
                datos,
                new EnvioRepositorio(),
                new ProveedorRepositorio(correoHabilitado),
                new Outbox("notificaciones"),
                Reloj.delSistema(),
                UMBRAL_DE_SALUD,
                Duration.ofMinutes(60),
                Duration.ofMinutes(2),
                Duration.ofSeconds(2),
                enrutador,
                gestor,
                new RespaldoDeCanales(notificaciones, despachoCU, Reloj.delSistema()),
                MedicionDePrueba.nueva());
    }

    /** An envio ready to go, with its queue row; the catalog row is seeded INACTIVE, as in the real catalog. */
    private UUID envioEnCola(String canal, UUID proveedorId, String cuerpo) {
        UUID evento = fixtura.evento(
                "correo.prueba." + UUID.randomUUID().toString().substring(0, 8), "SEGURIDAD", true, "ALTA");
        UUID version = fixtura.plantilla("PL-" + UUID.randomUUID().toString().substring(0, 6), evento, canal, cuerpo);
        dslFixtura.execute(
                "UPDATE notificaciones.version_plantilla SET asunto = 'Aviso de AportaYa — seguridad' WHERE id = ?",
                version);
        UUID notificacion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.notificacion
                    (id, usuario_id, evento_id, prioridad, contexto, clave_deduplicacion, estado,
                     programada_para, creada_en, correlation_id)
                VALUES (?, ?, ?, 'ALTA', '{}'::jsonb, ?, 'EN_COLA', now(), now(), gen_random_uuid())
                """,
                notificacion,
                fixtura.usuario(),
                evento,
                "dedupe-" + notificacion);
        UUID envio = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.envio_notificacion
                    (id, notificacion_id, proveedor_id, version_plantilla_id, canal, destinatario,
                     clave_idempotencia, encolado_en, contenido_enviado, estado, orden, intentos,
                     max_intentos, costo, moneda)
                VALUES (?, ?, ?, ?, ?, ?, ?, now(), ?, 'PENDIENTE', 1, 0, 3, 0.00, 'BOB')
                """,
                envio,
                notificacion,
                proveedorId,
                version,
                canal,
                "CORREO".equals(canal) ? DESTINO : "app:destino",
                "idem-" + envio,
                cuerpo);
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.cola_envio (id, envio_id, particion, disponible_en, intentos)
                VALUES (gen_random_uuid(), ?, 'OBLIGATORIO', now() - interval '1 minute', 0)
                """,
                envio);
        return envio;
    }

    private SalidaLote despachar(CU83DespacharLote lote) {
        ContextoSesion ctx = contexto();
        return lote.ejecutar(new EntradaLote("OBLIGATORIO", 10), ctx);
    }

    @Test
    @DisplayName(
            "Dado un envio CORREO con proveedor Gmail configurado · Cuando se despacha · Entonces queda ENVIADO con el id de Gmail, el asunto y el contenido de la plantilla")
    void correcto() {
        UUID gmail = fixtura.proveedor(EnrutadorDeCorreo.PROVEEDOR, "CORREO", 4, GRATIS, 100, false);
        UUID envio = envioEnCola("CORREO", gmail, "Se inició sesión en tu cuenta. Si no fuiste vos, avisanos.");

        SalidaLote salida = despachar(lote(true));

        assertThat(salida.detalle()).singleElement().satisfies(d -> {
            assertThat(d.proveedorCodigo()).isEqualTo(EnrutadorDeCorreo.PROVEEDOR);
            assertThat(d.estado()).isEqualTo("ENVIADO");
        });
        assertThat(mensajes).singleElement().satisfies(mime -> {
            assertThat(mime).contains("To: " + DESTINO + "\r\n");
            assertThat(asunto(mime)).isEqualTo("Aviso de AportaYa — seguridad");
            assertThat(cuerpo(mime)).isEqualTo("Se inició sesión en tu cuenta. Si no fuiste vos, avisanos.");
        });
        assertThat(dsl.fetchOne(
                                "SELECT estado || '|' || id_mensaje_proveedor FROM notificaciones.envio_notificacion WHERE id = ?",
                                envio)
                        .get(0, String.class))
                .isEqualTo("ENVIADO|gmail-1");
        assertThat(adaptador.enviados).as("el simulador no lo vio").isEmpty();
    }

    @Test
    @DisplayName(
            "Dado el proveedor de correo simulado · Cuando se intenta enrutar por la fila Gmail · Entonces queda en cola muerta SIN_PROVEEDOR_PARA_CANAL y Gmail no recibe nada")
    void sinLaVariableNoEnruta() {
        UUID gmail = fixtura.proveedor(EnrutadorDeCorreo.PROVEEDOR, "CORREO", 4, GRATIS, 100, false);
        envioEnCola("CORREO", gmail, "hola");

        SalidaLote salida = despachar(lote(false));

        assertThat(salida.detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("COLA_MUERTA"));
        assertThat(mensajes).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado Gmail configurado y un envio IN_APP · Cuando se despacha · Entonces usa el adaptador anterior sin llamar a Gmail")
    void otroCanalNoTocaGmail() {
        UUID bandeja = fixtura.proveedor("BANDEJA_PRUEBA", "IN_APP", 1, GRATIS, 100, true);
        envioEnCola("IN_APP", bandeja, "hola");

        SalidaLote salida = despachar(lote(true));

        assertThat(salida.detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("ENVIADO"));
        assertThat(adaptador.enviados).singleElement().satisfies(e -> assertThat(e)
                .startsWith("BANDEJA_PRUEBA:"));
        assertThat(mensajes).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un rechazo 503 de Gmail · Cuando se reintenta el envio · Entonces conserva el mismo Message-ID y supera PROVEEDOR_NO_DISPONIBLE")
    void gmailCaidoYReintento() {
        UUID gmail = fixtura.proveedor(EnrutadorDeCorreo.PROVEEDOR, "CORREO", 4, GRATIS, 100, false);
        UUID envio = envioEnCola("CORREO", gmail, "hola");
        CU83DespacharLote lote = lote(true);

        estadoDelEnvio = 503;
        assertThat(despachar(lote).detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("EN_COLA"));
        assertThat(dsl.fetchOne(
                                "SELECT estado || '|' || codigo_error FROM notificaciones.envio_notificacion WHERE id = ?",
                                envio)
                        .get(0, String.class))
                .isEqualTo("PENDIENTE|PROVEEDOR_NO_DISPONIBLE");

        // The backoff moved it to the future; bring it back to now to exercise the retry.
        dslFixtura.execute(
                "UPDATE notificaciones.cola_envio SET disponible_en = now() - interval '1 minute', bloqueada_hasta = NULL WHERE envio_id = ?",
                envio);
        estadoDelEnvio = 200;
        assertThat(despachar(lote).detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("ENVIADO"));

        assertThat(mensajes).hasSize(2);
        assertThat(idDelMensaje(mensajes.get(0))).isEqualTo(idDelMensaje(mensajes.get(1)));
    }

    private static String asunto(String mime) {
        String linea =
                mime.lines().filter(l -> l.startsWith("Subject: ")).findFirst().orElseThrow();
        String b64 = linea.substring("Subject: =?UTF-8?B?".length(), linea.length() - 2);
        return new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
    }

    private static String cuerpo(String mime) {
        return new String(
                Base64.getMimeDecoder().decode(mime.substring(mime.indexOf("\r\n\r\n") + 4)), StandardCharsets.UTF_8);
    }

    private static String idDelMensaje(String mime) {
        return mime.lines()
                .filter(l -> l.startsWith("Message-ID: "))
                .findFirst()
                .orElseThrow();
    }

    private static void responder(HttpExchange e, int estado, String cuerpo) throws IOException {
        byte[] b = cuerpo.getBytes(StandardCharsets.UTF_8);
        e.sendResponseHeaders(estado, b.length);
        e.getResponseBody().write(b);
        e.close();
    }
}
