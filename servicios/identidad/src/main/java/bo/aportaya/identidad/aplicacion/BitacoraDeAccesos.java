package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.HechoDeAcceso;
import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Deja cada acto de gobierno en la bitacora y pide el aviso (GU-07, decision P-5), en la MISMA transaccion
 * que el acto: si el acto revierte, ni la bitacora ni el aviso existieron (outbox, regla 98.3.3).
 *
 * <p>Dos eventos por acto (contrato en CU-08 § Contrato de eventos):
 *
 * <ol>
 *   <li>el hecho ({@link HechoDeAcceso.Accion#tipoDeEvento()}), que {@code auditoria} escribe en
 *       {@code comun.bitacora_evento};
 *   <li>{@code identidad.aviso_de_acceso_solicitado}, el pedido de aviso por correo a la persona afectada y a
 *       quienes administran y vigilan los accesos ({@link AvisoDeAcceso}). Lleva identificadores: el correo lo resuelve
 *       {@code notificaciones} por su canal verificado, nunca viaja en el evento.
 * </ol>
 */
public final class BitacoraDeAccesos {

    private final Outbox outbox;
    private final AvisoDeAcceso aviso;

    public BitacoraDeAccesos(Outbox outbox, GobiernoDeAccesosRepositorio gobierno) {
        this.outbox = outbox;
        this.aviso = new AvisoDeAcceso(outbox, gobierno);
    }

    public void registrar(DSLContext dsl, HechoDeAcceso hecho, UUID agregadoId, ContextoSesion ctx) {
        UUID correlacion = correlacionDe(ctx);
        HechoDeAcceso.Accion accion = hecho.accion();
        outbox.emitir(
                dsl,
                new EventoDominio(
                        accion.tipoDeEvento(),
                        accion.esDeAsignacion() ? "asignacion_rol" : "usuario",
                        agregadoId,
                        cargaConActor(hecho, ctx),
                        correlacion));

        aviso.pedir(
                dsl,
                accion.name(),
                accion.tipoDeEvento(),
                hecho.afectadoId(),
                Optional.of(hecho.afectadoId()),
                correlacion,
                hecho.ocurridoEn());
    }

    /**
     * Lo que el consumidor de la bitacora de {@code auditoria} (lote E) lee ademas del motivo: el rol de quien actuo y
     * el origen del catalogo de {@code bitacora_evento} — {@code TAREA_PROGRAMADA} para el trabajo de vencimiento,
     * {@code PANEL_ADMIN} para todo acto que llega por el backoffice.
     */
    static Map<String, Object> cargaConActor(HechoDeAcceso hecho, ContextoSesion ctx) {
        Map<String, Object> carga = new LinkedHashMap<>(hecho.carga());
        if (ctx.rol() != null) {
            carga.put("actorRol", ctx.rol());
        }
        carga.put("origen", ctx.esSistema() ? "TAREA_PROGRAMADA" : "PANEL_ADMIN");
        return carga;
    }

    static UUID correlacionDe(ContextoSesion ctx) {
        return ctx.traza() != null ? UUID.fromString(ctx.traza().id()) : UUID.randomUUID();
    }
}
