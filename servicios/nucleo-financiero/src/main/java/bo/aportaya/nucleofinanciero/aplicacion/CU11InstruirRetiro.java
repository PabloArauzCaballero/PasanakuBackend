package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SalidaDeDinero;
import bo.aportaya.nucleofinanciero.infraestructura.SalidasDePersonaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.BancoPagador;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-11 · Deja la orden lista para salir hacia el proveedor, dentro de su transaccion.
 *
 * <p>Solo cambia el estado local (de AUTORIZADA a EN_PROCESO) y valida que la orden pueda
 * salir. La llamada al proveedor ocurre despues, fuera de la transaccion, en
 * {@link RetirosConProveedor}: una llamada de red dentro de la transaccion que retiene plata
 * deja el dinero bloqueado esperando a un tercero (invariante 6).
 */
@Service
public class CU11InstruirRetiro {

    private final Datos datos;
    private final OrdenRetiroRepositorio ordenes;
    private final FrenoDelNegocio frenos;
    private final LiberarRetiros liberaciones;
    private final Reloj reloj;

    public CU11InstruirRetiro(
            Datos datos,
            OrdenRetiroRepositorio ordenes,
            FrenoDelNegocio frenos,
            LiberarRetiros liberaciones,
            Reloj reloj) {
        this.datos = datos;
        this.ordenes = ordenes;
        this.frenos = frenos;
        this.liberaciones = liberaciones;
        this.reloj = reloj;
    }

    /** Idempotente: preparar una orden que ya esta en proceso, pagada o rechazada no cambia nada. */
    @Transactional
    public EnvioDeRetiro preparar(UUID ordenId, ContextoSesion ctx) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            ordenes.bloquear(dsl, ordenId).orElseThrow(this::noExiste);
            var orden = ordenes.ver(dsl, ordenId).orElseThrow(this::noExiste);
            exigirQueSeaSuya(orden, ctx);
            boolean abierta = "AUTORIZADA".equals(orden.estado()) || "EN_PROCESO".equals(orden.estado());
            // Las condiciones frenan la SALIDA. Una orden EN_PROCESO ya salio (o pudo salir): impedirle cerrarse con el
            // encaje
            // roto dejaria retenido un pago que el proveedor quiza ya hizo (R-BIL-11b: las ya autorizadas siguen).
            if ("AUTORIZADA".equals(orden.estado())) {
                if (orden.enfriamientoHasta()
                        .filter(hasta -> hasta.isAfter(ahora))
                        .isPresent()) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(11, 3),
                            "El destino se agrego hace poco: este retiro todavia no puede salir.");
                }
                frenos.exigirLibre(dsl, ordenId);
                liberaciones.exigirLiberado(dsl, ordenId);
                if (!SalidasDePersonaRepositorio.titularDeLaOrdenPuedeSacar(dsl, ordenId)) {
                    // Sigue AUTORIZADA y con su importe apartado: sale sola cuando se pueda.
                    throw new ErrorDeNegocio(CodigoError.de(11, 22), SalidaDeDinero.NO_DISPONIBLE);
                }
                if (!ordenes.encajeCumplido(dsl, orden.neto().moneda().name())) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(11, 6), "Con el encaje incumplido no salen retiros nuevos.");
                }
            }
            if (abierta) {
                ordenes.enviarAlProveedor(dsl, ordenId);
            }
            return new EnvioDeRetiro(
                    orden.id(),
                    orden.neto(),
                    orden.instrumentoDestinoId(),
                    abierta ? "EN_PROCESO" : orden.estado(),
                    orden.transaccionId().orElse(null));
        });
    }

    /** La hora en que se le manda al banco. Falso si en el medio se cerro: no hay que mandarla. */
    @Transactional
    public boolean anotarEnvio(UUID ordenId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            exigirQueSeaSuya(ordenes.ver(dsl, ordenId).orElseThrow(this::noExiste), ctx);
            return ordenes.anotarEnvio(dsl, ordenId);
        });
    }

    /** Lo que la orden es ahora, sin moverla. */
    @Transactional(readOnly = true)
    public EnvioDeRetiro ver(UUID ordenId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var orden = ordenes.ver(dsl, ordenId).orElseThrow(this::noExiste);
            exigirQueSeaSuya(orden, ctx);
            return new EnvioDeRetiro(
                    orden.id(),
                    orden.neto(),
                    orden.instrumentoDestinoId(),
                    orden.estado(),
                    orden.transaccionId().orElse(null));
        });
    }

    private static void exigirQueSeaSuya(OrdenRetiroRepositorio.Orden orden, ContextoSesion ctx) {
        if (!ctx.esSistema() && !ctx.usuarioId().equals(orden.solicitadaPor())) {
            throw new ErrorDeNegocio(CodigoError.de(11, 4), "Solo quien pidio el retiro puede despacharlo.");
        }
    }

    private ErrorDeNegocio noExiste() {
        return new ErrorDeNegocio(CodigoError.de(11, 1), "Esa orden de retiro no existe.");
    }

    /** {@code neto} es lo que se le instruye al proveedor: el monto pedido menos el costo. */
    public record EnvioDeRetiro(UUID ordenId, Dinero neto, UUID destino, String estado, UUID transaccionId) {
        BancoPagador.Salida salida() {
            return new BancoPagador.Salida(ordenId, neto, destino);
        }
    }
}
