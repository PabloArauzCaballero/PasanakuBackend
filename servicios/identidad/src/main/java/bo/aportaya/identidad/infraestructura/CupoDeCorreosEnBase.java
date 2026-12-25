package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.RepartoDeCorreos;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Motivo;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

/**
 * El contador comun de los correos que manda identidad (condicion 158). Una fila por lugar pedido; se cuentan las de las
 * ultimas 24 horas con un candado de base, asi dos replicas a la vez no se pasan.
 *
 * <p>El ingreso y las invitaciones piden el lugar en una transaccion propia y corta: el candado no puede quedar tomado
 * mientras el proveedor de correo contesta.
 */
@Repository
public class CupoDeCorreosEnBase implements CupoDeCorreos {

    static final Duration VENTANA = Duration.ofHours(24);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000158");
    private static final String[] EN_COMUN =
            RepartoDeCorreos.EN_COMUN.stream().map(Parte::name).toArray(String[]::new);
    private static final Set<String> APROBADAS = Set.of("ACTIVO", "SUSPENDIDO");
    private static final Logger LOG = LoggerFactory.getLogger(CupoDeCorreosEnBase.class);

    private static final String USO =
            """
            SELECT count(*)::int, NULL::timestamptz,
                   (count(*) FILTER (WHERE parte = ?))::int, min(reservado_en) FILTER (WHERE parte = ?),
                   (count(*) FILTER (WHERE parte = ? AND usuario_id = ?::uuid))::int,
                   min(reservado_en) FILTER (WHERE parte = ? AND usuario_id = ?::uuid),
                   (count(*) FILTER (WHERE parte = ? AND huella_de_red = ?))::int,
                   min(reservado_en) FILTER (WHERE parte = ? AND huella_de_red = ?),
                   (count(*) FILTER (WHERE parte = ANY (?)))::int, min(reservado_en) FILTER (WHERE parte = ANY (?)),
                   (count(*) FILTER (WHERE parte = 'SOCIO' AND negocio_id IS NOT DISTINCT FROM ?::uuid))::int,
                   min(reservado_en) FILTER (WHERE parte = 'SOCIO' AND negocio_id IS NOT DISTINCT FROM ?::uuid)
              FROM identidad.envio_de_correo
             WHERE reservado_en > ?::timestamptz AND devuelto_en IS NULL
            """;

    private final Datos datos;
    private final TransaccionAparte aparte;
    private final ProteccionDeVerificacionCorreo proteccion;
    private final RepartoDeCorreos reparto;
    private final UsuarioRepositorio usuarios;
    private final Ids ids;
    private final Reloj reloj;

    public CupoDeCorreosEnBase(
            Datos datos,
            TransaccionAparte aparte,
            ProteccionDeVerificacionCorreo proteccion,
            RepartoDeCorreos reparto,
            UsuarioRepositorio usuarios,
            Ids ids,
            Reloj reloj) {
        this.datos = datos;
        this.aparte = aparte;
        this.proteccion = proteccion;
        this.reparto = reparto;
        this.usuarios = usuarios;
        this.ids = ids;
        this.reloj = reloj;
    }

    /**
     * Pide el lugar dentro de la transaccion abierta: si esa revierte, el lugar vuelve. Quien la use NO manda el correo antes
     * del commit. {@code usuarioId} e {@code ip} pueden faltar.
     */
    public Lugar pedir(DSLContext dsl, Parte parte, UUID usuarioId, String ip) {
        return pedir(dsl, parte, usuarioId, ip, null);
    }

    private Lugar pedir(DSLContext dsl, Parte parte, UUID usuarioId, String ip, UUID negocioId) {
        return Datos.comoSistema(dsl, () -> {
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended('cupo-de-correos-de-identidad', 0))");
            OffsetDateTime ahora = ahora();
            String red = ip == null ? null : proteccion.huellaDeRed(ip);
            Record uso = dsl.fetchSingle(
                    USO,
                    parte.name(),
                    parte.name(),
                    parte.name(),
                    usuarioId,
                    parte.name(),
                    usuarioId,
                    parte.name(),
                    red,
                    parte.name(),
                    red,
                    EN_COMUN,
                    EN_COMUN,
                    negocioId,
                    negocioId,
                    ahora.minus(VENTANA));
            var rechazo = reparto.rechazo(
                    parte,
                    new RepartoDeCorreos.Uso(
                            cuantos(uso, 8), cuantos(uso, 2), cuantos(uso, 4), cuantos(uso, 6), cuantos(uso, 10)));
            if (rechazo.isPresent()) {
                return Lugar.lleno(rechazo.get(), seLibera(uso, rechazo.get()));
            }
            UUID reserva = ids.nuevo();
            dsl.execute(
                    """
                    INSERT INTO identidad.envio_de_correo (id, parte, usuario_id, huella_de_red, negocio_id, reservado_en)
                    VALUES (?, ?, ?, ?, ?, ?::timestamptz)
                    """,
                    reserva,
                    parte.name(),
                    usuarioId,
                    red,
                    negocioId,
                    ahora);
            avisarSiHaceFalta(parte, cuantos(uso, 0) + 1, cuantos(uso, 2) + 1);
            return Lugar.reservado(reserva);
        });
    }

    @Override
    public Lugar paraIngresar(UUID usuarioId, String ip) {
        return enPropia(dsl -> {
            boolean interno = Datos.comoSistema(
                    dsl, () -> usuarios.perfilDe(dsl, usuarioId).esOperador());
            return pedir(
                    dsl, interno ? Parte.INTERNO : Parte.INGRESO, usuarioId, interno ? null : red(dsl, usuarioId, ip));
        });
    }

    /** Solo una cuenta aprobada gasta de esa parte; la suspendida entra porque paga su cuota. Las demas usan la del ingreso. */
    @Override
    public Lugar paraConfirmarDinero(UUID usuarioId) {
        return enPropia(dsl -> {
            boolean aprobada = Datos.comoSistema(dsl, () -> usuarios.estadoDe(dsl, usuarioId))
                    .filter(APROBADAS::contains)
                    .isPresent();
            return pedir(
                    dsl,
                    aprobada ? Parte.DINERO : Parte.INGRESO,
                    usuarioId,
                    aprobada ? null : red(dsl, usuarioId, null));
        });
    }

    @Override
    public Lugar paraInvitar(UUID usuarioId) {
        return enPropia(dsl -> pedir(dsl, Parte.INTERNO, usuarioId, null));
    }

    @Override
    public Lugar paraInvitarDeSocio(UUID usuarioId, UUID negocioId) {
        return enPropia(dsl -> pedir(
                dsl,
                Parte.SOCIO,
                usuarioId,
                null,
                negocioId != null ? negocioId : Datos.comoSistema(dsl, () -> ultimoNegocioDe(dsl, usuarioId))));
    }

    /** La red del pedido o, con la sesion ya abierta, la del ultimo ingreso que salio bien. */
    private static String red(DSLContext dsl, UUID usuarioId, String ip) {
        return ip != null
                ? ip
                : Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                                """
                                SELECT host(ip_origen) FROM identidad.intento_autenticacion
                                 WHERE usuario_id = ? AND exitoso ORDER BY fecha_hora DESC, id LIMIT 1
                                """,
                                usuarioId)
                        .map(f -> f.get(0, String.class))
                        .orElse(null));
    }

    private static UUID ultimoNegocioDe(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT negocio_id FROM identidad.envio_de_correo
                         WHERE usuario_id = ? AND negocio_id IS NOT NULL ORDER BY reservado_en DESC LIMIT 1
                        """,
                        usuarioId)
                .map(f -> f.get(0, UUID.class))
                .orElse(null);
    }

    @Override
    public void devolver(UUID reserva, RuntimeException fallo) {
        if (reserva == null || pudoHaberSalido(fallo)) {
            return;
        }
        enPropia(dsl -> Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                        "UPDATE identidad.envio_de_correo SET devuelto_en = ?::timestamptz WHERE id = ? AND devuelto_en IS NULL",
                        ahora(),
                        reserva)));
    }

    /** Si el proveedor no contesto a tiempo no se sabe si lo mando: el lugar queda usado. */
    static boolean pudoHaberSalido(Throwable fallo) {
        for (Throwable causa = fallo; causa != null; causa = causa.getCause()) {
            if (causa instanceof SocketTimeoutException || causa instanceof HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private void avisarSiHaceFalta(Parte parte, int total, int deLaParte) {
        if (reparto.cruzaElAviso(total, reparto.total())) {
            LOG.warn("Cupo de envios de identidad: van {} de {} en 24 horas", total, reparto.total());
        }
        if (reparto.cruzaElAviso(deLaParte, reparto.de(parte))) {
            LOG.warn("Cupo de envios de {}: van {} de {} en 24 horas", parte, deLaParte, reparto.de(parte));
        }
    }

    private static int cuantos(Record uso, int columna) {
        return uso.get(columna, Integer.class);
    }

    private OffsetDateTime seLibera(Record uso, Motivo motivo) {
        int columna =
                switch (motivo) {
                    case PARTE -> 3;
                    case PERSONA -> 5;
                    case RED -> 7;
                    case COMUN -> 9;
                    case NEGOCIO -> 11;
                };
        return uso.get(columna, OffsetDateTime.class).plus(VENTANA);
    }

    private <T> T enPropia(Function<DSLContext, T> trabajo) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        return aparte.en(() -> datos.conContexto(ctx, trabajo));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
