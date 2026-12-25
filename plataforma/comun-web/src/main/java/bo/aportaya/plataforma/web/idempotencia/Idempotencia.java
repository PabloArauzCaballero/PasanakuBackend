package bo.aportaya.plataforma.web.idempotencia;

import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.impl.DSL;

/**
 * Reintentar tiene que ser seguro. La clave se valida ANTES de escribir.
 *
 * <p>El orden importa y es el error mas comun de esta capa: validar despues del
 * {@code INSERT} significa que el segundo intento ya escribio antes de descubrir que
 * era el segundo.
 *
 * <p>La deteccion no se apoya SOLO en un {@code SELECT} previo sino en la clave unica
 * de la tabla (ADR-046): entre dos peticiones simultaneas para la misma identidad, el
 * {@code SELECT} de las dos dice «no existe» y las dos intentan escribir; solo el
 * indice unico {@code (usuario_id, clave_idempotencia, operacion)} decide cual gana.
 *
 * <p>La identidad completa es esas tres columnas, nunca solo la clave (H1.S1.M3): dos
 * usuarios pueden mandar la misma clave sin pisarse, y la misma clave sirve para dos
 * operaciones distintas del mismo hecho.
 */
public final class Idempotencia {

    /**
     * Vigencia por omision, para quien construye sin pasar la propia (pruebas, sobre todo).
     * En produccion la fija {@code ConfiguracionComunWeb} desde {@code
     * aportaya.idempotencia.vigencia} (default {@code PT24H} en la plantilla) — H1.S2.M1.
     */
    private static final Duration VIGENCIA_POR_DEFECTO = Duration.ofDays(1);

    /** El valor de reserva, antes de que {@link #guardarRespuesta} escriba la respuesta real. */
    private static final short CODIGO_RESERVA = 202;

    private static final String CUERPO_RESERVA = "{}";

    /** Una respuesta guardada con este codigo o mas no se repite: no es un exito que replayar. */
    private static final short CODIGO_HTTP_SERVIDOR = 500;

    /** Marca de «reserva soltada»: transitoria (>= 500), cabe en el CHECK de la tabla (100..599). */
    private static final int CODIGO_LIBERADA = 599;

    private final String esquema;
    private final Reloj reloj;
    private final Duration vigencia;

    public Idempotencia(String esquema) {
        this(esquema, Reloj.delSistema(), VIGENCIA_POR_DEFECTO);
    }

    public Idempotencia(String esquema, Reloj reloj) {
        this(esquema, reloj, VIGENCIA_POR_DEFECTO);
    }

    public Idempotencia(String esquema, Reloj reloj, Duration vigencia) {
        this.esquema = Objects.requireNonNull(esquema, "esquema");
        this.reloj = Objects.requireNonNull(reloj, "reloj");
        this.vigencia = Objects.requireNonNull(vigencia, "vigencia");
    }

    /**
     * Reserva la clave para {@code (usuario, operacion, clave)} y devuelve su TESTIGO: quien lo tiene es el dueno de la
     * reserva, y sin el no se guarda ni se suelta nada. Si ya habia una reserva
     * vigente con el MISMO cuerpo, lanza {@link OperacionRepetida} con la respuesta
     * original (si ya esta finalizada) o {@link IdempotenciaEnProceso} (si todavia no).
     * Si habia una con OTRO cuerpo, lanza {@link IdempotenciaConflicto}. Si la reserva
     * previa vencio, o si guardaba una respuesta transitoria ({@code >= 500}, que no
     * cuenta como exito para replayar), se reutiliza la fila para esta reserva nueva.
     */
    public UUID exigirNueva(
            DSLContext dsl, ContextoSesion ctx, String operacion, ClaveIdempotencia clave, String hashSolicitud) {
        return reservar(dsl, ctx, operacion, clave, hashSolicitud, Optional.empty());
    }

    /**
     * Igual, pero mientras no haya respuesta la reserva dura {@code enProceso}: si el proceso muere a mitad, un reintento
     * del mismo pedido la retoma pasado ese plazo. El anterior puede seguir vivo, asi que solo es para operaciones que
     * aguantan correr dos veces A LA VEZ con un solo efecto. Ese plazo lo mide el reloj de la base, no el de cada
     * instancia, y otro cuerpo con la misma clave sigue siendo un conflicto aunque la reserva haya vencido.
     */
    public UUID exigirRetomable(
            DSLContext dsl,
            ContextoSesion ctx,
            String operacion,
            ClaveIdempotencia clave,
            String hashSolicitud,
            Duration enProceso) {
        return reservar(dsl, ctx, operacion, clave, hashSolicitud, Optional.of(enProceso));
    }

    private UUID reservar(
            DSLContext dsl,
            ContextoSesion ctx,
            String operacion,
            ClaveIdempotencia clave,
            String hashSolicitud,
            Optional<Duration> enProceso) {
        Instant ahora = reloj.ahora();
        Record previa = previa(dsl, ctx, operacion, clave);
        if (previa != null) {
            return resolverExistente(dsl, hashSolicitud, ahora, enProceso, previa);
        }

        UUID testigo = UUID.randomUUID();
        int filas = dsl.insertInto(tabla())
                .columns(
                        DSL.field("id"),
                        DSL.field("usuario_id"),
                        DSL.field("operacion"),
                        DSL.field("clave_idempotencia"),
                        DSL.field("hash_solicitud"),
                        DSL.field("codigo_http"),
                        DSL.field("cuerpo_respuesta"),
                        DSL.field("registrada_en"),
                        DSL.field("expira_en"))
                .values(
                        DSL.val(testigo),
                        DSL.val(ctx.usuarioId()),
                        DSL.val(operacion),
                        DSL.val(clave.valor()),
                        DSL.val(hashSolicitud),
                        DSL.val(CODIGO_RESERVA),
                        DSL.val(JSONB.valueOf(CUERPO_RESERVA)),
                        registrada(ahora, enProceso),
                        vence(ahora, enProceso))
                .onConflictDoNothing()
                .execute();

        if (filas == 0) {
            // Otra peticion gano la carrera entre el SELECT y este INSERT: exactamente la
            // misma situacion que encontrar la reserva en el SELECT de arriba.
            throw new IdempotenciaEnProceso();
        }
        return testigo;
    }

    private UUID resolverExistente(
            DSLContext dsl, String hashSolicitud, Instant ahora, Optional<Duration> enProceso, Record previa) {
        short codigoPrevio = previa.get("codigo_http", Short.class);
        boolean mismoHash = hashSolicitud.equals(previa.get("hash_solicitud", String.class));
        boolean retomable = enProceso.isPresent() && sinRespuesta(previa);
        boolean expirada = retomable
                ? previa.get("vencida_en_la_base", Boolean.class)
                : previa.get("expira_en", OffsetDateTime.class).toInstant().isBefore(ahora);

        if (retomable && !mismoHash) {
            throw new IdempotenciaConflicto();
        }
        if (expirada || codigoPrevio >= CODIGO_HTTP_SERVIDOR) {
            return tomar(dsl, hashSolicitud, ahora, enProceso, previa);
        }
        if (!mismoHash) {
            throw new IdempotenciaConflicto();
        }
        throw comoQuedo(previa);
    }

    /**
     * Se reutiliza la fila: misma identidad, testigo y vigencia nuevos. No es un INSERT porque el indice unico no lo
     * permitiria. La condicion va en la escritura: si otro la tomo o la termino despues de leerla, este no la toca.
     */
    private UUID tomar(
            DSLContext dsl, String hashSolicitud, Instant ahora, Optional<Duration> enProceso, Record previa) {
        UUID testigo = UUID.randomUUID();
        int filas = dsl.update(tabla())
                .set(DSL.field("id", UUID.class), testigo)
                .set(DSL.field("hash_solicitud"), hashSolicitud)
                .set(DSL.field("codigo_http"), DSL.val(CODIGO_RESERVA))
                .set(DSL.field("cuerpo_respuesta"), DSL.val(JSONB.valueOf(CUERPO_RESERVA)))
                .set(DSL.field("registrada_en", OffsetDateTime.class), registrada(ahora, enProceso))
                .set(DSL.field("expira_en", OffsetDateTime.class), vence(ahora, enProceso))
                .where(DSL.field("id", UUID.class).eq(previa.get("id", UUID.class)))
                .and(DSL.field("codigo_http", Short.class).eq(previa.get("codigo_http", Short.class)))
                .and(DSL.field("expira_en", OffsetDateTime.class).eq(previa.get("expira_en", OffsetDateTime.class)))
                .execute();
        if (filas == 0) {
            throw new IdempotenciaEnProceso();
        }
        return testigo;
    }

    /**
     * Guarda la respuesta real, para que el reintento devuelva exactamente eso, con la vigencia completa desde ahora.
     * Falso si la reserva ya es de otro: no se escribe nada.
     */
    public boolean guardarRespuesta(DSLContext dsl, UUID testigo, int codigoHttp, String cuerpoJson) {
        return dsl.update(tabla())
                        .set(DSL.field("codigo_http"), DSL.val((short) codigoHttp))
                        .set(DSL.field("cuerpo_respuesta"), DSL.val(JSONB.valueOf(cuerpoJson)))
                        .set(
                                DSL.field("expira_en", OffsetDateTime.class),
                                DSL.greatest(
                                        DSL.field("expira_en", OffsetDateTime.class),
                                        DSL.val(en(reloj.ahora().plus(vigencia)))))
                        .where(DSL.field("id", UUID.class).eq(testigo))
                        .execute()
                == 1;
    }

    /**
     * Suelta la reserva de una peticion que NO termino bien (un rechazo 4xx o un fallo): la fila queda con un
     * codigo transitorio, asi el reintento con la misma clave se ejecuta en vez de quedar atado a un error.
     * No hay DELETE: la tabla no lo otorga al rol de servicio, y reutilizar la fila es lo que ya hace
     * {@link #exigirNueva} con una respuesta {@code >= 500}. Falso si la reserva ya es de otro: no se suelta la suya.
     */
    public boolean liberar(DSLContext dsl, UUID testigo) {
        return guardarRespuesta(dsl, testigo, CODIGO_LIBERADA, CUERPO_RESERVA);
    }

    /** Para quien perdio su reserva: la respuesta que dejo quien la retomo, o «en proceso» si todavia no la hay. */
    public RuntimeException loQueQuedo(DSLContext dsl, ContextoSesion ctx, String operacion, ClaveIdempotencia clave) {
        Record fila = previa(dsl, ctx, operacion, clave);
        return fila == null ? new IdempotenciaEnProceso() : comoQuedo(fila);
    }

    private static RuntimeException comoQuedo(Record fila) {
        short codigo = fila.get("codigo_http", Short.class);
        if (sinRespuesta(fila) || codigo >= CODIGO_HTTP_SERVIDOR) {
            return new IdempotenciaEnProceso();
        }
        return new OperacionRepetida(codigo, fila.get("cuerpo_respuesta", String.class));
    }

    private static boolean sinRespuesta(Record fila) {
        return fila.get("codigo_http", Short.class) == CODIGO_RESERVA
                && CUERPO_RESERVA.equals(fila.get("cuerpo_respuesta", String.class));
    }

    private Record previa(DSLContext dsl, ContextoSesion ctx, String operacion, ClaveIdempotencia clave) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("hash_solicitud", String.class),
                        DSL.field("codigo_http", Short.class),
                        DSL.field("cuerpo_respuesta::text", String.class).as("cuerpo_respuesta"),
                        DSL.field("expira_en", OffsetDateTime.class),
                        DSL.field("expira_en < clock_timestamp()", Boolean.class)
                                .as("vencida_en_la_base"))
                .from(tabla())
                .where(identidad(ctx, operacion, clave))
                .fetchAny();
    }

    private org.jooq.Table<?> tabla() {
        return DSL.table(DSL.name(esquema, "respuesta_idempotente"));
    }

    private org.jooq.Condition identidad(ContextoSesion ctx, String operacion, ClaveIdempotencia clave) {
        return DSL.field("usuario_id")
                .eq(ctx.usuarioId())
                .and(DSL.field("operacion").eq(operacion))
                .and(DSL.field("clave_idempotencia").eq(clave.valor()));
    }

    /**
     * {@code registrada_en} sale del MISMO reloj que {@code expira_en}: el inyectado, o el de la base en las retomables.
     * Mezclarlos viola {@code ck_respuesta_idem_expira} (expira_en > registrada_en)
     * en cuanto una prueba (o una recuperacion de reloj desfasado) usa un {@link Reloj} que no es
     * el del sistema: encontrado corriendo el caso "expirada" con {@code Reloj.fijo(...)}.
     */
    private static Field<OffsetDateTime> registrada(Instant ahora, Optional<Duration> enProceso) {
        return enProceso.isPresent() ? DSL.field("clock_timestamp()", OffsetDateTime.class) : DSL.val(en(ahora));
    }

    private Field<OffsetDateTime> vence(Instant ahora, Optional<Duration> enProceso) {
        return enProceso
                .map(plazo -> DSL.field(
                        "clock_timestamp() + ({0} * interval '1 millisecond')",
                        OffsetDateTime.class, DSL.val(plazo.toMillis())))
                .orElseGet(() -> DSL.val(en(ahora.plus(vigencia))));
    }

    private static OffsetDateTime en(Instant momento) {
        return OffsetDateTime.ofInstant(momento, Reloj.ZONA);
    }
}
