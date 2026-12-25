package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.SalidaLote;
import bo.aportaya.notificaciones.aplicacion.RespaldoDeCanales;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.notificaciones.infraestructura.correo.ContenidoDelEnvio;
import bo.aportaya.notificaciones.infraestructura.correo.CorreoPorGmail;
import bo.aportaya.notificaciones.infraestructura.correo.CupoDeCorreo;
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
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/** CU-83 con la cadena REAL de correo contra PostgreSQL y un doble HTTP local de Gmail. Solo datos sinteticos. */
abstract class BaseDeCorreoPorGmail extends BaseDeNotificaciones {

    private static final ObjectMapper JSON = new ObjectMapper();
    protected static final BigDecimal GRATIS = new BigDecimal("0.00");
    protected static final String DESTINO = "persona.sintetica@ejemplo.invalid";

    private HttpServer gmailDoble;
    protected final List<String> mensajes = new CopyOnWriteArrayList<>();
    protected volatile int estadoDelEnvio = 200;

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
    protected CU83DespacharLote lote(boolean correoHabilitado) {
        return lote(correoHabilitado, 500, 200);
    }

    protected CU83DespacharLote lote(boolean correoHabilitado, int tope, int reservado) {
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
        var enrutador = new EnrutadorDeCorreo(
                adaptador,
                Optional.of(gmail),
                new ContenidoDelEnvio(datos, gestor),
                new CupoDeCorreo(datos, gestor, Reloj.delSistema(), tope, reservado, 70));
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
                new RespaldoDeCanales(notificaciones, despachoCU, Reloj.delSistema()));
    }

    /** The same envio for a notice of another category: the seed is SEGURIDAD. */
    protected UUID envioDeCategoria(String categoria, UUID proveedorId) {
        UUID envio = envioEnCola("CORREO", proveedorId, "hola");
        dslFixtura.execute(
                """
                UPDATE notificaciones.evento_notificable SET categoria = ?
                 WHERE id = (SELECT n.evento_id FROM notificaciones.notificacion n
                               JOIN notificaciones.envio_notificacion e ON e.notificacion_id = n.id WHERE e.id = ?)
                """,
                categoria,
                envio);
        return envio;
    }

    protected String enCola(UUID envio) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT e.estado || '|' || coalesce(e.codigo_error, '') || '|' || c.intentos || '|'
                            || (c.disponible_en > now() + interval '5 minutes')
                          FROM notificaciones.envio_notificacion e JOIN notificaciones.cola_envio c ON c.envio_id = e.id
                         WHERE e.id = ?
                        """,
                        envio)
                .get(0, String.class);
    }

    /** An envio ready to go, with its queue row; the catalog row is seeded INACTIVE, as in the real catalog. */
    protected UUID envioEnCola(String canal, UUID proveedorId, String cuerpo) {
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

    protected SalidaLote despachar(CU83DespacharLote lote) {
        ContextoSesion ctx = contexto();
        return lote.ejecutar(new EntradaLote("OBLIGATORIO", 10), ctx);
    }

    protected static String asunto(String mime) {
        String linea =
                mime.lines().filter(l -> l.startsWith("Subject: ")).findFirst().orElseThrow();
        String b64 = linea.substring("Subject: =?UTF-8?B?".length(), linea.length() - 2);
        return new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
    }

    protected static String cuerpo(String mime) {
        return new String(
                Base64.getMimeDecoder().decode(mime.substring(mime.indexOf("\r\n\r\n") + 4)), StandardCharsets.UTF_8);
    }

    protected static String idDelMensaje(String mime) {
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
