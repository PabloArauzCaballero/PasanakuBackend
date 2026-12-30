package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.infraestructura.AnulacionesRepositorio;
import bo.aportaya.erp.infraestructura.AnulacionesRepositorio.MovimientoDeDocumento;
import bo.aportaya.erp.infraestructura.AnulacionesRepositorio.Pedido;
import bo.aportaya.erp.infraestructura.AnulacionesRepositorio.Pendiente;
import bo.aportaya.erp.infraestructura.CobranzasRepositorio;
import bo.aportaya.erp.infraestructura.PresupuestoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-210 · Anular una factura, un pago, una cuenta por cobrar o un cobro (R-CTB-18). El documento no se toca: una persona pide la
 * anulacion con su motivo y otra la confirma. Recien ahi deja de contar, y el libro recibe el hecho para su contra-asiento.
 *
 * <p>**Mientras espera, un pago sigue contando como pagado y un cobro como cobrado**: si no, se podria pagar o cobrar de
 * nuevo algo que quizas si se movio.
 */
@Service
public class CU210AnularDocumento {

    private final Datos datos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final AnulacionesRepositorio anulaciones = new AnulacionesRepositorio();
    private final PresupuestoRepositorio presupuestos = new PresupuestoRepositorio();
    private final CobranzasRepositorio cobranzas = new CobranzasRepositorio();

    public CU210AnularDocumento(Datos datos, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public UUID pedir(EntradaAnulacion entrada, ContextoSesion ctx) {
        return conRechazos(() -> datos.conContexto(
                ctx,
                dsl -> anulaciones.pedir(
                        dsl,
                        new Pedido(
                                entrada.tipo().name(),
                                entrada.documentoId(),
                                entrada.motivo().strip(),
                                entrada.caso().map(Enum::name).orElse(null),
                                entrada.numeroDevolucion().map(String::strip).orElse(null),
                                entrada.sinOtraPersona()),
                        ctx.usuarioId(),
                        ahora())));
    }

    @Transactional
    public void resolver(Tipo tipo, UUID documentoId, Resultado resultado, ContextoSesion ctx) {
        conRechazos(() -> datos.conContexto(ctx, dsl -> {
            UUID anulacionId = anulaciones
                    .pendienteDe(dsl, tipo.name(), documentoId)
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(210, 6), "Ese documento no tiene una anulacion esperando respuesta."));
            try {
                anulaciones.resolver(dsl, anulacionId, resultado.name(), ctx.usuarioId(), ahora());
            } catch (org.jooq.exception.IntegrityConstraintViolationException
                    | org.springframework.dao.DataIntegrityViolationException e) {
                throw new ErrorDeNegocio(
                        CodigoError.de(210, 6), "Otra persona ya respondio esa anulacion. Mira como quedo.");
            }
            if (resultado == Resultado.CONFIRMADA) {
                if (tipo == Tipo.FACTURA) {
                    presupuestos.devolver(dsl, documentoId);
                }
                informarAlLibro(dsl, tipo, documentoId, anulacionId, ctx);
                if (tipo == Tipo.CUENTA_POR_COBRAR) {
                    avisarSiEsDePublicidad(dsl, documentoId, ctx);
                }
                if (tipo == Tipo.COBRO) {
                    avisarSiQuedoSinCobros(dsl, documentoId, ctx);
                }
            }
            return null;
        }));
    }

    /** Anulada su cuenta, publicidad puede volver a facturar ese consumo si corrige la factura. */
    private void avisarSiEsDePublicidad(DSLContext dsl, UUID cuentaId, ContextoSesion ctx) {
        cobranzas
                .bloqueada(dsl, cuentaId)
                .map(CobranzasRepositorio.Cuenta::procedencia)
                .filter(p -> CuentaPorFacturaDePublicidad.ORIGEN.equals(p.tipo()))
                .ifPresent(p -> AvisosDeCuentaDePublicidad.cuentaAnulada(outbox, dsl, cuentaId, p.id(), ctx));
    }

    /** Anulado el ultimo cobro de una factura de publicidad, se avisa; con otros cobros vigentes, no. */
    private void avisarSiQuedoSinCobros(DSLContext dsl, UUID cobroId, ContextoSesion ctx) {
        cobranzas
                .cuentaDelCobro(dsl, cobroId)
                .flatMap(cuentaId -> cobranzas.bloqueada(dsl, cuentaId))
                .filter(c -> CuentaPorFacturaDePublicidad.ORIGEN.equals(
                        c.procedencia().tipo()))
                .filter(c -> c.montoCobrado().signum() == 0)
                .ifPresent(c -> AvisosDeCuentaDePublicidad.sinCobros(
                        outbox, dsl, c.id(), c.procedencia().id(), ctx));
    }

    /** El libro asienta el contra-asiento del original. Lo que nunca se informo no tiene asiento que revertir. */
    private void informarAlLibro(DSLContext dsl, Tipo tipo, UUID documentoId, UUID anulacionId, ContextoSesion ctx) {
        anulaciones
                .hechoInformado(dsl, documentoId)
                .ifPresent(hecho -> outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "erp.hecho_contable_anulado",
                                "comprobante_erp",
                                documentoId,
                                Map.of(
                                        "hecho", hecho,
                                        "origenTipo", tipo.origenTipo,
                                        "origenId", documentoId.toString(),
                                        "anulacionId", anulacionId.toString(),
                                        "fecha", reloj.hoy().toString()),
                                UUID.fromString(ctx.traza().id()))));
    }

    @Transactional(readOnly = true)
    public Pagina pendientes(
            Optional<OffsetDateTime> despuesDe, Optional<UUID> despuesDeId, int limite, ContextoSesion ctx) {
        if (despuesDe.isPresent() != despuesDeId.isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(210, 9), "El cursor va entero: fecha e identificador.");
        }
        var items = datos.conContexto(
                ctx,
                dsl -> anulaciones.pendientes(
                        dsl, ctx.usuarioId(), despuesDe.orElse(null), despuesDeId.orElse(null), limite));
        return new Pagina(items.stream().map(CU210AnularDocumento::fila).toList(), items.size() == limite);
    }

    @Transactional(readOnly = true)
    public List<Movimiento> pagosDe(UUID facturaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> anulaciones.pagosDe(dsl, facturaId, ctx.usuarioId())).stream()
                .map(CU210AnularDocumento::fila)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Movimiento> cobrosDe(UUID cuentaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> anulaciones.cobrosDe(dsl, cuentaId)).stream()
                .map(CU210AnularDocumento::fila)
                .toList();
    }

    private static AnulacionPendiente fila(Pendiente p) {
        return new AnulacionPendiente(
                p.id(),
                Tipo.valueOf(p.tipo()),
                p.documentoId(),
                Optional.ofNullable(p.numero()),
                Optional.ofNullable(p.razonSocial()),
                ConsultarListadosDeErp.dinero(p.monto(), p.moneda()),
                p.motivo(),
                Optional.ofNullable(p.caso()).map(Caso::valueOf),
                p.solicitadaEn(),
                p.pedidaPorLaSesion(),
                p.sinOtraPersona());
    }

    private static Movimiento fila(MovimientoDeDocumento p) {
        return new Movimiento(
                p.id(),
                ConsultarListadosDeErp.dinero(p.monto(), p.moneda()),
                p.forma(),
                Optional.ofNullable(p.numeroComprobante()),
                p.fecha(),
                p.estado(),
                Optional.ofNullable(p.asientoContableId()),
                p.anulacionSinAsentar(),
                Optional.ofNullable(p.reemplazaA()),
                p.porReemplazar(),
                p.registradoPorLaSesion());
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private static <T> T conRechazos(Supplier<T> accion) {
        try {
            return accion.get();
        } catch (org.jooq.exception.DataAccessException | org.springframework.dao.DataAccessException e) {
            throw RechazoDeAnulacion.traducir(e);
        }
    }

    public enum Tipo {
        FACTURA("FACTURA_PROVEEDOR"),
        PAGO("PAGO_PROVEEDOR"),
        CUENTA_POR_COBRAR("CUENTA_POR_COBRAR"),
        COBRO("COBRO_ERP");

        private final String origenTipo;

        Tipo(String origenTipo) {
            this.origenTipo = origenTipo;
        }
    }

    public enum Caso {
        DINERO_VOLVIO,
        NUNCA_SALIO,
        NUNCA_ENTRO,
        /** El dinero salio y el pago se cargo mal: se vuelve a cargar una vez, con el mismo comprobante (R-CTB-57). */
        DATO_EQUIVOCADO
    }

    public enum Resultado {
        CONFIRMADA,
        DESCARTADA
    }

    public record EntradaAnulacion(
            Tipo tipo,
            UUID documentoId,
            String motivo,
            Optional<Caso> caso,
            Optional<String> numeroDevolucion,
            boolean sinOtraPersona) {

        public EntradaAnulacion(
                Tipo tipo, UUID documentoId, String motivo, Optional<Caso> caso, Optional<String> numeroDevolucion) {
            this(tipo, documentoId, motivo, caso, numeroDevolucion, false);
        }
    }

    public record AnulacionPendiente(
            UUID anulacionId,
            Tipo tipo,
            UUID documentoId,
            Optional<String> numero,
            Optional<String> terceroRazonSocial,
            bo.aportaya.plataforma.dominio.Dinero monto,
            String motivo,
            Optional<Caso> caso,
            OffsetDateTime solicitadaEn,
            boolean pedidaPorLaSesion,
            boolean sinOtraPersona) {}

    public record Pagina(List<AnulacionPendiente> items, boolean hayMas) {}

    /** Un pago de una factura o un cobro de una cuenta. {@code numeroComprobante} solo lo lleva el pago. */
    public record Movimiento(
            UUID id,
            bo.aportaya.plataforma.dominio.Dinero monto,
            String forma,
            Optional<String> numeroComprobante,
            OffsetDateTime fecha,
            String estado,
            Optional<UUID> asientoContableId,
            boolean anulacionSinAsentar,
            Optional<UUID> reemplazaA,
            boolean porReemplazar,
            boolean registradoPorLaSesion) {}
}
