package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Deja el hecho contable en el outbox, en la transaccion del documento: o quedan los dos o ninguno. El pacto es
 * {@code contratos/pactos/erp-nucleo-financiero-hecho-contable.json}.
 */
final class InformarAlLibro {

    private InformarAlLibro() {}

    static void informar(Outbox outbox, DSLContext dsl, HechoContable hecho, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "erp.hecho_contable",
                        "comprobante_erp",
                        hecho.origenId(),
                        Map.of(
                                "hecho", hecho.tipo().name(),
                                "origenTipo", hecho.tipo().origenTipo(),
                                "origenId", hecho.origenId().toString(),
                                "fecha", hecho.fecha().toString(),
                                "moneda", hecho.moneda().name(),
                                "conceptos", hecho.conceptosComoTexto(),
                                // Vacio: el gasto no tiene area. Un Map.of no admite nulos.
                                "centroCostoId",
                                        hecho.centroCostoId()
                                                .map(UUID::toString)
                                                .orElse(""),
                                // Vacio: la elige el libro segun el origen.
                                "cuentaGastoId",
                                        hecho.cuentaGastoId()
                                                .map(UUID::toString)
                                                .orElse(""),
                                "documentoTipo",
                                        hecho.procedencia()
                                                .map(HechoContable.Procedencia::tipo)
                                                .orElse(""),
                                "documentoId",
                                        hecho.procedencia()
                                                .map(d -> d.id().toString())
                                                .orElse("")),
                        UUID.fromString(ctx.traza().id())));
    }
}
