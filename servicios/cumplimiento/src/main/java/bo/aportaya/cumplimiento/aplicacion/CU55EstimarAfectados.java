package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.EstimacionDeAfectados;
import bo.aportaya.cumplimiento.infraestructura.CierreDelAvisoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.EstimacionesRepositorio;
import bo.aportaya.cumplimiento.infraestructura.IncidenteSeguridadRepositorio.Estado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-55 · la cantidad de afectados cambia mientras se investiga (R-SEG-21). Subirla la hace una persona y vale en el momento;
 * bajarla la confirma <b>otra</b>, porque de ese numero depende que el incidente quede notificado.
 */
@Service
public class CU55EstimarAfectados {

    private static final int MOTIVO_MINIMO = 10;

    private final Datos datos;
    private final CU55CerrarElAviso cierre;
    private final EstimacionesRepositorio estimaciones;
    private final CierreDelAvisoRepositorio rastro;
    private final Reloj reloj;

    public CU55EstimarAfectados(
            Datos datos,
            CU55CerrarElAviso cierre,
            EstimacionesRepositorio estimaciones,
            CierreDelAvisoRepositorio rastro,
            Reloj reloj) {
        this.datos = datos;
        this.cierre = cierre;
        this.estimaciones = estimaciones;
        this.rastro = rastro;
        this.reloj = reloj;
    }

    @Transactional
    public void estimar(UUID incidenteId, int cantidad, String motivo, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            var incidente = cierre.conDatosPersonales(dsl, incidenteId);
            int anterior = estimaciones.declarados(dsl, incidenteId);
            String limpio = motivo.strip();
            if (cantidad < 1 || cantidad == anterior || limpio.length() < MOTIVO_MINIMO) {
                throw invalida("La cantidad es la misma o el motivo es muy corto.");
            }
            boolean baja = cantidad < anterior;
            if (baja && estimaciones.ultimas(dsl, incidenteId).stream().anyMatch(CU55EstimarAfectados::espera)) {
                throw invalida("Ya hay una esperando a otra persona.");
            }
            estimaciones.agregar(
                    dsl,
                    incidenteId,
                    anterior,
                    cantidad,
                    limpio,
                    baja ? EstimacionDeAfectados.PEDIDA : "APLICADA",
                    ctx.usuarioId(),
                    ahora());
            anotar(dsl, incidente, baja ? "BAJA_PEDIDA" : "ESTIMACION", anterior, cantidad, limpio, ctx);
            if (!baja) {
                cierre.siCambioLoDeclarado(dsl, incidente, "Subio la cantidad de afectados", ctx);
            }
            return null;
        });
    }

    @Transactional
    public void resolver(UUID incidenteId, UUID estimacionId, boolean confirma, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            var incidente = cierre.conDatosPersonales(dsl, incidenteId);
            var pedida = estimaciones.ultimas(dsl, incidenteId).stream()
                    .filter(e -> espera(e) && e.id().equals(estimacionId))
                    .findFirst()
                    .orElseThrow(() -> invalida("Esa estimacion ya se resolvio o no es de este incidente."));
            if (confirma && pedida.pedidaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(55, 7), "Quien pide bajar la cantidad no lo puede confirmar.");
            }
            if (confirma && pedida.anterior() != estimaciones.declarados(dsl, incidenteId)) {
                throw invalida("La cantidad cambio desde que se pidio: hay que descartarla y pedirla de nuevo.");
            }
            estimaciones.resolver(dsl, estimacionId, confirma ? "APLICADA" : "DESCARTADA", ctx.usuarioId(), ahora());
            anotar(
                    dsl,
                    incidente,
                    confirma ? "BAJA_CONFIRMADA" : "BAJA_DESCARTADA",
                    pedida.anterior(),
                    pedida.cantidad(),
                    pedida.motivo(),
                    ctx);
            if (confirma) {
                cierre.siCambioLoDeclarado(dsl, incidente, "Bajo la cantidad de afectados", ctx);
            }
            return null;
        });
    }

    private void anotar(
            DSLContext dsl,
            Estado incidente,
            String accion,
            int anterior,
            int cantidad,
            String motivo,
            ContextoSesion ctx) {
        rastro.anotar(
                dsl,
                incidente.id(),
                accion,
                cierre.contar(dsl, incidente),
                motivo,
                Map.of("cantidad", anterior, "propuesta", cantidad),
                ctx,
                ahora());
    }

    private static boolean espera(EstimacionDeAfectados e) {
        return EstimacionDeAfectados.PEDIDA.equals(e.estado());
    }

    private static ErrorDeNegocio invalida(String detalle) {
        return new ErrorDeNegocio(CodigoError.de(55, 11), detalle);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
