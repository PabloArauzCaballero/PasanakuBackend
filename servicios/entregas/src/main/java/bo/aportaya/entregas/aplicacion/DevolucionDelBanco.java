package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.AsientoDeEntrega;
import bo.aportaya.entregas.dominio.MotivoDeDevolucion;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio.Orden;
import bo.aportaya.entregas.infraestructura.DevolucionRepositorio;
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
 * siempre. No se emite sola.
 *
 * <ul>
 *   <li><b>Ya acreditada</b>: la entrega deja de estar ENTREGADA y salen el contra-asiento y el aviso para el turno.
 *   <li><b>Antes que la confirmacion</b> (los avisos no traen orden): nunca se dio por entregada, asi que no hay nada que
 *       reversar. La confirmacion que llegue despues no la acredita ({@link PagoSobreOrdenCerrada}).
 *   <li><b>Repetida</b>: la misma referencia no hace nada.
 *   <li><b>Lo que no cierra</b> (importe distinto, otra referencia, una orden anulada o rechazada, un intento del que no se
 *       sabe si pago): no se mueve nada y queda una incidencia CRITICA por referencia, para que una persona lo concilie.
 * </ul>
 */
@Service
public class DevolucionDelBanco {

    private static final Logger BITACORA = LoggerFactory.getLogger(DevolucionDelBanco.class);

    private static final String CON_OTRO_INTENTO = "devolvio la plata y hay otro intento del que no se sabe si pago";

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
    private final int slaHoras;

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
        this.slaHoras = (int) sla.toHours();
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
            if (anterior.isPresent()) {
                return anterior.get().equals(entrada.referencia())
                        ? new Salida(Resultado.YA_DEVUELTA, orden.estado())
                        : conciliar(
                                dsl,
                                orden,
                                entrada,
                                RetencionDeOrdenRepositorio.TIPO_CONTRADICCION,
                                "informo otra devolucion, con otra referencia",
                                ahora);
            }
            if (!entrada.monto().equals(orden.monto())) {
                return conciliar(
                        dsl,
                        orden,
                        entrada,
                        RetencionDeOrdenRepositorio.TIPO_MONTO,
                        "devolvio un importe distinto del pagado",
                        ahora);
            }
            var entrega = entregas.bloquear(dsl, orden.entregaId()).orElseThrow();
            if ("ACREDITADA".equals(orden.estado()) && "ENTREGADA".equals(entrega.estado())) {
                return deshacer(dsl, orden, entrega, entrada, ctx, ahora);
            }
            if (RetencionEnVuelo.VIVAS.contains(orden.estado()) || "RETENIDA".equals(orden.estado())) {
                return antesDeLaConfirmacion(dsl, orden, entrega, entrada, ctx, ahora);
            }
            return conciliar(
                    dsl,
                    orden,
                    entrada,
                    RetencionDeOrdenRepositorio.TIPO_CONTRADICCION,
                    "devolvio la plata de una orden " + orden.estado() + " (entrega " + entrega.estado() + ")",
                    ahora);
        });
    }

    private Salida deshacer(
            DSLContext dsl, Orden orden, Entrega entrega, Entrada entrada, ContextoSesion ctx, OffsetDateTime ahora) {
        if (devoluciones.quedaOtroSinDesenlace(dsl, orden.id())) {
            return conciliar(
                    dsl, orden, entrada, RetencionDeOrdenRepositorio.TIPO_CONTRADICCION, CON_OTRO_INTENTO, ahora);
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
        if (devoluciones.quedaOtroSinDesenlace(dsl, orden.id())) {
            retenciones.retener(dsl, orden.id(), RetencionEnVuelo.VIVAS, null);
            return conciliar(
                    dsl,
                    desembolsos.bloquear(dsl, orden.id()).orElseThrow(),
                    entrada,
                    RetencionDeOrdenRepositorio.TIPO_CONTRADICCION,
                    CON_OTRO_INTENTO,
                    ahora);
        }
        String motivo = marcar(dsl, orden, entrada, ahora);
        desembolsos.cerrarIntentoAclarado(dsl, orden.id(), ahora, "FALLIDO", motivo, null);
        String resolucion = "El banco devolvio la plata de la orden (" + motivo + "): ya no hay pago que conciliar.";
        retenciones.resolverIncidenciaDeDesenlace(dsl, orden.id(), resolucion, ahora);
        retenciones.resolverIncidenciasDeCuentaDeOrden(dsl, orden.id(), resolucion, ahora);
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
        return motivo;
    }

    private Salida conciliar(
            DSLContext dsl, Orden orden, Entrada entrada, String tipo, String que, OffsetDateTime ahora) {
        if (!retenciones.hayIncidenciaDeReferencia(dsl, orden.id(), tipo, entrada.referencia())) {
            retenciones.abrirIncidencia(
                    dsl,
                    orden.entregaId(),
                    orden.id(),
                    entrada.referencia(),
                    tipo,
                    "CRITICA",
                    "El banco " + que + ", sobre la orden de desembolso " + orden.id()
                            + ". No se movio nada: conciliar con el proveedor.",
                    slaHoras,
                    ahora);
            BITACORA.warn("CU-28 · devolucion para conciliar: orden={}, estado={}", orden.id(), orden.estado());
        }
        return new Salida(Resultado.PARA_CONCILIAR, orden.estado());
    }
}
