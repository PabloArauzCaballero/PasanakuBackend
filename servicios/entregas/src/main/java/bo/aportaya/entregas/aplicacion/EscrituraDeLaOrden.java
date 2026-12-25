package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * CU-28 · La escritura de la orden de desembolso, una vez cumplidas las precondiciones ({@link CondicionesDeEmision}):
 * la orden, su primer intento PENDIENTE, el paso a ENVIADA_A_PROVEEDOR y el evento {@code entregas.desembolso_ordenado}
 * por el outbox, todo en la transaccion de {@link CU28EmitirDesembolso#emitir}. Separada sin cambio de comportamiento
 * (EJEC-20b) para que el caso de uso no pase el tope de 300 lineas del barrido.
 */
final class EscrituraDeLaOrden {

    // La misma categoria que el caso de uso: la bitacora de CU-28 no cambia de nombre por la separacion.
    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(CU28EmitirDesembolso.class);

    private final DesembolsoRepositorio desembolsos;
    private final Outbox outbox;

    EscrituraDeLaOrden(DesembolsoRepositorio desembolsos, Outbox outbox) {
        this.desembolsos = desembolsos;
        this.outbox = outbox;
    }

    CU28EmitirDesembolso.SalidaOrden escribir(
            DSLContext dsl,
            CU28EmitirDesembolso.EntradaOrden entrada,
            EntregaRepositorio.Entrega entrega,
            CuentaDestinoRepositorio.Cuenta cuenta,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        UUID ordenId;
        try {
            ordenId = desembolsos.emitir(
                    dsl,
                    entrada.entregaId(),
                    entrada.proveedorId(),
                    entrada.cuentaDestinoId(),
                    entrega.neto(),
                    entrada.glosa(),
                    entrada.claveIdempotencia());
        } catch (org.jooq.exception.DataAccessException rechazo) {
            throw CondicionesDeEmision.traducir(rechazo);
        }

        UUID intentoId = desembolsos.registrarIntento(dsl, ordenId, 1, ahora, null, "PENDIENTE", null, null, null);
        desembolsos.cambiarEstado(dsl, ordenId, List.of("CREADA"), "ENVIADA_A_PROVEEDOR");

        outbox.emitir(
                dsl,
                new EventoDominio(
                        "entregas.desembolso_ordenado",
                        "orden_desembolso",
                        ordenId,
                        Map.of(
                                "entregaId", entrada.entregaId().toString(),
                                "periodoId", entrega.periodoId().toString(),
                                // CU-28 ya exigio que la cuenta destino sea del beneficiario: su titular es a quien
                                // avisar.
                                "usuarioId", cuenta.usuarioId().toString(),
                                "monto", entrega.neto().toString(),
                                "cuentaEnmascarada", cuenta.enmascarado(),
                                "intentoId", intentoId.toString()),
                        UUID.fromString(ctx.traza().id())));

        BITACORA.info("CU-28 · Orden de desembolso emitida: orden={}, entrega={}", ordenId, entrada.entregaId());
        return new CU28EmitirDesembolso.SalidaOrden(
                ordenId, "ENVIADA_A_PROVEEDOR", entrada.claveIdempotencia(), 1, true);
    }
}
