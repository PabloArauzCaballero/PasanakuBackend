package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.dominio.RetencionEnReclamo;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.infraestructura.ReclamoDeEntregaRepositorio;
import bo.aportaya.publicidad.infraestructura.ReclamoDeEntregaRepositorio.Reclamo;
import bo.aportaya.publicidad.socios.aplicacion.AutorizacionDeEntrega;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * CU-162 · el negocio que entrego y no recibio el codigo reclama antes de que venza la retencion, y la decision que
 * confirman dos personas en soporte se ejecuta en el nucleo. Primero se congela y recien despues se avisa; la compra no
 * figura pagada hasta que el nucleo devuelve la transaccion.
 */
@Service
public class CU162ReclamoDeEntrega {

    private static final Logger BITACORA = LoggerFactory.getLogger(CU162ReclamoDeEntrega.class);
    private static final ZoneId ZONA = ZoneId.of("America/La_Paz");
    private static final String NEGOCIO = "NEGOCIO";

    private final CU139ComprarAAliado cu;
    private final CompraAAliadoRepositorio compras;
    private final ReclamoDeEntregaRepositorio reclamos;
    private final RetencionEnReclamo retenciones;
    private final BilleteraDeCompras billetera;
    private final AutorizacionDeEntrega autorizacion;
    private final EventosDelReclamo eventos;
    private final int diasParaResponder;
    private final boolean habilitado;

    public CU162ReclamoDeEntrega(
            CU139ComprarAAliado cu,
            CompraAAliadoRepositorio compras,
            ReclamoDeEntregaRepositorio reclamos,
            RetencionEnReclamo retenciones,
            BilleteraDeCompras billetera,
            AutorizacionDeEntrega autorizacion,
            EventosDelReclamo eventos,
            @Value("${aportaya.publicidad.reclamos.dias-habiles-para-responder}") int diasParaResponder,
            @Value("${aportaya.publicidad.reclamos.habilitado}") boolean habilitado) {
        if (diasParaResponder < 1) {
            throw new IllegalStateException(
                    "aportaya.publicidad.reclamos.dias-habiles-para-responder tiene que ser >= 1");
        }
        this.cu = cu;
        this.compras = compras;
        this.reclamos = reclamos;
        this.retenciones = retenciones;
        this.billetera = billetera;
        this.autorizacion = autorizacion;
        this.eventos = eventos;
        this.diasParaResponder = diasParaResponder;
        this.habilitado = habilitado;
    }

    public record Abierto(UUID reclamoId, UUID compraId, OffsetDateTime responderHasta) {}

    // ------------------------------------------------------------------ abrir

    /** Repetirlo devuelve el mismo reclamo: uno por compra. */
    public Abierto reclamar(UUID socioId, UUID compraId, String motivo, ContextoSesion ctx) {
        if (!habilitado) {
            throw yaNoAdmite();
        }
        String texto = motivo.strip();
        Reclamo reclamo = cu.enTransaccion(ctx, dsl -> {
            Compra c = compras.bloqueada(dsl, compraId)
                    .filter(x -> x.socioId().equals(socioId))
                    .orElseThrow(CU139ComprarAAliado::noEncontrada);
            autorizacion.exigir(dsl, c, ctx);
            var previo = reclamos.ver(dsl, compraId);
            if (previo.isPresent()) {
                return previo.get();
            }
            exigirCalendario(dsl);
            if (texto.isEmpty()
                    || c.retencionId().isEmpty()
                    || !reclamos.anotar(
                            dsl,
                            compraId,
                            UUID.fromString(CU139ComprarAAliado.derivada("reclamo", compraId)),
                            texto,
                            ctx.usuarioId(),
                            cu.ahora())) {
                throw yaNoAdmite();
            }
            return reclamos.ver(dsl, compraId).orElseThrow();
        });
        OffsetDateTime hasta = reclamo.responderHasta().orElseGet(() -> congelar(compraId, ctx));
        return new Abierto(reclamo.id(), compraId, hasta);
    }

    /** Congela y, en la misma transaccion en que lo anota, publica el reclamo. Se puede repetir. */
    private OffsetDateTime congelar(UUID compraId, ContextoSesion ctx) {
        var actual = leer(compraId, ctx);
        Respuesta r = retenciones.congelar(
                actual.compra().retencionId().orElseThrow(),
                actual.reclamo().id(),
                CU139ComprarAAliado.derivada("congelar", compraId));
        if (r.resultado() == Resultado.NO_DISPONIBLE) {
            throw CU139ComprarAAliado.noDisponible(r);
        }
        if (r.resultado() != Resultado.HECHO) {
            cu.enTransaccion(ctx, dsl -> {
                reclamos.retirar(dsl, compraId);
                return null;
            });
            BITACORA.info("compra {}: el nucleo no admitio el reclamo ({})", compraId, r.codigo());
            throw yaNoAdmite();
        }
        return cu.enTransaccion(ctx, dsl -> {
            Compra c = compras.bloqueada(dsl, compraId).orElseThrow();
            Reclamo reclamo = reclamos.ver(dsl, compraId).orElseThrow();
            OffsetDateTime hasta = vence(dsl);
            if (reclamos.congelado(dsl, compraId, hasta)) {
                eventos.abierto(dsl, c, reclamo, hasta, ctx);
            }
            return reclamos.ver(dsl, compraId).orElseThrow().responderHasta().orElseThrow();
        });
    }

    // ------------------------------------------------------------------ la decision

    /**
     * Anota la decision dentro de la transaccion del consumidor. Si el codigo cerro antes el reclamo, la decision
     * llego tarde y no se anota: la plata ya siguio al codigo y {@code conversaciones} corrige el ticket con el evento
     * de cierre. Un reclamo que no es de la compra, o la decision contraria a la ya anotada, es un error: se reintenta y
     * queda a la vista.
     */
    public void anotarDecision(DSLContext dsl, UUID compraId, UUID reclamoId, String decision) {
        if (compras.bloqueada(dsl, compraId).isPresent()) {
            if (reclamos.decidir(dsl, compraId, reclamoId, decision)) {
                return;
            }
            var cerradoSinDecision = reclamos.ver(dsl, compraId)
                    .filter(r -> r.id().equals(reclamoId) && r.decision().isEmpty())
                    .flatMap(Reclamo::terminadoEn);
            if (cerradoSinDecision.isPresent()) {
                BITACORA.warn(
                        "compra {}: la decision llego despues de la entrega con codigo y no se ejecuta", compraId);
                return;
            }
        }
        throw new IllegalStateException("decision de un reclamo que no corresponde a la compra " + compraId);
    }

    /** Ejecuta en el nucleo lo decidido. Repetirlo no mueve dinero dos veces. */
    public void ejecutar(UUID compraId, ContextoSesion ctx) {
        var actual = leer(compraId, ctx);
        if (actual.reclamo().terminadoEn().isPresent()) {
            return;
        }
        String decision = actual.reclamo().decision().orElseThrow();
        UUID retencion = actual.compra().retencionId().orElseThrow();
        Respuesta r = retenciones.resolver(
                retencion, actual.reclamo().id(), decision, CU139ComprarAAliado.derivada("resolver-reclamo", compraId));
        exigirHecho(compraId, r);
        if (NEGOCIO.equals(decision)) {
            // El nucleo ya pago al resolver: pagar devuelve esa misma transaccion, que es la prueba del pago.
            Respuesta pago = billetera.pagar(retencion, CU139ComprarAAliado.derivada("pagar", compraId));
            exigirHecho(compraId, pago);
            terminar(compraId, ctx, EventosDelReclamo.A_FAVOR_DEL_NEGOCIO, (dsl, a) -> {
                compras.confirmarEntrega(dsl, compraId, a.reclamo().abiertoPor(), cu.ahora());
                compras.pagada(dsl, compraId, pago.referenciaId().orElseThrow(), cu.ahora());
            });
        } else {
            terminar(
                    compraId,
                    ctx,
                    EventosDelReclamo.A_FAVOR_DEL_CLIENTE,
                    (dsl, a) -> compras.cerrar(
                            dsl, compraId, List.of("RETENIDA"), "LIBERADA", Optional.of("RECLAMO"), true, cu.ahora()));
        }
    }

    /** Lo que quedo a medias. La que falla no frena a las demas. */
    public int retomar(int tope) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(),
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()));
        int hechas = 0;
        for (UUID compraId : cu.enTransaccion(
                sistema, dsl -> reclamos.aMedias(dsl, cu.ahora().minusMinutes(1), tope))) {
            try {
                if (leer(compraId, sistema).reclamo().decision().isPresent()) {
                    ejecutar(compraId, sistema);
                } else {
                    congelar(compraId, sistema);
                }
                hechas++;
            } catch (RuntimeException fallo) {
                BITACORA.warn(
                        "reclamo de la compra {} sin terminar: {}",
                        compraId,
                        fallo.getClass().getSimpleName());
            }
        }
        return hechas;
    }

    private record Actual(Compra compra, Reclamo reclamo) {}

    private Actual leer(UUID compraId, ContextoSesion ctx) {
        Function<DSLContext, Actual> trabajo = dsl -> new Actual(
                compras.ver(dsl, compraId).orElseThrow(),
                reclamos.ver(dsl, compraId).orElseThrow());
        return cu.enTransaccion(ctx, trabajo);
    }

    private void terminar(UUID compraId, ContextoSesion ctx, String resultado, BiConsumer<DSLContext, Actual> cambio) {
        cu.enTransaccion(ctx, dsl -> {
            compras.bloqueada(dsl, compraId);
            var a = new Actual(
                    compras.ver(dsl, compraId).orElseThrow(),
                    reclamos.ver(dsl, compraId).orElseThrow());
            if (reclamos.terminar(dsl, compraId, cu.ahora())) {
                cambio.accept(dsl, a);
                eventos.terminado(dsl, a.compra(), a.reclamo(), resultado, ctx);
            }
            return null;
        });
    }

    private static void exigirHecho(UUID compraId, Respuesta r) {
        if (r.resultado() == Resultado.NO_DISPONIBLE) {
            throw CU139ComprarAAliado.noDisponible(r);
        }
        if (r.resultado() != Resultado.HECHO) {
            BITACORA.error(
                    "compra {}: el nucleo no ejecuto la decision ({}); la mira Operaciones", compraId, r.codigo());
            throw new IllegalStateException("el nucleo no ejecuto la decision de la compra " + compraId);
        }
    }

    private void exigirCalendario(DSLContext dsl) {
        if (!reclamos.hayCalendario(dsl, cu.ahora().atZoneSameInstant(ZONA).getYear())) {
            throw new ErrorDeNegocio(CodigoError.de(162, 9), "No pudimos calcular el plazo del cliente.");
        }
    }

    /** El fin del N-esimo dia habil despues de hoy, en La Paz. */
    private OffsetDateTime vence(DSLContext dsl) {
        LocalDate dia = cu.ahora().atZoneSameInstant(ZONA).toLocalDate();
        var feriados = reclamos.noHabiles(dsl, dia, dia.plusDays(diasParaResponder * 4L + 15));
        for (int habiles = 0; habiles < diasParaResponder; ) {
            dia = dia.plusDays(1);
            if (dia.getDayOfWeek() != DayOfWeek.SATURDAY
                    && dia.getDayOfWeek() != DayOfWeek.SUNDAY
                    && !feriados.contains(dia)) {
                habiles++;
            }
        }
        return dia.atTime(23, 59, 59).atZone(ZONA).toOffsetDateTime();
    }

    static ErrorDeNegocio yaNoAdmite() {
        return new ErrorDeNegocio(CodigoError.de(162, 8), "Esta compra ya no admite un reclamo.");
    }
}
