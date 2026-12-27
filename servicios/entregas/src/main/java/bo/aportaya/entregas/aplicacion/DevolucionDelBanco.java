package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.AsientoDeEntrega;
import bo.aportaya.entregas.dominio.MotivoDeDevolucion;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio.Orden;
import bo.aportaya.entregas.infraestructura.DevolucionRepositorio;
import bo.aportaya.entregas.infraestructura.DevolucionRepositorio.Hecho;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio.Entrega;
import bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-28 · el banco devolvio la plata de una orden (cuenta cerrada, titular que no coincide). La orden queda {@code
 * DEVUELTA_POR_BANCO}, que es final, y la entrega vuelve a estar por pagar: una persona emite OTRA orden con los controles de
 * siempre. No se emite sola. Se libera solo cuando cada pago hecho o posible tiene su devolucion (R-DES-10).
 *
 * <ul>
 *   <li><b>Ya acreditada</b>: la entrega deja de estar ENTREGADA y salen el contra-asiento y el aviso para el turno.
 *   <li><b>Antes que la confirmacion</b> (los avisos no traen orden): nunca se dio por entregada, asi que no hay nada que
 *       reversar. La confirmacion que llegue despues no la acredita ({@link PagoSobreOrdenCerrada}).
 *   <li><b>Repetida</b>: la misma referencia no hace nada.
 *   <li><b>Lo que no cierra</b> (importe distinto, otra referencia, una que ya uso otra orden o que no entra en la columna, una orden
 *       anulada o rechazada, otro pago hecho o posible sin su devolucion): no se mueve nada y queda una incidencia CRITICA por
 *       referencia, para que una persona lo concilie ({@link PorConciliar}).
 * </ul>
 */
@Service
public class DevolucionDelBanco {

    private static final Logger BITACORA = LoggerFactory.getLogger(DevolucionDelBanco.class);

    private static final String CON_OTRO_PAGO =
            "devolvio la plata de un pago y hay otro, hecho o posible, sin su devolucion";
    private static final String CUBIERTO = "Cada pago de la orden, hecho o posible, tiene su devolucion.";

    public enum Resultado {
        DEVUELTA,
        YA_DEVUELTA,
        PARA_CONCILIAR
    }

    public record Entrada(UUID ordenId, String referencia, String codigoDelBanco, Dinero monto) {}

    public record Salida(Resultado resultado, String estadoDeLaOrden) {}

    private final Datos datos;
    private final DesembolsoRepositorio desembolsos;
    private final DevolucionRepositorio devoluciones;
    private final EntregaRepositorio entregas;
    private final RetencionDeOrdenRepositorio retenciones;
    private final Outbox outbox;
    private final Reloj reloj;
    private final PorConciliar porConciliar;

    public DevolucionDelBanco(
            Datos datos,
            DesembolsoRepositorio desembolsos,
            DevolucionRepositorio devoluciones,
            EntregaRepositorio entregas,
            RetencionDeOrdenRepositorio retenciones,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.incidencia-cuenta-destino.sla}") Duration sla) {
        this.datos = datos;
        this.desembolsos = desembolsos;
        this.devoluciones = devoluciones;
        this.entregas = entregas;
        this.retenciones = retenciones;
        this.outbox = outbox;
        this.reloj = reloj;
        this.porConciliar = new PorConciliar(devoluciones, retenciones, (int) sla.toHours());
    }

    @Transactional
    public Salida anotar(Entrada entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            // Con candado: dos avisos de la misma orden, o la devolucion y la confirmacion, se ponen en fila.
            var orden = desembolsos
                    .bloquear(dsl, entrada.ordenId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(28, 5), "Esa orden no existe."));
            var anterior = devoluciones.referenciaDeDevolucion(dsl, orden.id());
            if (anterior.isPresent() && anterior.get().equals(entrada.referencia())) {
                return new Salida(Resultado.YA_DEVUELTA, orden.estado());
            }
            if (PorConciliar.noEntra(entrada.referencia())) {
                return porConciliar.sinReferenciaValida(dsl, orden, entrada, ahora);
            }
            if (!entrada.monto().equals(orden.monto())) {
                return porConciliar.anotar(
                        dsl,
                        orden,
                        entrada,
                        Hecho.DEVOLUCION_DE_OTRO_IMPORTE,
                        "devolvio un importe distinto del pagado",
                        ahora);
            }
            if (anterior.isPresent()) {
                return otraDevolucion(dsl, orden, entrada, ahora);
            }
            // Antes de marcar: la referencia es unica en la base, y con una ya usada no se sabe de que orden es la plata.
            if (devoluciones.usadaEnOtraOrden(dsl, orden.id(), entrada.referencia())) {
                return porConciliar.conReferenciaDeOtra(dsl, orden, entrada, ahora);
            }
            return aplicar(dsl, orden, entrada, ctx, ahora);
        });
    }

    /**
     * Despues de un aviso que aclara un intento: si las devoluciones que ya estaban anotadas cubren todo lo pagado o posible, se
     * aplica la primera. Vacio si no hay nada que aplicar; repetirlo no hace nada.
     */
    @Transactional
    public Optional<Salida> recalcular(UUID ordenId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var orden = desembolsos.bloquear(dsl, ordenId).orElseThrow();
            if (!List.of("ACREDITADA", "RETENIDA").contains(orden.estado())
                    || devoluciones.pagosSinDevolver(dsl, ordenId, null) > 0) {
                return Optional.empty();
            }
            return devoluciones.porConciliar(dsl, ordenId).stream()
                    .filter(d -> !devoluciones.yaAnotada(
                                    dsl, ordenId, d.referencia(), Hecho.DEVOLUCION_DE_OTRO_IMPORTE)
                            && !devoluciones.usadaEnOtraOrden(dsl, ordenId, d.referencia()))
                    .findFirst()
                    .map(d -> aplicar(
                            dsl, orden, new Entrada(ordenId, d.referencia(), d.motivo(), orden.monto()), ctx, ahora));
        });
    }

    private Salida aplicar(DSLContext dsl, Orden orden, Entrada entrada, ContextoSesion ctx, OffsetDateTime ahora) {
            var entrega = entregas.bloquear(dsl, orden.entregaId()).orElseThrow();
            if ("ACREDITADA".equals(orden.estado()) && "ENTREGADA".equals(entrega.estado())) {
                return deshacer(dsl, orden, entrega, entrada, ctx, ahora);
            }
            if (RetencionEnVuelo.VIVAS.contains(orden.estado()) || "RETENIDA".equals(orden.estado())) {
                return antesDeLaConfirmacion(dsl, orden, entrega, entrada, ctx, ahora);
            }
            return porConciliar.anotar(
                    dsl,
                    orden,
                    entrada,
                    Hecho.DEVOLUCION,
                    "devolvio la plata de una orden " + orden.estado() + " (entrega " + entrega.estado() + ")",
                    ahora);
    }

    /** De una orden ya liberada vuelve mas plata: o es de un segundo pago que faltaba explicar, o no se sabe de que es. */
    private Salida otraDevolucion(DSLContext dsl, Orden orden, Entrada entrada, OffsetDateTime ahora) {
        boolean faltaba = devoluciones.pagosSinDevolver(dsl, orden.id(), null) > 0;
        var salida = porConciliar.anotar(
                dsl,
                orden,
                entrada,
                Hecho.DEVOLUCION,
                "informo otra devolucion, con otra referencia",
                ahora);
        if (faltaba && devoluciones.pagosSinDevolver(dsl, orden.id(), null) <= 0) {
            devoluciones.resolverIncidencias(dsl, orden.id(), CUBIERTO, ahora);
            return new Salida(Resultado.YA_DEVUELTA, orden.estado());
        }
        return salida;
    }

    private Salida deshacer(
            DSLContext dsl, Orden orden, Entrega entrega, Entrada entrada, ContextoSesion ctx, OffsetDateTime ahora) {
        if (devoluciones.pagosSinDevolver(dsl, orden.id(), entrada.referencia()) > 0) {
            return porConciliar.anotar(dsl, orden, entrada, Hecho.DEVOLUCION, CON_OTRO_PAGO, ahora);
        }
        String motivo = marcar(dsl, orden, entrada, ahora);
        boolean movida = entregas.cambiarEstado(
                dsl,
                entrega.id(),
                entrega.estado(),
                List.of("ENTREGADA"),
                "AUTORIZADA",
                entrega.version(),
                "El banco devolvio el desembolso (" + motivo + "): la entrega vuelve a estar por pagar",
                RegistroDelFondeo.autorDe(ctx),
                ahora);
        if (!movida || !devoluciones.quitarElPagoDeLaEntrega(dsl, entrega.id())) {
            throw new IllegalStateException("CU-28 · la entrega " + entrega.id() + " cambio al devolverla");
        }
        var asiento = new AsientoDeEntrega(
                orden.entregaId(),
                orden.monto(),
                entregas.deduccionesVigentes(
                        dsl, orden.entregaId(), orden.monto().moneda()));
        UUID traza = UUID.fromString(ctx.traza().id());
        EventosDeLaDevolucion.deshacerLaEntrega(
                dsl,
                outbox,
                orden,
                entrega,
                asiento,
                devoluciones.numeroDePago(dsl, orden.entregaId(), orden.id()),
                ahora,
                traza);
        EventosDeLaDevolucion.devuelto(
                dsl, outbox, orden, entrega, entregas.usuarioBeneficiario(dsl, entrega.id()), motivo, ahora, traza);
        BITACORA.warn("CU-28 · el banco devolvio una entrega acreditada: orden={}, motivo={}", orden.id(), motivo);
        return new Salida(Resultado.DEVUELTA, DevolucionRepositorio.DEVUELTA);
    }

    private Salida antesDeLaConfirmacion(
            DSLContext dsl, Orden orden, Entrega entrega, Entrada entrada, ContextoSesion ctx, OffsetDateTime ahora) {
        if (devoluciones.pagosSinDevolver(dsl, orden.id(), entrada.referencia()) > 0) {
            retenciones.retener(dsl, orden.id(), RetencionEnVuelo.VIVAS, null);
            return porConciliar.anotar(
                    dsl,
                    desembolsos.bloquear(dsl, orden.id()).orElseThrow(),
                    entrada,
                    Hecho.DEVOLUCION,
                    CON_OTRO_PAGO,
                    ahora);
        }
        String motivo = marcar(dsl, orden, entrada, ahora);
        EventosDeLaDevolucion.devuelto(
                dsl,
                outbox,
                orden,
                entrega,
                entregas.usuarioBeneficiario(dsl, entrega.id()),
                motivo,
                ahora,
                UUID.fromString(ctx.traza().id()));
        BITACORA.warn(
                "CU-28 · el banco devolvio una orden sin confirmar: orden={}, desde={}, motivo={}",
                orden.id(),
                orden.estado(),
                motivo);
        return new Salida(Resultado.DEVUELTA, DevolucionRepositorio.DEVUELTA);
    }

    private String marcar(DSLContext dsl, Orden orden, Entrada entrada, OffsetDateTime ahora) {
        String motivo = MotivoDeDevolucion.de(entrada.codigoDelBanco());
        if (!devoluciones.devolver(dsl, orden.id(), orden.estado(), entrada.referencia(), motivo, ahora)) {
            throw new IllegalStateException("CU-28 · la orden " + orden.id() + " cambio al devolverla");
        }
        // Cada pago posible tiene su devolucion: ya no queda ninguno por aclarar.
        while (desembolsos
                .cerrarIntentoAclarado(dsl, orden.id(), ahora, "FALLIDO", motivo, null, null)
                .isPresent()) {
            BITACORA.info("CU-28 · intento aclarado por la devolucion: orden={}", orden.id());
        }
        devoluciones.resolverIncidencias(dsl, orden.id(), CUBIERTO, ahora);
        return motivo;
    }
}
