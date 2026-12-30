package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-143 paso 6a (E7) · el oficial pide mas datos antes de decidir. No resuelve nada: la coincidencia sigue pendiente. El
 * fundamento queda en la bitacora; a publicidad viaja solo QUE hace falta, de una lista cerrada (deber de reserva).
 */
@Service
public class CU143PedirDatos {

    private final Datos datos;
    private final CribadosRepositorio cribados;
    private final BitacoraDeCribados bitacora;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU143PedirDatos(
            Datos datos, CribadosRepositorio cribados, BitacoraDeCribados bitacora, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.cribados = cribados;
        this.bitacora = bitacora;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** @return vacio si el cribado no existe (404) */
    @Transactional
    public Optional<FichaDeCribado> ejecutar(
            UUID cribadoId, List<String> pedidos, String fundamento, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            Optional<FichaDeCribado> pendiente = cribados.porIdParaDecidir(dsl, cribadoId);
            if (pendiente.isEmpty()) {
                return pendiente;
            }
            FichaDeCribado f = pendiente.get();
            CU143ResolverCribado.exigirPendiente(f);
            if (!"PERSONA_JURIDICA".equals(f.tipo())) {
                // El pedido lo escucha publicidad: el de una persona no sale de Cumplimiento (deber de reserva).
                throw new CU143ResolverCribado.Conflicto(
                        CU143ResolverCribado.NADA_QUE_RESOLVER, "El pedido de datos es solo de un negocio.");
            }
            bitacora.pedidoDeDatos(
                    dsl, cribadoId, pedidos, fundamento, ctx, reloj.ahora().atOffset(ZoneOffset.UTC));
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "cumplimiento.cribado_datos_pedidos",
                            "cribado_contraparte",
                            cribadoId,
                            Map.of(
                                    "cribadoId", cribadoId.toString(),
                                    "referenciaId", f.referenciaId().toString(),
                                    "datos", pedidos),
                            BitacoraDeCribados.correlacion(ctx)));
            return pendiente;
        });
    }
}
