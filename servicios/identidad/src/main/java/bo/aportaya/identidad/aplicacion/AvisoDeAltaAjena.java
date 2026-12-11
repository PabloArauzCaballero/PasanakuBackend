package bo.aportaya.identidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * F1.L4.M13 · el aviso al DUENO de un dato cuando alguien intenta abrir una cuenta con el. Es lo que reemplaza al
 * «ya hay una cuenta con ese dato» que se le decia a quien escribia: a esa persona se le responde igual que si el dato
 * estuviera libre, y el que se entera es el dueno, por su canal verificado.
 *
 * <p>Sale como {@code identidad.aviso_de_acceso_solicitado} (mismo sobre v1 que los avisos de acceso; lo despacha
 * {@code notificaciones} por CORREO con la plantilla {@code ALTA_CON_TUS_DATOS_INTENTADA_CORREO}): solo el identificador
 * del dueno viaja, nunca el correo, el telefono ni el documento de nadie (90.2.1). Va por el outbox, en la misma
 * transaccion que la respuesta (98.3.3). Tope por persona y por dia, en {@code tope_de_consulta} (el mismo contador
 * persistente de la busqueda por telefono): si alguien repite el intento cien veces, el dueno recibe {@code tope} avisos y
 * no cien.
 */
public final class AvisoDeAltaAjena {

    static final String VERSION = "1";
    /** El NOMBRE del canal, no una direccion: la direccion la resuelve notificaciones (como en BitacoraDeCuenta). */
    static final String CANAL_DEL_AVISO = "CORREO";

    public static final String EVENTO_NOTIFICABLE = "ALTA_CON_TUS_DATOS_INTENTADA";
    static final String OPERACION_DEL_TOPE = "AVISO_ALTA_AJENA";

    private final Outbox outbox;
    private final Reloj reloj;
    private final int topePorDia;

    public AvisoDeAltaAjena(Outbox outbox, Reloj reloj, int topePorDia) {
        if (topePorDia < 1) {
            throw new IllegalStateException("aportaya.identidad.aviso-alta-ajena.tope-por-dia tiene que ser >= 1");
        }
        this.outbox = outbox;
        this.reloj = reloj;
        this.topePorDia = topePorDia;
    }

    /** @return {@code true} si el aviso salio; {@code false} si el dueno ya llego al tope del dia. */
    public boolean avisar(DSLContext dsl, UUID duenio, UUID correlacion) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var contada = Datos.comoSistema(
                dsl,
                () -> dsl.fetchOne(
                        """
                        INSERT INTO identidad.tope_de_consulta (usuario_id, operacion, ventana_desde, cantidad)
                        VALUES (?, ?, date_trunc('day', ?::timestamptz), 1)
                        ON CONFLICT (usuario_id, operacion, ventana_desde)
                        DO UPDATE SET cantidad = identidad.tope_de_consulta.cantidad + 1
                        WHERE identidad.tope_de_consulta.cantidad < ?
                        RETURNING cantidad
                        """,
                        duenio,
                        OPERACION_DEL_TOPE,
                        ahora,
                        topePorDia));
        if (contada == null) {
            return false;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "identidad.aviso_de_acceso_solicitado",
                        "usuario",
                        duenio,
                        Map.of(
                                "version",
                                VERSION,
                                "eventoNotificable",
                                EVENTO_NOTIFICABLE,
                                "eventoOrigen",
                                "identidad.alta_ajena_intentada",
                                "accion",
                                EVENTO_NOTIFICABLE,
                                "afectadoId",
                                duenio.toString(),
                                "canal",
                                CANAL_DEL_AVISO,
                                "destinatarios",
                                List.of(duenio.toString())),
                        correlacion));
        return true;
    }
}
