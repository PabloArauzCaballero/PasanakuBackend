package bo.aportaya.notificaciones.campanas;

import bo.aportaya.notificaciones.aplicacion.CU180GestionarCampanaPush;
import bo.aportaya.notificaciones.aplicacion.CU181EnviarCampanaPush;
import bo.aportaya.notificaciones.aplicacion.CU182MedirCampanaPush;
import bo.aportaya.notificaciones.aplicacion.CU182MedirCampanaPush.Medida;
import bo.aportaya.notificaciones.aplicacion.CampanaEnBandeja;
import bo.aportaya.notificaciones.dominio.campanas.Campana;
import bo.aportaya.notificaciones.dominio.campanas.Contenido;
import bo.aportaya.notificaciones.dominio.campanas.TextoDeCampana;
import bo.aportaya.notificaciones.dominio.puertos.PermisosDeAvisosComerciales;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.infraestructura.BandejaRepositorio;
import bo.aportaya.notificaciones.infraestructura.CampanaPushRepositorio;
import bo.aportaya.notificaciones.infraestructura.DestinatarioDeCampanaRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.PermisoDeMarketingRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.notificaciones.infraestructura.push.CanalesDePush;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * Campanas push contra PostgreSQL real, con cada conexion como {@code svc_notificaciones}. FCM/APNs es un DOBLE
 * DECLARADO en tres niveles (regla 65): acepta, rechaza el telefono o no contesta. Personas y telefonos SINTETICOS.
 */
abstract class BaseDeCampanas {

    /** Viernes 25 de diciembre de 2026, 12:00 en La Paz: fuera del descanso. */
    static final Instant MEDIODIA = Instant.parse("2026-12-25T16:00:00Z");

    static final class RelojMovible implements Reloj {
        final AtomicReference<Instant> ahora = new AtomicReference<>(MEDIODIA);

        @Override
        public Instant ahora() {
            return ahora.get();
        }

        void adelantar(Duration cuanto) {
            ahora.updateAndGet(i -> i.plus(cuanto));
        }
    }

    static final class ProveedorDoble implements ProveedorDePush {
        final List<String> telefonos = new CopyOnWriteArrayList<>();
        final List<String> claves = new CopyOnWriteArrayList<>();
        final List<AvisoPush> avisos = new CopyOnWriteArrayList<>();
        volatile Function<String, Entrega> responder = t -> Entrega.entregado("doble-" + t);

        @Override
        public Entrega entregar(String telefono, String clave, AvisoPush aviso) {
            telefonos.add(telefono);
            claves.add(clave);
            avisos.add(aviso);
            return responder.apply(telefono);
        }
    }

    /** identidad, DOBLE DECLARADO (regla 65): lo permiten todas, algunas lo retiraron, o no contesta. */
    static final class DuenoDelPermiso implements PermisosDeAvisosComerciales {
        final Set<UUID> retiraron = ConcurrentHashMap.newKeySet();
        final AtomicInteger consultas = new AtomicInteger();
        volatile RuntimeException caida;

        @Override
        public Set<UUID> vigentes(Set<UUID> personas, UUID correlacion) {
            consultas.incrementAndGet();
            if (caida != null) {
                throw caida;
            }
            return personas.stream().filter(p -> !retiraron.contains(p)).collect(Collectors.toSet());
        }
    }

    final RelojMovible reloj = new RelojMovible();
    final DuenoDelPermiso dueno = new DuenoDelPermiso();
    final ProveedorDoble proveedor = new ProveedorDoble();
    final CampanaPushRepositorio campanas = new CampanaPushRepositorio();
    final DestinatarioDeCampanaRepositorio destinatarios = new DestinatarioDeCampanaRepositorio();

    DSLContext fixtura;
    Datos datos;
    DataSourceTransactionManager transacciones;
    CU180GestionarCampanaPush gestion;
    CU181EnviarCampanaPush envio;
    CU182MedirCampanaPush medicion;
    ContextoSesion autora;
    ContextoSesion revisor;

    @BeforeEach
    void armar() {
        fixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        DataSource servicio = ComoElServicio.conRol("svc_notificaciones");
        transacciones = new DataSourceTransactionManager(servicio);
        datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(servicio), SQLDialect.POSTGRES));
        fixtura.execute("TRUNCATE notificaciones.destinatario_campana, notificaciones.campana_push,"
                + " notificaciones.permiso_marketing"
                + ", notificaciones.politica_marketing, notificaciones.propuesta_politica_marketing CASCADE");
        fixtura.execute("DELETE FROM notificaciones.canal_vinculado WHERE identificador LIKE 'tel-campana-%'");
        catalogo("AVISO_COMERCIAL", "COMERCIAL");
        politica(2);
        gestion = new CU180GestionarCampanaPush(
                datos,
                transacciones,
                campanas,
                destinatarios,
                new NotificacionRepositorio(),
                proveedor,
                new Outbox("notificaciones"),
                reloj);
        envio = replica();
        medicion = new CU182MedirCampanaPush(datos, transacciones, campanas, destinatarios, reloj);
        autora = operador();
        revisor = operador();
    }

    CU181EnviarCampanaPush replica() {
        return new CU181EnviarCampanaPush(
                datos,
                transacciones,
                campanas,
                destinatarios,
                dueno,
                proveedor,
                new CanalesDePush(datos, transacciones),
                new CampanaEnBandeja(
                        new NotificacionRepositorio(), new BandejaRepositorio(), new SupresionRepositorio()),
                reloj,
                Duration.ofMinutes(6),
                3);
    }

    /** El hecho del catalogo, como lo deja la semilla. */
    UUID catalogo(String tipo, String categoria) {
        fixtura.execute(
                """
                INSERT INTO notificaciones.evento_notificable
                    (tipo, descripcion, categoria, es_obligatorio, prioridad, es_transaccional, permite_agrupacion,
                     ventana_deduplicacion_min, canales_permitidos, cadena_respaldo, activo)
                VALUES (?, 'Hecho de prueba', ?, false, 'BAJA', false, false, 0, 'IN_APP', 'IN_APP', true)
                ON CONFLICT DO NOTHING
                """,
                tipo,
                categoria);
        return (UUID) fixtura.fetchValue("SELECT id FROM notificaciones.evento_notificable WHERE tipo = ?", tipo);
    }

    /** La primera y unica: la base no deja agregar otra sin una propuesta aprobada (R-NOT-10). */
    void politica(int maximo) {
        fixtura.execute("TRUNCATE notificaciones.politica_marketing");
        fixtura.execute(
                """
                INSERT INTO notificaciones.politica_marketing
                    (id, descanso_desde, descanso_hasta, maximo_envios, ventana_dias, provisoria, vigente_desde)
                VALUES (gen_random_uuid(), '20:00', '09:00', ?, 7, true,
                        timestamptz '2026-01-01' + make_interval(secs => ?))
                """,
                (short) maximo,
                maximo);
    }

    ContextoSesion operador() {
        return ContextoSesion.de(
                persona(), "OPERADOR", new Traza(UUID.randomUUID().toString()));
    }

    UUID persona() {
        UUID id = UUID.randomUUID();
        fixtura.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento, estado, nivel_kyc, idioma,
                     zona_horaria, fecha_registro)
                VALUES (?, ?, 'Campana', 'Sintetica', ?, DATE '1990-01-01', 'ACTIVO', 'BASICO', 'es', 'America/La_Paz', now())
                """,
                id,
                "CMP-" + SufijoUnico.nuevo(),
                "+591" + (6_000_000_000L + Math.abs(id.getMostSignificantBits() % 999_999_999L)));
        return id;
    }

    String telefono(UUID persona, String plataforma) {
        String t = "tel-campana-" + persona;
        fixtura.execute(
                """
                INSERT INTO notificaciones.canal_vinculado
                    (id, usuario_id, tipo, identificador, verificado, verificado_en, rebotes_consecutivos, estado, plataforma)
                VALUES (gen_random_uuid(), ?, 'PUSH', ?, true, now(), 0, 'ACTIVO', ?)
                """,
                persona,
                t,
                plataforma);
        return t;
    }

    void permiso(UUID persona, boolean otorgado, Instant cuando) {
        en(dsl -> new PermisoDeMarketingRepositorio()
                .aplicar(dsl, persona, "PUSH", otorgado, "v1", cuando.atOffset(java.time.ZoneOffset.UTC)));
    }

    /** Alguien que acepto avisos comerciales y tiene un telefono Android. */
    UUID alcanzable() {
        UUID p = persona();
        telefono(p, "ANDROID");
        permiso(p, true, MEDIODIA.minusSeconds(3600));
        return p;
    }

    <R> R en(Function<DSLContext, R> paso) {
        ContextoSesion sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return new org.springframework.transaction.support.TransactionTemplate(transacciones)
                .execute(t -> datos.conContexto(sistema, paso::apply));
    }

    static Contenido contenido(String publico, OffsetDateTime cuando) {
        return new Contenido(
                "Novedades",
                new TextoDeCampana("Hay ofertas nuevas", "Miralas en la app.", "/pasanaku"),
                publico,
                "INFORMAR",
                cuando);
    }

    Campana aprobada(Contenido c) {
        Campana nueva = gestion.crear(c, UUID.randomUUID(), autora);
        gestion.pedirAprobacion(nueva.id(), autora);
        return gestion.aprobar(nueva.id(), nueva.edicion(), revisor);
    }

    int cuantos(UUID campana, String estado) {
        return fixtura.fetchCount(
                DSL.table(DSL.name("notificaciones", "destinatario_campana")),
                DSL.field("campana_id", UUID.class)
                        .eq(campana)
                        .and(DSL.field("estado", String.class).eq(estado)));
    }

    String motivoDe(UUID campana) {
        return (String) fixtura.fetchValue(
                "SELECT motivo FROM notificaciones.destinatario_campana WHERE campana_id = ?", campana);
    }

    Optional<Integer> medida(UUID campana, String codigo) {
        return medicion.resultados(campana, autora).stream()
                .filter(m -> m.codigo().equals(codigo))
                .map(Medida::valor)
                .findFirst()
                .orElseThrow();
    }

    static ContextoSesion sesionDe(UUID persona) {
        return ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }
}
