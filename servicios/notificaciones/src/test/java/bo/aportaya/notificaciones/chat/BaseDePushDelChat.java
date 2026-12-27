package bo.aportaya.notificaciones.chat;

import bo.aportaya.notificaciones.MedicionDePrueba;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.notificaciones.aplicacion.DespachoDeAviso;
import bo.aportaya.notificaciones.aplicacion.EncoladoDeEnvio;
import bo.aportaya.notificaciones.aplicacion.GestionarCanalPush;
import bo.aportaya.notificaciones.aplicacion.RespaldoDeCanales;
import bo.aportaya.notificaciones.consumo.ConsumidorDeMensajesDeChatKafka;
import bo.aportaya.notificaciones.consumo.ConsumidorDeMensajesDeChatKafka.MensajeRecibido;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.infraestructura.CanalPushRepositorio;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.PlantillaRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.notificaciones.infraestructura.push.CanalesDePush;
import bo.aportaya.notificaciones.infraestructura.push.EnrutadorDePush;
import bo.aportaya.notificaciones.infraestructura.push.HechoDelEnvio;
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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Armado de las pruebas del push del chat (Ola 3, L2) contra PostgreSQL real: CU-80 y CU-83 reales, la plantilla de la
 * SEMILLA 31 real y el proveedor push como DOBLE DECLARADO en tres niveles (regla 65; FCM/APNs no existen todavia, A4).
 */
abstract class BaseDePushDelChat {

    static final int MAX_INTENTOS = 3;

    static DSLContext dsl;
    static DSLContext dslFixtura;
    static ConsumidorDeMensajesDeChatKafka consumidor;
    static CU83DespacharLote lote;
    static GestionarCanalPush canalPush;
    static TransactionTemplate tx;
    static final RelojMovible RELOJ = new RelojMovible();
    static final ProveedorDoble PROVEEDOR = new ProveedorDoble();

    /** DOBLE DECLARADO de FCM/APNs: responde lo que la prueba le pida y guarda lo que recibio. */
    static final class ProveedorDoble implements ProveedorDePush {
        final List<String> tokens = new ArrayList<>();
        final List<AvisoPush> avisos = new ArrayList<>();
        final AtomicReference<Estado> responder = new AtomicReference<>(Estado.ENTREGADO);

        @Override
        public synchronized Entrega entregar(String tokenSintetico, String clave, AvisoPush aviso) {
            tokens.add(tokenSintetico);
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
        // Un año adelante: los envios de estas pruebas quedan con disponible_en en el futuro para cualquier otro
        // despachador del modulo que corra con el reloj real sobre el MISMO contenedor (DespachoDeLaCola de un
        // contexto de Spring cacheado, visto en la suite completa: «app=notificaciones-encendido»). Solo el lote de
        // esta prueba, con este reloj, los ve disponibles: sin carrera por la cola compartida.
        private final AtomicReference<Instant> ahora =
                new AtomicReference<>(Instant.now().plus(Duration.ofDays(365)).truncatedTo(ChronoUnit.MICROS));

        @Override
        public Instant ahora() {
            return ahora.get();
        }

        void adelantar(Duration cuanto) {
            ahora.updateAndGet(i -> i.plus(cuanto).truncatedTo(ChronoUnit.MICROS));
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
        consumidor = new ConsumidorDeMensajesDeChatKafka(datos, notificaciones, cu80, transacciones, 20);
        canalPush = new GestionarCanalPush(datos, new CanalPushRepositorio(), RELOJ);
        tx = new TransactionTemplate(transacciones);
        var enrutador = new EnrutadorDePush(
                new MensajeriaSimulada(),
                PROVEEDOR,
                new CanalesDePush(datos, transacciones),
                new HechoDelEnvio(datos, transacciones),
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
                new RespaldoDeCanales(notificaciones, cu80, RELOJ),
                MedicionDePrueba.nueva());
    }

    UUID destinatario;
    String tokenSintetico;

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
        tokenSintetico = "tok-sintetico-" + UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.canal_vinculado
                    (id, usuario_id, tipo, identificador, verificado, verificado_en, rebotes_consecutivos, estado)
                VALUES (gen_random_uuid(), ?, 'PUSH', ?, true, now(), 0, 'ACTIVO')
                """,
                destinatario,
                tokenSintetico);
    }

    static UUID usuario() {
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

    MensajeRecibido mensaje(UUID mensajeId) {
        return new MensajeRecibido(UUID.randomUUID(), mensajeId, "SOCIO", List.of(destinatario));
    }

    void despacharCola() {
        ContextoSesion sistema = ContextoSesion.de(
                destinatario, "SISTEMA", new Traza(UUID.randomUUID().toString()));
        // Drena la particion: otras clases del modulo comparten el contenedor y pueden dejar envios en la cola.
        int vueltas = 0;
        while (vueltas++ < 100
                && lote.ejecutar(new EntradaLote("COMERCIAL", 50), sistema).tomados() > 0) {
            // hasta vaciarla
        }
        if (pushesA(tokenSintetico) == 0) {
            // Diagnostico si no salio nada: que quedo del aviso de este destinatario (solo ids y estados).
            System.out.println("DIAG notificacion="
                    + dslFixtura.fetch(
                            "SELECT estado, clave_deduplicacion FROM notificaciones.notificacion WHERE usuario_id = ?",
                            destinatario));
            System.out.println("DIAG envio="
                    + dslFixtura.fetch(
                            "SELECT canal, estado, codigo_error FROM notificaciones.envio_notificacion WHERE destinatario = ?",
                            tokenSintetico));
        }
    }

    int pushesA(String t) {
        return (int) PROVEEDOR.tokens.stream().filter(t::equals).count();
    }

    String estadoDelCanal() {
        return dslFixtura
                .fetchOne("SELECT estado FROM notificaciones.canal_vinculado WHERE identificador = ?", tokenSintetico)
                .get(0, String.class);
    }
}
