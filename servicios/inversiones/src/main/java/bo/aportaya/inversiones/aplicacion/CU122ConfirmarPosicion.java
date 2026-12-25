package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion;
import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion.AliadoNoDisponible;
import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion.AliadoRechazo;
import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion.OperacionDelAliado;
import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion.RespuestaNoVerificable;
import bo.aportaya.inversiones.infraestructura.CatalogoRepositorio;
import bo.aportaya.inversiones.infraestructura.CatalogoRepositorio.Producto;
import bo.aportaya.inversiones.infraestructura.ConsultaDeOrdenRepositorio;
import bo.aportaya.inversiones.infraestructura.InstruccionRepositorio;
import bo.aportaya.inversiones.infraestructura.OrdenRepositorio;
import bo.aportaya.inversiones.infraestructura.OrdenRepositorio.Orden;
import bo.aportaya.inversiones.infraestructura.PosicionRepositorio;
import bo.aportaya.inversiones.infraestructura.ResolucionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-122 · Confirmar la posicion SIN duplicar el saldo.
 *
 * <p>Avanza una orden por la saga, un paso idempotente a la vez. El orden de los pasos es
 * el de menor dolor: el importe se RETIENE antes de mandar la orden y el DEBITO definitivo
 * se pide DESPUES de que el aliado confirmo; la posicion nace recien con ese debito aplicado
 * (R-INV-11, {@link DesenlaceDeOrden}). Si algo se corta en el medio, lo peor que puede pasar
 * es «retenido y sin posicion todavia» —visible, reintentable, y el importe sigue sin estar
 * disponible—; nunca «posicion sin debito», que seria plata duplicada.
 *
 * <p>Una orden ENVIADA o INCIERTA se resuelve CONSULTANDO al aliado por la referencia (el
 * id de la orden): si la conoce, se sigue de ahi; si no la conoce, nunca la recibio y se
 * reenvia con la misma clave. Jamas se libera el saldo mientras no se sepa que paso. Le
 * vuelve a preguntar un trabajo ({@link CU122ConsultarOrdenes}); si no contesta nunca, la
 * cierran dos personas de Tesoreria ({@link CU122ResolverSinRespuesta}).
 */
@Service
public class CU122ConfirmarPosicion {

    private static final int PASOS_MAXIMOS = 6;

    private final Datos datos;
    private final Transaccionar tx;
    private final OrdenRepositorio ordenes;
    private final CatalogoRepositorio catalogo;
    private final PosicionRepositorio posiciones;
    private final InstruccionRepositorio instrucciones;
    private final ResolucionRepositorio resoluciones;
    private final ConsultaDeOrdenRepositorio consultas;
    private final DesenlaceDeOrden desenlace;
    private final AplicadorDeInstrucciones aplicador;
    private final AliadoDeInversion aliado;
    private final Reloj reloj;

    public CU122ConfirmarPosicion(
            Datos datos,
            Transaccionar tx,
            OrdenRepositorio ordenes,
            CatalogoRepositorio catalogo,
            PosicionRepositorio posiciones,
            InstruccionRepositorio instrucciones,
            ResolucionRepositorio resoluciones,
            ConsultaDeOrdenRepositorio consultas,
            DesenlaceDeOrden desenlace,
            AplicadorDeInstrucciones aplicador,
            AliadoDeInversion aliado,
            Reloj reloj) {
        this.datos = datos;
        this.tx = tx;
        this.ordenes = ordenes;
        this.catalogo = catalogo;
        this.posiciones = posiciones;
        this.instrucciones = instrucciones;
        this.resoluciones = resoluciones;
        this.consultas = consultas;
        this.desenlace = desenlace;
        this.aplicador = aplicador;
        this.aliado = aliado;
        this.reloj = reloj;
    }

    /** La orden de OTRA persona no existe para esta (objeto propio, no solo rol). */
    public VistaOrden ver(UUID ordenId, ContextoSesion ctx) {
        return vista(propia(ordenId, ctx), ctx);
    }

    /** Consulta al aliado si hace falta y avanza lo que corresponda. */
    public VistaOrden sincronizar(UUID ordenId, ContextoSesion ctx) {
        propia(ordenId, ctx);
        return avanzar(ordenId, ctx.comoSistema()); // la propiedad ya se valido (ADR-093)
    }

    VistaOrden avanzar(UUID ordenId, ContextoSesion ctx) {
        String anterior = null;
        for (int paso = 0; paso < PASOS_MAXIMOS; paso++) {
            Orden o = leer(ordenId, ctx);
            if (o.estado().equals(anterior)) {
                break; // no hubo progreso: queda pendiente a la vista, no se insiste en bucle
            }
            anterior = o.estado();
            switch (o.estado()) {
                case "CREADA" -> aplicarInstruccion(o, "RETENER", ctx);
                case "RETENIDA" -> enviar(o, ctx);
                case "ENVIADA", "INCIERTA" -> resolverConElAliado(o, ctx);
                // POR_COBRAR: el aliado confirmo y falta el debito. Una CONFIRMADA de antes tambien puede deberlo.
                case "POR_COBRAR", "CONFIRMADA" -> {
                    aplicarInstruccion(o, "DEBITAR", ctx);
                    return vista(leer(ordenId, ctx), ctx);
                }
                default -> {
                    aplicarInstruccion(o, "LIBERAR", ctx);
                    return vista(leer(ordenId, ctx), ctx);
                }
            }
        }
        return vista(leer(ordenId, ctx), ctx);
    }

    // ------------------------------------------------------------------ pasos
    private void aplicarInstruccion(Orden o, String tipo, ContextoSesion ctx) {
        Optional<InstruccionRepositorio.Instruccion> i =
                tx.en(() -> datos.conContexto(ctx, dsl -> instrucciones.deOrigen(dsl, o.id(), tipo)));
        i.filter(x -> "PENDIENTE".equals(x.estado())).ifPresent(x -> aplicador.aplicar(x.id(), ctx));
    }

    private void enviar(Orden o, ContextoSesion ctx) {
        boolean loHiceYo = tx.en(() -> datos.conContexto(
                ctx,
                dsl -> !resoluciones.hayPendiente(dsl, o.id())
                        && ordenes.pasar(dsl, o.id(), List.of("RETENIDA"), "ENVIADA", ahora())));
        if (!loHiceYo) {
            return; // otro actor ya la envio, o Tesoreria la esta cerrando a mano
        }
        pedirAlAliado(o, ctx);
    }

    private void pedirAlAliado(Orden o, ContextoSesion ctx) {
        Producto p = tx.en(() -> datos.conContexto(
                ctx, dsl -> catalogo.porId(dsl, o.productoId()).orElseThrow()));
        try {
            resolver(o, aliado.suscribir(o.id(), p.codigo(), o.monto(), o.usuarioId()), ctx);
        } catch (AliadoRechazo r) {
            rechazar(o, r.codigo(), ctx);
        } catch (AliadoNoDisponible noSeSabe) {
            sinRespuesta(o, noSeSabe, ctx);
        }
    }

    private void resolverConElAliado(Orden o, ContextoSesion ctx) {
        try {
            Optional<OperacionDelAliado> op = aliado.consultar(o.id());
            if (op.isPresent()) {
                resolver(o, op.get(), ctx);
                return;
            }
        } catch (AliadoNoDisponible noSeSabe) {
            sinRespuesta(o, noSeSabe, ctx);
            return;
        }
        // El aliado nunca la recibio: reenviar con la misma referencia es seguro, salvo que Tesoreria la este cerrando.
        boolean seReenvia = tx.en(() -> datos.conContexto(ctx, dsl -> {
            consultas.anotar(dsl, o.id(), "NO_LA_CONOCE");
            if (resoluciones.hayPendiente(dsl, o.id())) {
                return false;
            }
            ordenes.pasar(dsl, o.id(), List.of("INCIERTA"), "ENVIADA", ahora());
            return true;
        }));
        if (seReenvia) {
            pedirAlAliado(o, ctx);
        }
    }

    private void sinRespuesta(Orden o, AliadoNoDisponible noSeSabe, ContextoSesion ctx) {
        tx.en(() -> datos.conContexto(ctx, dsl -> {
            consultas.anotar(
                    dsl, o.id(), noSeSabe instanceof RespuestaNoVerificable ? "NO_VERIFICABLE" : "SIN_RESPUESTA");
            return ordenes.pasar(dsl, o.id(), List.of("ENVIADA"), "INCIERTA", ahora());
        }));
    }

    private void resolver(Orden o, OperacionDelAliado op, ContextoSesion ctx) {
        switch (op.estado()) {
            case CONFIRMADO -> confirmar(o, Suscripcion.de(op, reloj.hoy()), ctx);
            case RECHAZADO -> rechazar(o, "RECHAZADA_POR_EL_ALIADO", ctx);
            case PENDIENTE ->
                tx.en(() -> datos.conContexto(ctx, dsl -> {
                    consultas.anotar(dsl, o.id(), "EN_TRAMITE");
                    return ordenes.pasar(dsl, o.id(), List.of("INCIERTA"), "ENVIADA", ahora());
                }));
        }
    }

    private void confirmar(Orden o, Suscripcion s, ContextoSesion ctx) {
        try {
            tx.en(() -> datos.conContexto(ctx, dsl -> {
                desenlace.exigirQueCoincida(dsl, o, s);
                return desenlace.porCobrar(dsl, o, s, ahora());
            }));
        } catch (ErrorDeNegocio noCoincide) {
            tx.en(() -> datos.conContexto(ctx, dsl -> {
                consultas.anotar(dsl, o.id(), "NO_COINCIDE");
                return null;
            }));
            throw noCoincide;
        }
    }

    private void rechazar(Orden o, String motivo, ContextoSesion ctx) {
        tx.en(() -> datos.conContexto(ctx, dsl -> desenlace.rechazar(dsl, o, motivo, ctx, ahora())));
        aplicarInstruccion(o, "LIBERAR", ctx);
    }

    // ------------------------------------------------------------------ lectura
    private Orden leer(UUID id, ContextoSesion ctx) {
        return tx.en(() -> datos.conContexto(ctx, dsl -> ordenes.porId(dsl, id).orElseThrow()));
    }

    private Orden propia(UUID id, ContextoSesion ctx) {
        return tx.en(() -> datos.conContexto(ctx, dsl -> ordenes.porId(dsl, id)))
                .filter(x -> ctx.esSistema() || x.usuarioId().equals(ctx.usuarioId()))
                .orElseThrow(() -> Errores.de(122, 1, "Esa orden no existe."));
    }

    private VistaOrden vista(Orden o, ContextoSesion ctx) {
        return tx.en(() -> datos.conContexto(
                ctx,
                dsl -> VistaOrden.de(
                        o,
                        catalogo.porId(dsl, o.productoId()).orElseThrow().codigo(),
                        posiciones
                                .porOrden(dsl, o.id())
                                .map(PosicionRepositorio.Posicion::id)
                                .orElse(null))));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
