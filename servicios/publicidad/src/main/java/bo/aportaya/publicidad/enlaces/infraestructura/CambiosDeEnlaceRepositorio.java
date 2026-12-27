package bo.aportaya.publicidad.enlaces.infraestructura;

import static bo.aportaya.publicidad.generado.Tables.HISTORIAL_ENLACE;
import static bo.aportaya.publicidad.generado.Tables.PROPUESTA_DESTINO_ENLACE;

import bo.aportaya.publicidad.enlaces.dominio.DestinoDeEnlace;
import bo.aportaya.publicidad.enlaces.dominio.Enlace.Cambio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code propuesta_destino_enlace} e {@code historial_enlace}: lo que se pidio, lo que se decidio y quien. */
@Component
public class CambiosDeEnlaceRepositorio {

    /** El dominio ya estaba en la lista: queda aprobada y sin quien la resolvio, porque no la resolvio nadie. */
    public void proponerPermitida(
            DSLContext dsl, UUID enlaceId, DestinoDeEnlace destino, String motivo, UUID autor, OffsetDateTime ahora) {
        insertar(dsl, enlaceId, destino, "LISTA_PERMITIDA", "APROBADA", motivo, autor, ahora);
    }

    public void proponerAOtraPersona(
            DSLContext dsl, UUID enlaceId, DestinoDeEnlace destino, String motivo, UUID autor, OffsetDateTime ahora) {
        insertar(dsl, enlaceId, destino, "OTRA_PERSONA", "PENDIENTE", motivo, autor, ahora);
    }

    public void reemplazarPendiente(DSLContext dsl, UUID enlaceId) {
        dsl.update(PROPUESTA_DESTINO_ENLACE)
                .set(PROPUESTA_DESTINO_ENLACE.ESTADO, "REEMPLAZADA")
                .where(PROPUESTA_DESTINO_ENLACE.ENLACE_CORTO_ID.eq(enlaceId))
                .and(PROPUESTA_DESTINO_ENLACE.ESTADO.eq("PENDIENTE"))
                .execute();
    }

    /** {@code false} si ya no estaba pendiente: la precondicion va en la escritura (regla 96.3.2). */
    public boolean decidir(
            DSLContext dsl, UUID propuestaId, boolean aprueba, String motivo, UUID quien, OffsetDateTime ahora) {
        return dsl.update(PROPUESTA_DESTINO_ENLACE)
                        .set(PROPUESTA_DESTINO_ENLACE.ESTADO, aprueba ? "APROBADA" : "RECHAZADA")
                        .set(PROPUESTA_DESTINO_ENLACE.RESUELTA_POR, quien)
                        .set(PROPUESTA_DESTINO_ENLACE.RESUELTA_EN, ahora)
                        .set(PROPUESTA_DESTINO_ENLACE.MOTIVO_DECISION, motivo)
                        .where(PROPUESTA_DESTINO_ENLACE.ID.eq(propuestaId))
                        .and(PROPUESTA_DESTINO_ENLACE.ESTADO.eq("PENDIENTE"))
                        .execute()
                == 1;
    }

    public boolean existe(DSLContext dsl, UUID enlaceId, UUID propuestaId) {
        return dsl.fetchExists(DSL.selectOne()
                .from(PROPUESTA_DESTINO_ENLACE)
                .where(PROPUESTA_DESTINO_ENLACE.ID.eq(propuestaId))
                .and(PROPUESTA_DESTINO_ENLACE.ENLACE_CORTO_ID.eq(enlaceId)));
    }

    public void anotar(
            DSLContext dsl,
            UUID enlaceId,
            String accion,
            Optional<String> antes,
            Optional<String> despues,
            String motivo,
            UUID quien,
            OffsetDateTime ahora) {
        dsl.insertInto(HISTORIAL_ENLACE)
                .set(HISTORIAL_ENLACE.ID, UUID.randomUUID())
                .set(HISTORIAL_ENLACE.ENLACE_CORTO_ID, enlaceId)
                .set(HISTORIAL_ENLACE.ACCION, accion)
                .set(HISTORIAL_ENLACE.ANTES, antes.orElse(null))
                .set(HISTORIAL_ENLACE.DESPUES, despues.orElse(null))
                .set(HISTORIAL_ENLACE.MOTIVO, motivo)
                .set(HISTORIAL_ENLACE.HECHO_POR, quien)
                .set(HISTORIAL_ENLACE.HECHO_EN, ahora)
                .execute();
    }

    public List<Cambio> historial(
            DSLContext dsl, UUID enlaceId, OffsetDateTime despuesDeFecha, UUID despuesDeId, int limite) {
        Condition donde = HISTORIAL_ENLACE.ENLACE_CORTO_ID.eq(enlaceId);
        if (despuesDeFecha != null) {
            donde = donde.and(
                    DSL.row(HISTORIAL_ENLACE.HECHO_EN, HISTORIAL_ENLACE.ID).lt(despuesDeFecha, despuesDeId));
        }
        return dsl.selectFrom(HISTORIAL_ENLACE)
                .where(donde)
                .orderBy(HISTORIAL_ENLACE.HECHO_EN.desc(), HISTORIAL_ENLACE.ID.desc())
                .limit(limite)
                .fetch(f -> new Cambio(
                        f.getId(),
                        f.getAccion(),
                        f.getAntes(),
                        f.getDespues(),
                        f.getMotivo(),
                        f.getHechoPor(),
                        f.getHechoEn()));
    }

    private static void insertar(
            DSLContext dsl,
            UUID enlaceId,
            DestinoDeEnlace destino,
            String via,
            String estado,
            String motivo,
            UUID autor,
            OffsetDateTime ahora) {
        dsl.insertInto(PROPUESTA_DESTINO_ENLACE)
                .set(PROPUESTA_DESTINO_ENLACE.ID, UUID.randomUUID())
                .set(PROPUESTA_DESTINO_ENLACE.ENLACE_CORTO_ID, enlaceId)
                .set(PROPUESTA_DESTINO_ENLACE.DESTINO, destino.url())
                .set(PROPUESTA_DESTINO_ENLACE.ANFITRION, destino.anfitrion())
                .set(PROPUESTA_DESTINO_ENLACE.VIA, via)
                .set(PROPUESTA_DESTINO_ENLACE.ESTADO, estado)
                .set(PROPUESTA_DESTINO_ENLACE.MOTIVO, motivo)
                .set(PROPUESTA_DESTINO_ENLACE.PROPUESTA_POR, autor)
                .set(PROPUESTA_DESTINO_ENLACE.PROPUESTA_EN, ahora)
                .execute();
    }
}
