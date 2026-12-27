package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.Ajenos;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudReversoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-14 · la otra salida de una solicitud de reverso: rechazarla. No mueve saldo ni escribe en el mayor; guarda quien, cuando
 * y por que, y libera la transaccion para que se pida de nuevo (hay una sola solicitud viva, R-BIL-27).
 *
 * <p>La rechaza quien la pidio, o cualquiera con el permiso que no tenga parte en la transaccion (R-BIL-46). Y si quien la
 * pidio tiene parte, {@link #caducar} la cierra sola cuando alguien quiere autorizarla: esa solicitud no se puede ejecutar.
 */
@Service
public class CU14RechazarReverso {

    private static final Logger BITACORA = LoggerFactory.getLogger(CU14RechazarReverso.class);

    static final String CADUCO = "Quien la pidio tiene parte en la transaccion: no se puede autorizar.";

    private final Datos datos;
    private final SolicitudReversoRepositorio solicitudes;
    private final ReversoRepositorio reversos;
    private final Reloj reloj;

    public CU14RechazarReverso(
            Datos datos, SolicitudReversoRepositorio solicitudes, ReversoRepositorio reversos, Reloj reloj) {
        this.datos = datos;
        this.solicitudes = solicitudes;
        this.reversos = reversos;
        this.reloj = reloj;
    }

    /** {@code comprobados}: los que {@link InteresEnLaBilletera} comprobo que no son de quien rechaza. Idempotente por estado. */
    @Transactional
    public void rechazar(UUID solicitudId, String motivo, Ajenos comprobados, ContextoSesion ctx) {
        if (motivo == null || motivo.strip().length() < CU14ReversarTransaccion.MOTIVO_MINIMO) {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 2), "El motivo del rechazo tiene que explicar que paso, no resumirlo.");
        }
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        datos.conContexto(ctx, dsl -> {
            var solicitud = solicitudes
                    .bloquear(dsl, solicitudId)
                    .orElseThrow(
                            () -> new ErrorDeNegocio(CodigoError.de(14, 5), "Esa solicitud de reverso no existe."));
            if (solicitudes.laRechazo(dsl, solicitudId, ctx.usuarioId())) {
                return null; // el mismo pedido otra vez
            }
            if (!solicitud.solicitadaPor().equals(ctx.usuarioId())) {
                SinInteres.EN_EL_REVERSO.exigir(
                        reversos.titulares(dsl, solicitud.transaccionOriginalId()),
                        comprobados,
                        Set.of(ctx.usuarioId()));
            }
            if (!solicitudes.marcarRechazada(dsl, solicitudId, ctx.usuarioId(), motivo.strip(), ahora)) {
                throw new ErrorDeNegocio(CodigoError.de(14, 5), "Esa solicitud de reverso ya fue resuelta.");
            }
            BITACORA.info("CU-14 · Solicitud de reverso rechazada: solicitud={}", solicitudId);
            return null;
        });
    }

    /** Quien la pidio tiene parte: la solicitud se cierra sin persona y libera la transaccion. Falso si ya estaba resuelta. */
    @Transactional
    public boolean caducar(UUID solicitudId, ContextoSesion ctx) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        boolean caduco = datos.conContexto(ctx, dsl -> solicitudes.marcarCaducada(dsl, solicitudId, CADUCO, ahora));
        if (caduco) {
            BITACORA.info("CU-14 · Solicitud de reverso caducada: solicitud={}", solicitudId);
        }
        return caduco;
    }

    /** Si una de las billeteras de la transaccion es de esa persona. */
    @Transactional(readOnly = true)
    public boolean esTitular(UUID transaccionId, UUID persona, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> reversos.titulares(dsl, transaccionId)).stream()
                .anyMatch(t -> persona.equals(t.usuarioId()));
    }
}
