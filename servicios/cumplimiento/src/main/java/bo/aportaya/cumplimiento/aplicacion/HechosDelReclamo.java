package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.infraestructura.ReclamoRepositorio.Reclamo;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Lo que publica un reclamo. Siempre dice de quien es y su codigo, para poder avisarle; nunca la respuesta ni lo que
 * escribio la persona: eso se lee en la app (regla 90.2).
 */
final class HechosDelReclamo {

    private HechosDelReclamo() {}

    static EventoDominio prorrogado(Reclamo r, OffsetDateTime hasta, OffsetDateTime comunicada, UUID correlacion) {
        return new EventoDominio(
                "cumplimiento.reclamo_prorrogado",
                "reclamo_cliente",
                r.id(),
                Map.of(
                        "usuarioId", r.usuarioId().toString(),
                        "codigo", r.codigo(),
                        "prorrogaHasta", hasta.toString(),
                        "comunicadaAlCliente", comunicada.toString()),
                correlacion);
    }

    static EventoDominio respondido(
            Reclamo r, String resultado, boolean fueraDePlazo, boolean conDevolucion, UUID correlacion) {
        return new EventoDominio(
                "cumplimiento.reclamo_respondido",
                "reclamo_cliente",
                r.id(),
                Map.of(
                        "usuarioId", r.usuarioId().toString(),
                        "codigo", r.codigo(),
                        "resultado", resultado,
                        "fueraDePlazo", Boolean.toString(fueraDePlazo),
                        "conDevolucion", Boolean.toString(conDevolucion)),
                correlacion);
    }

    static EventoDominio instanciaResuelta(
            Reclamo r, UUID instanciaId, BigDecimal resarcido, UUID transaccion, UUID correlacion) {
        return new EventoDominio(
                "cumplimiento.instancia_resuelta",
                "instancia_reclamo",
                instanciaId,
                Map.of(
                        "usuarioId",
                        r.usuarioId().toString(),
                        "codigo",
                        r.codigo(),
                        "montoResarcido",
                        resarcido == null ? "0" : resarcido.toPlainString(),
                        "transaccionResarcimiento",
                        transaccion == null ? "" : transaccion.toString()),
                correlacion);
    }
}
