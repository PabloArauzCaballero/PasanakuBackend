package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.SolicitudDeDatos;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/** CU-07 · lo que la solicitud no guarda por si sola y queda en la bitacora: quien descarto y quien cargo por otro. */
final class RastroDeDerechos {

    private static final String ENTIDAD = "solicitud_datos_personales";

    private RastroDeDerechos() {}

    /** Descartar borra la propuesta de la solicitud: aca quedan quien la propuso y quien la descarto. */
    static void descarte(
            BitacoraRepositorio bitacora,
            DSLContext dsl,
            UUID solicitudId,
            UUID propuestoPor,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        bitacora.registrarCambioDeCatalogo(
                dsl,
                ENTIDAD,
                solicitudId,
                "ANULACION",
                ctx.usuarioId(),
                ctx.rol(),
                UUID.fromString(ctx.traza().id()),
                "{\"borradoPropuestoPor\":\"" + propuestoPor + "\"}",
                "{\"borrado\":\"DESCARTADO\"}",
                "CU-07: propuesta de borrado descartada",
                ahora);
    }

    /** Un pedido cargado por otra persona: la solicitud solo guarda de quien son los datos. */
    static void cargaAjena(
            BitacoraRepositorio bitacora,
            DSLContext dsl,
            SolicitudDeDatos nueva,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        bitacora.registrarCambioDeCatalogo(
                dsl,
                ENTIDAD,
                nueva.id(),
                "CREACION",
                ctx.usuarioId(),
                ctx.rol(),
                UUID.fromString(ctx.traza().id()),
                null,
                "{\"derecho\":\"" + nueva.tipo() + "\",\"cargadoPorOtraPersona\":true}",
                "CU-07: pedido cargado por quien atiende",
                ahora);
    }
}
