package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.dominio.Descomposicion;
import bo.aportaya.inversiones.dominio.TipoProducto;
import bo.aportaya.inversiones.infraestructura.CatalogoRepositorio;
import bo.aportaya.inversiones.infraestructura.ComprobanteRepositorio;
import bo.aportaya.inversiones.infraestructura.InstruccionRepositorio;
import bo.aportaya.inversiones.infraestructura.OrdenRepositorio;
import bo.aportaya.inversiones.infraestructura.OrdenRepositorio.Orden;
import bo.aportaya.inversiones.infraestructura.PosicionRepositorio;
import bo.aportaya.inversiones.infraestructura.ResolucionRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Las dos formas en que termina una orden que tiene plata apartada: se cobra y nace la inversion, o se libera. Las usan
 * la respuesta del aliado (CU-122) y el cierre a mano de Tesoreria, para que las dos pasen por el mismo lugar.
 *
 * <p>R-INV-11: la inversion NO nace cuando el aliado confirma, sino cuando el libro cobra, en la misma transaccion en que
 * se anota el debito. Con el libro caido la orden queda {@code POR_COBRAR}, con la plata apartada y sin rendimiento.
 */
@Component
public class DesenlaceDeOrden {

    /** Las que todavia no tienen desenlace. */
    static final List<String> ABIERTAS = List.of("CREADA", "RETENIDA", "ENVIADA", "INCIERTA");

    static final String POR_COBRAR = "POR_COBRAR";

    private final OrdenRepositorio ordenes;
    private final CatalogoRepositorio catalogo;
    private final PosicionRepositorio posiciones;
    private final ComprobanteRepositorio comprobantes;
    private final InstruccionRepositorio instrucciones;
    private final ResolucionRepositorio resoluciones;
    private final Outbox outbox;

    public DesenlaceDeOrden(
            OrdenRepositorio ordenes,
            CatalogoRepositorio catalogo,
            PosicionRepositorio posiciones,
            ComprobanteRepositorio comprobantes,
            InstruccionRepositorio instrucciones,
            ResolucionRepositorio resoluciones,
            Outbox outbox) {
        this.ordenes = ordenes;
        this.catalogo = catalogo;
        this.posiciones = posiciones;
        this.comprobantes = comprobantes;
        this.instrucciones = instrucciones;
        this.resoluciones = resoluciones;
        this.outbox = outbox;
    }

    /** AP-CU122-02 si lo que se confirma no es lo que se pidio. */
    void exigirQueCoincida(DSLContext dsl, Orden o, Suscripcion s) {
        ConfirmacionDeSuscripcion.exigirQueCoincida(
                o, s, catalogo.version(dsl, o.versionId()).orElseThrow());
    }

    /** El aliado la tomo: queda escrito lo que dijo y se pide el cobro. @return si la resolvio este actor. */
    boolean porCobrar(DSLContext dsl, Orden o, Suscripcion s, OffsetDateTime ahora) {
        if (!ordenes.porCobrar(
                dsl, o.id(), ABIERTAS, s.transaccion(), s.fechaValor().orElse(null), s.json(), ahora)) {
            return false;
        }
        instrucciones.crear(dsl, "ORDEN", o.id(), "DEBITAR", o.usuarioId(), o.cuentaId(), o.monto(), o.moneda(), ahora);
        resoluciones.descartarPendiente(dsl, o.id(), "El aliado contesto antes: confirmo la inversion.", ahora);
        return true;
    }

    /** No se hizo: se libera entera, si habia algo apartado. @return si la resolvio este actor. */
    boolean rechazar(DSLContext dsl, Orden o, String motivo, ContextoSesion ctx, OffsetDateTime ahora) {
        if (!ordenes.rechazar(dsl, o.id(), ABIERTAS, motivo, ahora)) {
            return false;
        }
        boolean habiaRetenido = instrucciones
                .deOrigen(dsl, o.id(), "RETENER")
                .filter(i -> "APLICADA".equals(i.estado()))
                .isPresent();
        if (habiaRetenido) {
            instrucciones.crear(
                    dsl, "ORDEN", o.id(), "LIBERAR", o.usuarioId(), o.cuentaId(), o.monto(), o.moneda(), ahora);
        }
        resoluciones.descartarPendiente(dsl, o.id(), "El aliado contesto antes: no la acepto.", ahora);
        evento(dsl, "inversiones.orden_rechazada", "orden_inversion", o.id(), Map.of("motivo", motivo), ctx);
        return true;
    }

    /** El debito quedo aplicado: recien ahora hay inversion. Repetirlo no hace nada. */
    void constituir(DSLContext dsl, UUID ordenId, ContextoSesion ctx, OffsetDateTime ahora) {
        Orden o = ordenes.porIdBloqueando(dsl, ordenId).orElseThrow();
        if (!POR_COBRAR.equals(o.estado())) {
            return; // confirmada antes de que existiera POR_COBRAR: su posicion ya nacio
        }
        Suscripcion s = Suscripcion.leer(ordenes.confirmacionDe(dsl, ordenId).orElseThrow());
        var p = catalogo.porId(dsl, o.productoId()).orElseThrow();
        var c = catalogo.version(dsl, o.versionId()).orElseThrow();
        boolean dpf = p.tipo() == TipoProducto.DPF;
        BigDecimal cuotas = dpf ? null : s.cuotas().orElseThrow();
        BigDecimal valorEntrada = dpf ? null : s.valorCuota().orElseThrow();
        LocalDate vencimiento = dpf ? s.vencimiento().orElseThrow() : null;
        UUID posicionId = posiciones.crear(
                dsl,
                o.usuarioId(),
                o.productoId(),
                o.versionId(),
                o.id(),
                p.tipo(),
                o.monto(),
                o.moneda(),
                cuotas,
                valorEntrada,
                s.constitucion(),
                vencimiento,
                s.posicionExterna(),
                ahora);
        comprobantes.emitir(
                dsl,
                posicionId,
                o.usuarioId(),
                "SUSCRIPCION",
                o.id(),
                Descomposicion.suscripcion(o.monto()),
                o.moneda(),
                c.origen(),
                ahora);
        ordenes.pasar(dsl, o.id(), List.of(POR_COBRAR), "CONFIRMADA", ahora);
        evento(
                dsl,
                "inversiones.posicion_constituida",
                "posicion_inversion",
                posicionId,
                Map.of("ordenId", o.id().toString()),
                ctx);
    }

    private void evento(
            DSLContext dsl, String tipo, String agregado, UUID id, Map<String, Object> carga, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        tipo, agregado, id, carga, UUID.fromString(ctx.traza().id())));
    }
}
