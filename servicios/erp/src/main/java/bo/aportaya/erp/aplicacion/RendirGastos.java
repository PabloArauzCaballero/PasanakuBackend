package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.GastoDeRendicion;
import bo.aportaya.erp.dominio.RendicionPresentada;
import bo.aportaya.erp.infraestructura.RendicionesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** RendicionPresentada de gastos con dos personas. Aprobar no paga ni asienta: eso lo decide Contabilidad aparte. */
@Service
public class RendirGastos {

    /** DECIMAL(14,2): doce enteros. */
    private static final int ENTEROS_DEL_IMPORTE = 12;

    private final Datos datos;
    private final RendicionesRepositorio rendiciones;
    private final Reloj reloj;

    public RendirGastos(Datos datos, RendicionesRepositorio rendiciones, Reloj reloj) {
        this.datos = datos;
        this.rendiciones = rendiciones;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public List<RendicionPresentada> ultimas(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> rendiciones.ultimas(dsl, ctx.usuarioId()));
    }

    @Transactional
    public UUID rendir(String motivo, String moneda, List<GastoDeRendicion> gastos, ContextoSesion ctx) {
        var hoy = LocalDate.ofInstant(reloj.ahora(), ZoneId.of("America/La_Paz"));
        if (motivo.isBlank() || gastos.isEmpty()) {
            throw noAdmitida("La rendicion lleva su motivo y al menos un gasto.");
        }
        for (var g : gastos) {
            if (g.monto().signum() <= 0
                    || g.monto().scale() > 2
                    || g.monto().precision() - g.monto().scale() > ENTEROS_DEL_IMPORTE) {
                throw noAdmitida("Cada gasto lleva un importe mayor que cero, de hasta 12 enteros y dos decimales.");
            }
            if (g.fecha().isAfter(hoy)
                    || g.emisor().isBlank()
                    || g.descripcion().isBlank()
                    || g.numeroComprobante().isBlank()) {
                throw noAdmitida(
                        "Cada gasto lleva fecha no futura, quien emitio el comprobante, descripcion y su numero.");
            }
        }
        try {
            return datos.conContexto(ctx, dsl -> rendiciones.rendir(dsl, motivo, moneda, gastos, ctx.usuarioId()));
        } catch (org.jooq.exception.DataAccessException | org.springframework.dao.DataAccessException e) {
            if (String.valueOf(e.getMessage()).contains("R-CTB-65")) {
                throw new ErrorDeNegocio(CodigoError.de(103, 21), "Uno de esos comprobantes ya se rindio.");
            }
            throw e;
        }
    }

    @Transactional
    public void resolver(UUID id, boolean aprobar, String motivo, ContextoSesion ctx) {
        if (!aprobar && (motivo == null || motivo.isBlank())) {
            throw noAdmitida("Para rechazar hay que decir el motivo.");
        }
        try {
            datos.conContexto(ctx, dsl -> {
                rendiciones.resolver(
                        dsl,
                        id,
                        aprobar ? "APROBADA" : "RECHAZADA",
                        motivo,
                        ctx.usuarioId(),
                        reloj.ahora().atOffset(ZoneOffset.UTC));
                return true;
            });
        } catch (org.jooq.exception.DataAccessException | org.springframework.dao.DataAccessException e) {
            String texto = String.valueOf(e.getMessage());
            if (texto.contains("R-CTB-63")) {
                throw new ErrorDeNegocio(CodigoError.de(103, 19), "La resuelve otra persona que quien la rindio.");
            }
            if (texto.contains("uq_resolucion_de_rendicion") || texto.contains("fk_resolucion_de_rendicion")) {
                throw new ErrorDeNegocio(CodigoError.de(103, 20), "Esa rendicion no existe o ya se resolvio.");
            }
            throw e;
        }
    }

    private static ErrorDeNegocio noAdmitida(String motivo) {
        return new ErrorDeNegocio(CodigoError.de(103, 18), motivo);
    }
}
