package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.tarifas.dominio.MaximoDevolvible;
import bo.aportaya.tarifas.infraestructura.DevengoRepositorio;
import bo.aportaya.tarifas.infraestructura.DevolucionRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-33 · Devolver comision y emitir nota de credito.
 *
 * <p>Reparar un cobro indebido devolviendo el dinero **y** corrigiendo el documento
 * fiscal. Devolver sin nota de credito deja una factura declarando un ingreso que ya
 * no existe: la plataforma termina pagando impuestos sobre plata que devolvio.
 *
 * <p>La factura **nunca se edita** (R-TAR-10): se emite una nota de credito con su
 * propio CUF. Editar un documento fiscal ya validado es, literalmente, falsificarlo.
 */
@Service
public class CU33DevolverComision {

    private final Datos datos;
    private final DevengoRepositorio devengos;
    private final DevolucionRepositorio devoluciones;
    private final Outbox outbox;
    private final Reloj reloj;
    private final EmisorDeCuf emisorDeCuf;

    public CU33DevolverComision(
            Datos datos,
            DevengoRepositorio devengos,
            DevolucionRepositorio devoluciones,
            Outbox outbox,
            Reloj reloj,
            EmisorDeCuf emisorDeCuf) {
        this.datos = datos;
        this.devengos = devengos;
        this.devoluciones = devoluciones;
        this.outbox = outbox;
        this.reloj = reloj;
        this.emisorDeCuf = emisorDeCuf;
    }

    /** Quien arma el codigo unico del documento fiscal. Se inyecta: no es de este CU. */
    public interface EmisorDeCuf {
        String paraNota(UUID facturaId, OffsetDateTime momento);
    }

    /**
     * Primer acto (cuatro ojos, P-13): alguien SOLICITA la devolucion. No sale plata ni documento: queda
     * {@code SOLICITADA} con quien la pidio (el actor del token) a la espera de que OTRA persona la autorice.
     */
    @Transactional
    public SalidaSolicitud solicitar(EntradaSolicitud entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var devengo = devengos.ver(dsl, entrada.devengoId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(33, 2), "Ese devengo no existe."));

            // R1-01 · R-TAR-11 y R-TAR-18: TODA devolucion de este devengo pasa en fila desde aca. Sin esto, dos
            // pedidos simultaneos calculaban el tope sobre la misma suma y devolvian de mas (8 x Bs 18 sobre Bs 18
            // dejaban Bs 144). Tambien serializa los reintentos con la misma clave; uq_devolucion_comision_clave y
            // tg_devolucion_maxima son el respaldo en la base.
            devoluciones.bloquearDevengo(dsl, devengo.id());
            Moneda moneda = devengo.montoTotal().moneda();
            var previa = devoluciones.porClave(dsl, devengo.id(), entrada.claveIdempotencia(), moneda);
            if (previa.isPresent()) {
                return solicitudRepetida(dsl, previa.get(), entrada, ctx);
            }

            // AP-CU33-02: si nunca se cobro, no hay nada que devolver. Devolver sobre un
            // devengo no cobrado seria regalar plata que nunca entro.
            Dinero cobrado = devengos.cobradoDe(dsl, devengo.id(), moneda);
            if (cobrado.monto().signum() == 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(33, 2), "Ese devengo no tiene cobro: no hay nada que devolver.");
            }

            // AP-CU33-01 · R-TAR-11: contra lo YA devuelto, no contra lo cobrado a secas.
            var maximo = new MaximoDevolvible(cobrado, devoluciones.devueltoDe(dsl, devengo.id(), cobrado.moneda()));
            if (!maximo.admite(entrada.monto())) {
                throw excede(cobrado, maximo);
            }
            exigirFacturaEnviada(dsl, devengo.id());

            var escrita = devoluciones.solicitar(
                    dsl,
                    devengo.id(),
                    ctx.usuarioId(),
                    entrada.motivo(),
                    entrada.detalle(),
                    entrada.monto(),
                    entrada.forma(),
                    entrada.reclamoId().orElse(null),
                    entrada.claveIdempotencia(),
                    ahora);
            if (escrita.isEmpty()) {
                // uq_devolucion_comision_clave capturado: otra transaccion escribio la misma clave entre la busqueda
                // y el INSERT. No se escribe nada: se responde con la que quedo.
                var ganadora = devoluciones
                        .porClave(dsl, devengo.id(), entrada.claveIdempotencia(), moneda)
                        .orElseThrow();
                return solicitudRepetida(dsl, ganadora, entrada, ctx);
            }
            return new SalidaSolicitud(escrita.get(), "SOLICITADA");
        });
    }

    /**
     * Quien pidio esa devolucion, para que quien llama compare contra el actor del token ANTES de entrar a
     * {@link #autorizar} (R-TAR-22). Una devolucion que no existe se rechaza igual que en el segundo acto.
     */
    @Transactional(readOnly = true)
    public UUID solicitadaPor(UUID devolucionId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var devolucion = devoluciones
                    .porId(dsl, devolucionId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(33, 5), "Esa devolucion no existe."));
            if (devolucion.solicitadaPor() == null) {
                throw new ErrorDeNegocio(
                        CodigoError.de(33, 4), "Esa devolucion es anterior al cuatro ojos: no tiene solicitante.");
            }
            return devolucion.solicitadaPor();
        });
    }

    /**
     * Segundo acto: OTRA persona la autoriza, en otra peticion, y recien ahi se devuelve y se emite la nota de
     * credito. La condicion de estado va en el {@code UPDATE}: dos autorizaciones simultaneas ejecutan una sola vez.
     * Autorizar una devolucion ya ejecutada devuelve la misma respuesta y no emite nada otra vez.
     */
    @Transactional
    public SalidaDevolucion autorizar(UUID devolucionId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var encontrada = devoluciones
                    .porId(dsl, devolucionId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(33, 5), "Esa devolucion no existe."));
            // Misma serializacion que el primer acto: el tope se calcula viendo lo que dejo la anterior.
            devoluciones.bloquearDevengo(dsl, encontrada.devengoId());
            var devolucion = devoluciones.porId(dsl, devolucionId).orElseThrow();

            if ("EJECUTADA".equals(devolucion.estado())) {
                return ejecutadaRepetida(dsl, devolucion);
            }
            if (!"SOLICITADA".equals(devolucion.estado())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(33, 5), "La devolucion esta " + devolucion.estado() + ": no se autoriza.");
            }
            // AP-CU33-04 · R-TAR-22: quien la pidio no la autoriza (el controlador lo compara primero; aca se vuelve
            // a exigir porque este caso de uso tambien se llama desde afuera del controlador).
            if (devolucion.solicitadaPor() == null || devolucion.solicitadaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(33, 4), "La devolucion la autoriza otra persona: quien la pidio no puede.");
            }

            Dinero cobrado = devengos.cobradoDe(
                    dsl, devolucion.devengoId(), devolucion.monto().moneda());
            // AP-CU33-01 · R-TAR-11: se vuelve a comprobar al autorizar; entre la solicitud y ahora pudo ejecutarse
            // otra.
            var maximo = new MaximoDevolvible(
                    cobrado, devoluciones.devueltoDe(dsl, devolucion.devengoId(), cobrado.moneda()));
            if (!maximo.admite(devolucion.monto())) {
                throw excede(cobrado, maximo);
            }
            var factura = exigirFacturaEnviada(dsl, devolucion.devengoId());

            if (!devoluciones.ejecutar(dsl, devolucion.id(), ctx.usuarioId(), ahora)) {
                // Otra autorizacion la ejecuto entre la lectura y el UPDATE: se responde con lo que quedo.
                return ejecutadaRepetida(
                        dsl, devoluciones.porId(dsl, devolucionId).orElseThrow());
            }

            String cuf = emisorDeCuf.paraNota(factura.id(), ahora);
            UUID notaId = devoluciones.emitirNotaDeCredito(
                    dsl, factura.id(), devolucion.id(), devolucion.motivo(), devolucion.monto(), cuf, ahora);

            // El devengo NO se edita: es append-only (R-AUD-01). La devolucion vive en
            // su propia fila y el estado corriente se DERIVA de ella. Borrar el ingreso
            // para «dejarlo en cero» perderia la prueba de que se cobro y se devolvio,
            // que es justo lo que hay que poder mostrar.
            boolean total = !maximo.disponible().esMayorQue(devolucion.monto());

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "tarifas.comision_devuelta",
                            "devolucion_comision",
                            devolucion.id(),
                            Map.of(
                                    "devengoId", devolucion.devengoId().toString(),
                                    "monto", devolucion.monto().toString(),
                                    "motivo", devolucion.motivo(),
                                    "total", Boolean.toString(total)),
                            UUID.fromString(ctx.traza().id())));

            // Un error de tarifa o una falla de servicio son perdida operativa: se
            // registran como evento de riesgo, no se archivan como «devolucion mas».
            if ("ERROR_DE_TARIFA".equals(devolucion.motivo()) || "FALLA_DE_SERVICIO".equals(devolucion.motivo())) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "tarifas.riesgo_operativo_detectado",
                                "devolucion_comision",
                                devolucion.id(),
                                Map.of(
                                        "motivo",
                                        devolucion.motivo(),
                                        "monto",
                                        devolucion.monto().toString()),
                                UUID.fromString(ctx.traza().id())));
            }

            return new SalidaDevolucion(
                    devolucion.id(), notaId, cuf, total, maximo.disponible().menos(devolucion.monto()));
        });
    }

    private static ErrorDeNegocio excede(Dinero cobrado, MaximoDevolvible maximo) {
        return new ErrorDeNegocio(
                CodigoError.de(33, 1),
                "La devolucion excede lo cobrado: quedan " + maximo.disponible() + ".",
                Map.of(
                        "cobrado", cobrado.toString(),
                        "yaDevuelto", maximo.yaDevuelto().toString()));
    }

    /**
     * REV1-R2-01 · R-TAR-10: la plata y el papel van atados. Sin factura no hay nota que emitir, y devolver sin ella
     * deja un ingreso declarado que ya no existe: no se devuelve (ambiguedad A5 del PLAN). Una factura emitida offline y
     * sin enviar no admite nota de credito todavia (AP-CU33-03): primero se envia el original.
     */
    private DevolucionRepositorio.Factura exigirFacturaEnviada(org.jooq.DSLContext dsl, UUID devengoId) {
        var factura = devoluciones.facturaDe(dsl, devengoId);
        if (factura.isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(33, 3),
                    "Ese devengo no tiene factura: la devolucion sale con su nota de credito o no sale.",
                    Map.of("motivo", "SIN_FACTURA"));
        }
        if ("EMITIDA_OFFLINE".equals(factura.get().estadoFiscal())
                && factura.get().loteEnvioId() == null) {
            throw new ErrorDeNegocio(
                    CodigoError.de(33, 3),
                    "La factura sigue offline sin enviar: primero se envia y despues se emite la nota.");
        }
        return factura.get();
    }

    /**
     * El reintento de la solicitud devuelve la original. Si la clave se usa para otra cosa (otro monto, otro motivo,
     * otra persona), no es un reintento: es un error del cliente, y no se crea otra solicitud.
     */
    private SalidaSolicitud solicitudRepetida(
            org.jooq.DSLContext dsl,
            DevolucionRepositorio.Devolucion previa,
            EntradaSolicitud entrada,
            ContextoSesion ctx) {
        // R1-05: es reintento solo si es el MISMO pedido, campo por campo.
        boolean mismoPedido = previa.monto().equals(entrada.monto())
                && ctx.usuarioId().equals(previa.solicitadaPor())
                && previa.motivo().equals(entrada.motivo())
                && previa.detalle().equals(entrada.detalle())
                && previa.forma().equals(entrada.forma())
                && previa.reclamoId().equals(entrada.reclamoId());
        if (!mismoPedido) {
            throw new ErrorDeNegocio(
                    CodigoError.de(33, 1), "La clave de idempotencia ya identifica otra devolucion de este devengo.");
        }
        return new SalidaSolicitud(previa.id(), previa.estado());
    }

    /** Autorizar otra vez una ya ejecutada: la misma respuesta, con su nota y lo que queda disponible HOY. */
    private SalidaDevolucion ejecutadaRepetida(org.jooq.DSLContext dsl, DevolucionRepositorio.Devolucion previa) {
        Dinero cobrado =
                devengos.cobradoDe(dsl, previa.devengoId(), previa.monto().moneda());
        Dinero disponibleAntes = cobrado.menos(devoluciones.devueltoAntesDe(dsl, previa.devengoId(), previa));
        Dinero disponibleHoy = cobrado.menos(
                devoluciones.devueltoDe(dsl, previa.devengoId(), previa.monto().moneda()));
        var nota = devoluciones.notaDe(dsl, previa.id());
        return new SalidaDevolucion(
                previa.id(),
                nota.map(DevolucionRepositorio.Nota::id).orElse(null),
                nota.map(DevolucionRepositorio.Nota::cuf).orElse(null),
                !disponibleAntes.esMayorQue(previa.monto()),
                disponibleHoy);
    }

    /**
     * La solicitud. {@code claveIdempotencia}: la {@code Idempotency-Key} de la peticion (B-02, R-TAR-18). El
     * solicitante NO viaja aca: es el actor del token.
     */
    public record EntradaSolicitud(
            UUID devengoId,
            String motivo,
            String detalle,
            Dinero monto,
            String forma,
            Optional<UUID> reclamoId,
            String claveIdempotencia) {

        /** R1-02 · sin clave no hay devolucion: la base tambien la exige (ck_devolucion_comision_clave). */
        public EntradaSolicitud {
            if (claveIdempotencia == null || claveIdempotencia.isBlank()) {
                throw new IllegalArgumentException("Una devolucion de comision exige su clave de idempotencia.");
            }
        }
    }

    public record SalidaSolicitud(UUID devolucionId, String estado) {}

    public record SalidaDevolucion(
            UUID devolucionId, UUID notaCreditoId, String cuf, boolean devolucionTotal, Dinero disponibleRestante) {}
}
