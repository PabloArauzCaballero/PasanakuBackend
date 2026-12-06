package bo.aportaya.conversaciones.chat;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.chat.AccesoPorBase;
import bo.aportaya.conversaciones.aplicacion.chat.ArmadoDeVistas;
import bo.aportaya.conversaciones.aplicacion.chat.CU151IniciarConversacion;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos;
import bo.aportaya.conversaciones.aplicacion.chat.CU152EnviarMensaje;
import bo.aportaya.conversaciones.aplicacion.chat.CU154Reaccionar;
import bo.aportaya.conversaciones.aplicacion.chat.CU155Carpetas;
import bo.aportaya.conversaciones.aplicacion.chat.CU156BloqueoYPreferencias;
import bo.aportaya.conversaciones.aplicacion.chat.CU157BorrarMensaje;
import bo.aportaya.conversaciones.aplicacion.chat.CU158Denuncias;
import bo.aportaya.conversaciones.aplicacion.chat.FeedDeLaConversacion;
import bo.aportaya.conversaciones.aplicacion.chat.LimiteDeEnvio;
import bo.aportaya.conversaciones.aplicacion.chat.RetencionDelChat;
import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.infraestructura.chat.AdjuntoRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.CarpetaRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.ConversacionRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.DenunciaRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.EventosDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.MensajeRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.MiembrosDelSocioPorReplica;
import bo.aportaya.conversaciones.infraestructura.chat.NombresVisiblesProvisorios;
import bo.aportaya.conversaciones.infraestructura.chat.ParticipanteRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.conversaciones.infraestructura.chat.ReaccionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * El armado del chat contra PostgreSQL REAL (Testcontainers, esquema de {@code sql/}), con las piezas construidas a
 * mano. Publicidad es el DOBLE DECLARADO {@link SociosDeEnsayo}; los miembros del socio, la REPLICA real
 * {@code miembro_socio_chat} sembrada por la prueba (la Ola 2 todavia no publica su evento, L1-A6). Datos SINTETICOS.
 */
abstract class BaseDelChat {

    static DSLContext dsl;
    static DSLContext dslFixtura;
    static DataSourceTransactionManager transacciones;

    RelojDeEnsayo reloj;
    SociosDeEnsayo socios;
    TransaccionDelChat tx;
    ConversacionRepositorio conversaciones;
    ParticipanteRepositorio participantes;
    MensajeRepositorio mensajes;
    ReaccionRepositorio reacciones;
    AdjuntoRepositorio adjuntos;
    EventosDelChat eventos;
    MiembrosDelSocioPorReplica miembros;
    AccesoPorBase acceso;
    ArmadoDeVistas vistas;
    FeedDeLaConversacion feed;
    CU151IniciarConversacion cu151;
    LimiteDeEnvio limite;
    CU152EnviarMensaje cu152;
    AlmacenDeEnsayo almacen;
    CU152Adjuntos cuAdjuntos;
    CU154Reaccionar cu154;
    CU155Carpetas cu155;
    CU156BloqueoYPreferencias cu156;
    CU157BorrarMensaje cu157;
    CU158Denuncias cu158;
    RetencionDelChat retencion;

    @BeforeAll
    static void armarBase() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(fuente, SQLDialect.POSTGRES);
        transacciones = new DataSourceTransactionManager(fuente);
    }

    @BeforeEach
    void armarChat() {
        reloj = new RelojDeEnsayo();
        socios = new SociosDeEnsayo();
        tx = new TransaccionDelChat(new Datos(dsl), transacciones, reloj);
        conversaciones = new ConversacionRepositorio();
        participantes = new ParticipanteRepositorio();
        mensajes = new MensajeRepositorio();
        reacciones = new ReaccionRepositorio();
        adjuntos = new AdjuntoRepositorio();
        eventos = new EventosDelChat();
        miembros = new MiembrosDelSocioPorReplica(dsl, transacciones);
        acceso = new AccesoPorBase(dsl, conversaciones, miembros, transacciones);
        vistas = new ArmadoDeVistas(mensajes, reacciones, adjuntos, participantes, new NombresVisiblesProvisorios());
        feed = new FeedDeLaConversacion(conversaciones, mensajes, adjuntos, participantes, miembros, eventos, 730);
        limite = new LimiteDeEnvio(mensajes, adjuntos, 30, 10);
        cu151 = new CU151IniciarConversacion(
                tx, acceso, socios, conversaciones, participantes, mensajes, feed, eventos, limite, vistas);
        cu152 = new CU152EnviarMensaje(tx, acceso, mensajes, adjuntos, participantes, feed, limite, vistas);
        almacen = new AlmacenDeEnsayo();
        cuAdjuntos = new CU152Adjuntos(
                tx,
                acceso,
                adjuntos,
                mensajes,
                new RastroDeLecturas(),
                limite,
                AlmacenDeEnsayo.proveedor(almacen),
                10L * 1024 * 1024,
                5L * 1024 * 1024,
                Duration.ofMinutes(5),
                Duration.ofMinutes(5));
        cu154 = new CU154Reaccionar(tx, acceso, mensajes, reacciones, feed, vistas);
        cu155 = new CU155Carpetas(tx, acceso, new CarpetaRepositorio(), conversaciones, feed, vistas, 30);
        cu156 = new CU156BloqueoYPreferencias(tx, acceso, conversaciones, participantes, feed, vistas);
        cu157 = new CU157BorrarMensaje(tx, acceso, mensajes, feed, Duration.ofHours(1));
        retencion = new RetencionDelChat(
                tx, mensajes, adjuntos, AlmacenDeEnsayo.proveedor(almacen), 2, Duration.ofHours(24));
        cu158 = new CU158Denuncias(
                tx,
                acceso,
                mensajes,
                new DenunciaRepositorio(),
                conversaciones,
                feed,
                eventos,
                new RastroDeLecturas(),
                vistas);
    }

    static MensajeAEnviar texto(String texto) {
        return new MensajeAEnviar(UUID.randomUUID(), "TEXTO", texto, null, null, null, null);
    }

    /** Un texto de {@code autor} en la conversacion; devuelve su id. */
    UUID enviarTexto(UUID conversacion, UUID autor, String texto) {
        return cu152.enviarComo(conversacion, texto(texto), como(autor)).mensajeId();
    }

    // ------------------------------------------------------------------ apoyo

    static ContextoSesion como(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static final java.util.concurrent.atomic.AtomicLong TELEFONO =
            new java.util.concurrent.atomic.AtomicLong(70_000_000L + (System.nanoTime() % 9_000_000L));

    /** Una persona SINTETICA en identidad (las FK del chat apuntan a identidad.usuario). */
    static UUID usuario() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                estado, nivel_kyc, idioma, zona_horaria, fecha_registro) VALUES (?, ?, 'Chat', 'Prueba', ?,
                DATE '1990-01-01', 'ACTIVO', 'COMPLETO', 'es', 'America/La_Paz', now())""",
                id,
                "CHT-" + id.toString().substring(0, 8),
                "+591" + TELEFONO.incrementAndGet());
        return id;
    }

    /** Siembra la replica de miembros como lo haria el evento de la Ola 2. */
    void miembro(UUID socio, UUID usuario, RolDeSocio rol, boolean activo) {
        dslFixtura.execute(
                """
                INSERT INTO conversaciones.miembro_socio_chat (id, socio_comercial_id, usuario_id, rol, activo,
                version_origen, actualizado_en) VALUES (gen_random_uuid(), ?, ?, ?, ?, 1, now())""",
                socio,
                usuario,
                rol.name(),
                activo);
    }

    /** Una conversacion iniciada por {@code cliente} con un socio nuevo atendido por {@code atencion}. */
    UUID conversacion(UUID cliente, UUID atencion) {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        miembro(socio, atencion, RolDeSocio.ATENCION, true);
        return cu151.iniciar(socio, null, como(cliente)).conversacionId();
    }

    int eventos(UUID conversacion, String tipo) {
        return contar(
                "SELECT count(*) FROM conversaciones.evento_conversacion WHERE conversacion_id = ? AND tipo = ?",
                conversacion,
                tipo);
    }

    int contar(String consulta, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(consulta, parametros).get(0)).intValue();
    }

    OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
    }

    static String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }
}
