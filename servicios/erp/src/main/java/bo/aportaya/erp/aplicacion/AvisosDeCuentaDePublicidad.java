package bo.aportaya.erp.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * CU-114 · lo que publicidad necesita saber para volver a facturar un consumo: que la cuenta de su factura ya no lo cobra,
 * porque entro la nota de credito o porque se confirmo la anulacion. Repetir el aviso no duplica nada del otro lado.
 */
final class AvisosDeCuentaDePublicidad {

    private AvisosDeCuentaDePublicidad() {}

    static void notaEmitida(Outbox outbox, DSLContext dsl, UUID cuentaId, UUID facturaId, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "erp.nota_de_publicidad_emitida",
                        "cuenta_por_cobrar",
                        cuentaId,
                        Map.of("cuentaPorCobrarId", cuentaId.toString(), "facturaPublicidadId", facturaId.toString()),
                        UUID.fromString(ctx.traza().id())));
    }

    static void cuentaAnulada(Outbox outbox, DSLContext dsl, UUID cuentaId, UUID facturaId, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "erp.cuenta_de_publicidad_anulada",
                        "cuenta_por_cobrar",
                        cuentaId,
                        Map.of("cuentaPorCobrarId", cuentaId.toString(), "facturaPublicidadId", facturaId.toString()),
                        UUID.fromString(ctx.traza().id())));
    }

    /** Ya no queda ningun cobro vigente sobre la cuenta: publicidad puede volver a corregir esa factura. */
    static void sinCobros(Outbox outbox, DSLContext dsl, UUID cuentaId, UUID facturaId, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "erp.cuenta_de_publicidad_sin_cobros",
                        "cuenta_por_cobrar",
                        cuentaId,
                        Map.of("cuentaPorCobrarId", cuentaId.toString(), "facturaPublicidadId", facturaId.toString()),
                        UUID.fromString(ctx.traza().id())));
    }
}
