package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.aplicacion.AvisosDeCompra.Hecho;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.infraestructura.ComprasAMediasRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * CU-139 · como una compra queda apartada y como se cierra SIN entrega: la persona cancela, la retencion se libera sola o
 * nunca se supo si existio. Parte de {@link CU139ComprarAAliado}, separada por tamano.
 *
 * <p><b>Carrera cancelar vs confirmar</b>: cancelar primero deja su pedido escrito con la compra bloqueada, y recien
 * despues le pide a nucleo que libere. Desde ese momento nadie puede confirmar la entrega; y si la entrega se confirmo
 * antes, cancelar ya no se puede. Sin el pedido escrito el negocio entregaba mientras el saldo volvia a la persona.
 */
final class CierreDeCompra {

    private static final Logger BITACORA = LoggerFactory.getLogger(CierreDeCompra.class);
    private static final String CANCELACION = "CANCELACION";
    private static final String CANCELADA = "CANCELADA";
    private static final String VENCIDA = "VENCIDA";

    private final CU139ComprarAAliado cu;
    private final CompraAAliadoRepositorio compras;
    private final ComprasAMediasRepositorio aMedias;
    private final BilleteraDeCompras billetera;
    private final OperacionesDeCompra operaciones;
    private final AvisosDeCompra avisos;
    private final SaldoDeCompraCerrada saldo;
    private final Duration entreIntentos;

    CierreDeCompra(
            CU139ComprarAAliado cu,
            CompraAAliadoRepositorio compras,
            ComprasAMediasRepositorio aMedias,
            BilleteraDeCompras billetera,
            AvisosDeCompra avisos,
            Duration entreIntentos) {
        this.cu = cu;
        this.compras = compras;
        this.aMedias = aMedias;
        this.billetera = billetera;
        this.avisos = avisos;
        this.entreIntentos = entreIntentos;
        this.saldo = new SaldoDeCompraCerrada(cu, aMedias, billetera);
        this.operaciones = new OperacionesDeCompra(compras);
    }

    /**
     * Nucleo aparto el saldo: la compra pasa a RETENIDA. Si mientras tanto se cerro (por tiempo), el saldo no puede quedar
     * apartado sin compra: se anota y se devuelve en el momento (o se sigue intentando), y esa compra ya no se reabre: con su clave, nucleo contestaria esta misma
     * retencion, ya devuelta.
     */
    Compra apartada(Compra compra, Respuesta r, OffsetDateTime vence, boolean seSupoSola, ContextoSesion ctx) {
        UUID retencion = r.referenciaId().orElseThrow();
        Compra despues = cu.enTransaccion(ctx, dsl -> {
            compras.bloqueada(dsl, compra.id()); // reabrirla y devolver este saldo no pueden cruzarse
            if (compras.retenida(dsl, compra.id(), retencion, r.expiraEn().orElse(vence), cu.ahora())) {
                avisos.decir(dsl, compra, Hecho.APARTADA, ctx);
                if (seSupoSola) {
                    avisos.decir(dsl, compra, Hecho.CONFIRMADA, ctx);
                }
            }
            aMedias.noReabrir(dsl, compra.id(), cu.ahora());
            saldo.anotar(dsl, compra.id(), retencion, entreIntentos); // solo si esta cerrada
            return compras.ver(dsl, compra.id()).orElseThrow();
        });
        if (!"RECHAZADA".equals(despues.estado())) {
            return despues;
        }
        try {
            saldo.devolver(compra.id(), retencion, ctx);
        } catch (CU139ComprarAAliado.BilleteraNoDisponible caida) {
            BITACORA.warn("compra {} cerrada con su saldo apartado ({}): se reintenta", compra.id(), caida.origen());
        }
        throw RechazoDeCompra.por(despues.motivoCierre().orElse(""));
    }

    Compra cancelar(UUID compraId, String clave, ContextoSesion ctx) {
        Compra compra = cu.enTransaccion(ctx, dsl -> {
            Compra c = compras.bloqueada(dsl, compraId)
                    .filter(x -> x.compradaPor().equals(ctx.usuarioId()))
                    .orElseThrow(CU139ComprarAAliado::noEncontrada);
            operaciones.registrar(dsl, c, CANCELACION, clave, cu.ahora());
            if ("LIBERADA".equals(c.estado())) {
                return c;
            }
            if (!"RETENIDA".equals(c.estado())) {
                throw enOtroEstado(c);
            }
            if (ReclamoAlEntregar.abierto(dsl, c.id())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(139, 6),
                        "El negocio dice que te entrego esta compra: mientras soporte no decida, no se cancela.");
            }
            aMedias.pedirCancelacion(dsl, c.id(), cu.ahora());
            return compras.ver(dsl, c.id()).orElseThrow();
        });
        return "LIBERADA".equals(compra.estado()) ? compra : terminarCancelacion(compra, ctx);
    }

    /** El paso que puede repetirse: la clave hacia nucleo sale de la compra y una retencion se libera una sola vez. */
    Compra terminarCancelacion(Compra compra, ContextoSesion ctx) {
        Respuesta r = billetera.liberar(
                compra.retencionId().orElseThrow(), CU139ComprarAAliado.derivada("liberar", compra.id()));
        if (r.resultado() == Resultado.NO_DISPONIBLE) {
            throw CU139ComprarAAliado.noDisponible(r);
        }
        if (r.resultado() != Resultado.HECHO && r.resultado() != Resultado.YA_CERRADA) {
            cu.enTransaccion(ctx, dsl -> aMedias.retirarCancelacion(dsl, compra.id(), cu.ahora()));
            throw new ErrorDeNegocio(CodigoError.de(139, 10), "Tu billetera no permitio cancelar la compra.");
        }
        boolean vencio = r.resultado() == Resultado.YA_CERRADA
                && compra.expiraEn().filter(v -> !v.isAfter(cu.ahora())).isPresent();
        return cu.enTransaccion(ctx, dsl -> {
            liberada(dsl, compra, List.of("RETENIDA"), vencio ? VENCIDA : CANCELADA, ctx);
            Compra despues = compras.ver(dsl, compra.id()).orElseThrow();
            if (!"LIBERADA".equals(despues.estado())) {
                throw enOtroEstado(despues);
            }
            return despues;
        });
    }

    /**
     * {@code nucleo_financiero.retencion_liberada} de una compra (vencio o se cancelo): queda LIBERADA y devuelve su stock
     * UNA vez, con el motivo real. Vale tambien para la que nunca llego a saber que su saldo se habia apartado (todavia
     * PENDIENTE_RETENCION, sin retencion). Si ya estaba cerrada, el UPDATE no toca nada. La deduplicacion por evento la
     * hace el consumidor.
     */
    boolean alLiberarseLaRetencion(DSLContext dsl, UUID compraId, UUID retencionId, ContextoSesion ctx) {
        return compras.bloqueada(dsl, compraId)
                .filter(c -> c.retencionId().map(retencionId::equals).orElse(true))
                .map(c -> {
                    if (c.retencionId().isEmpty()) {
                        compras.retenida(
                                dsl, c.id(), retencionId, cu.ahora(), cu.ahora()); // recien aca se supo cual era
                    }
                    return liberada(
                            dsl,
                            c,
                            List.of("RETENIDA", "ENTREGA_CONFIRMADA"),
                            c.cancelacionPedidaEn().isPresent() ? CANCELADA : VENCIDA,
                            ctx);
                })
                .orElse(false);
    }

    /**
     * La respuesta de nucleo se perdio y nadie reintento: se le pregunta. Mientras no conteste, la compra sigue como esta;
     * desde {@code limite} se cierra igual, pero sin dar por hecho que el saldo volvio: se sigue vigilando. Si dice que no hay nada y el pedido original
     * llega despues, {@link #apartada} lo devuelve en el momento.
     */
    void averiguar(Compra compra, OffsetDateTime limite, ContextoSesion ctx) {
        var consulta = billetera.consultar(compra.id());
        switch (consulta.hallazgo()) {
            case APARTADA -> {
                var vence = consulta.expiraEn().orElseThrow();
                apartada(compra, Respuesta.hecho(consulta.retencionId().orElseThrow(), vence), vence, true, ctx);
            }
            case DEVUELTA ->
                cu.enTransaccion(
                        ctx,
                        dsl -> alLiberarseLaRetencion(
                                dsl, compra.id(), consulta.retencionId().orElseThrow(), ctx));
            case NINGUNA -> sinRespuesta(compra, ctx);
            case NO_DISPONIBLE -> {
                if (cu.ahora().isBefore(limite)) {
                    throw CU139ComprarAAliado.noDisponible(Respuesta.de(Resultado.NO_DISPONIBLE, consulta.codigo()));
                }
                sinRespuesta(compra, ctx);
            }
        }
    }

    /** La vuelve a mirar despues de cerrada: un pedido viejo pudo apartar tarde. */
    void revisarCerrada(Compra compra, ContextoSesion ctx) {
        saldo.revisar(compra, entreIntentos, ctx);
    }

    /** No se sabe de ningun saldo apartado: se cierra, vuelve el stock y se sigue preguntando ({@link SaldoDeCompraCerrada}). */
    private boolean sinRespuesta(Compra compra, ContextoSesion ctx) {
        return cu.enTransaccion(ctx, dsl -> {
            boolean cerro = compras.cerrar(
                    dsl,
                    compra.id(),
                    List.of("PENDIENTE_RETENCION"),
                    "RECHAZADA",
                    Optional.of(RechazoDeCompra.SIN_RESPUESTA),
                    true,
                    cu.ahora());
            if (cerro) {
                avisos.decir(dsl, compra, Hecho.NO_REALIZADA, ctx);
                saldo.vigilar(dsl, compra.id());
            }
            return cerro;
        });
    }

    static ErrorDeNegocio cancelandose() {
        return new ErrorDeNegocio(CodigoError.de(139, 6), "Quien compro pidio cancelar esta compra: no se entrega.");
    }

    private boolean liberada(DSLContext dsl, Compra c, List<String> desde, String motivo, ContextoSesion ctx) {
        boolean cerro = compras.cerrar(dsl, c.id(), desde, "LIBERADA", Optional.of(motivo), true, cu.ahora());
        if (cerro) {
            avisos.decir(dsl, c, Hecho.valueOf(motivo), ctx);
        }
        return cerro;
    }

    private static ErrorDeNegocio enOtroEstado(Compra c) {
        return new ErrorDeNegocio(CodigoError.de(139, 6), "Esta compra ya esta " + c.estado() + ".");
    }
}
