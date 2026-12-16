package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio.Abierto;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** El hecho que audita la emision de una evidencia step-up de operador: solo identificadores (regla 90.2.1). */
final class RastroDeStepUp {

    static final String EVENTO_EMITIDO = "identidad.usuario_interno_step_up_emitido";

    private RastroDeStepUp() {}

    static EventoDominio emision(
            ContextoSesion ctx, UUID desafioId, UUID jti, Abierto a, Instant expiraEn, Instant ahora) {
        Map<String, Object> carga = new LinkedHashMap<>();
        carga.put("version", "1");
        carga.put("accion", "STEP_UP_EMITIDO");
        carga.put("actorId", ctx.usuarioId().toString());
        carga.put("actorRol", ctx.rol());
        carga.put("origen", "PANEL_ADMIN");
        carga.put("afectadoId", ctx.usuarioId().toString());
        carga.put("motivo", "");
        carga.put("ocurridoEn", ahora.atOffset(ZoneOffset.UTC).toString());
        carga.put("desafioId", desafioId.toString());
        carga.put("jti", jti.toString());
        carga.put("contrato", a.atadura() == null ? "v1" : "v2");
        carga.put("expiraEn", expiraEn.toString());
        if (a.atadura() != null) {
            carga.put("acto", a.atadura().acto());
            carga.put("audiencia", a.atadura().audiencia());
            if (a.atadura().recurso() != null) {
                carga.put("recursoId", a.atadura().recurso().toString());
            }
        }
        return new EventoDominio(
                EVENTO_EMITIDO,
                "usuario",
                ctx.usuarioId(),
                carga,
                UUID.fromString(ctx.traza().id()));
    }
}
