package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.erp.dominio.ImporteDeCompra;
import bo.aportaya.erp.infraestructura.CobranzasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-104 · Cobrar una cuenta por cobrar.
 *
 * <p>**No se cobra por encima del saldo** (R-CTB-06). Cobrar de mas no es un error
 * contable menor: es plata que el cliente va a reclamar y que ya no figura como deuda,
 * asi que nadie la ve hasta que llama.
 *
 * <p>La cuenta se lee bajo candado por lo mismo que la factura: dos cobros
 * simultaneos leen el mismo saldo y los dos pasan.
 */
@Service
public class CU104CobrarCuenta {

    private static final CodigoError MISMA_PERSONA = CodigoError.de(104, 5);

    private final Datos datos;
    private final CobranzasRepositorio cobranzas;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU104CobrarCuenta(Datos datos, CobranzasRepositorio cobranzas, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.cobranzas = cobranzas;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public UUID abrir(EntradaCuenta entrada, ContextoSesion ctx) {
        // AP-CU104-07 · R-CTB-30: una factura de publicidad no se cobra dos veces.
        return abrirSiFalta(entrada, ctx)
                .orElseThrow(
                        () -> new ErrorDeNegocio(CodigoError.de(104, 7), "Esa factura ya tiene su cuenta por cobrar."));
    }

    /** Vacio si el origen ya tenia su cuenta: el consumidor de facturas lo toma como hecho, no como error. */
    @Transactional
    public Optional<UUID> abrirSiFalta(EntradaCuenta entrada, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            Optional<UUID> abierta = cobranzas.abrir(
                    dsl,
                    entrada.origenTipo(),
                    entrada.origenId(),
                    entrada.terceroId(),
                    entrada.monto(),
                    entrada.moneda(),
                    entrada.vencimiento(),
                    ctx.usuarioId());
            abierta.ifPresent(id -> {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "erp.cuenta_por_cobrar_abierta",
                                "cuenta_por_cobrar",
                                id,
                                Map.of(
                                        "origenTipo", entrada.origenTipo(),
                                        "monto", entrada.monto().toPlainString(),
                                        "moneda", entrada.moneda(),
                                        "vencimiento", entrada.vencimiento().toString()),
                                UUID.fromString(ctx.traza().id())));
                avisarSiEsDePublicidad(dsl, id, entrada, ctx);
                InformarAlLibro.informar(
                        outbox,
                        dsl,
                        HechoContable.cuentaAbierta(
                                id,
                                reloj.hoy(),
                                entrada.moneda(),
                                entrada.monto(),
                                new HechoContable.Procedencia(entrada.origenTipo(), entrada.origenId())),
                        ctx);
            });
            return abierta;
        });
    }

    /** Publicidad necesita saber que cuenta cobra cada factura suya: no corrige una que ya recibio un cobro. */
    private void avisarSiEsDePublicidad(DSLContext dsl, UUID cuentaId, EntradaCuenta entrada, ContextoSesion ctx) {
        if (!CuentaPorFacturaDePublicidad.ORIGEN.equals(entrada.origenTipo())) {
            return;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "erp.cuenta_de_publicidad_abierta",
                        "cuenta_por_cobrar",
                        cuentaId,
                        Map.of(
                                "cuentaPorCobrarId", cuentaId.toString(),
                                "facturaPublicidadId", entrada.origenId().toString()),
                        UUID.fromString(ctx.traza().id())));
    }

    @Transactional
    public SalidaCobro cobrar(EntradaCobro entrada, ContextoSesion ctx) {

        return datos.conContexto(ctx, dsl -> {
            var cuenta = cobranzas
                    .bloqueada(dsl, entrada.cuentaPorCobrarId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(104, 1), "Esa cuenta por cobrar no existe."));

            // R-CTB-54 · bajo el candado de la cuenta: el reintento ve el cobro del original y responde lo mismo.
            var previo = cobranzas.cobroPorClave(dsl, entrada.cuentaPorCobrarId(), entrada.claveIdempotencia());
            if (previo.isPresent()) {
                return repetido(previo.get(), entrada, cuenta, ctx);
            }
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            if (cuenta.conAnulacion()) {
                throw RechazoDeAnulacion.ANULADO.error();
            }
            // AP-CU104-10 · R-CTB-59: publicidad vuelve a facturar ese consumo; cobrar esta seria cobrarlo dos veces.
            if (cuenta.porCorregir()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(104, 10),
                        "La factura de publicidad de esta cuenta se corrigio y su nota de credito todavia no entro.");
            }
            if ("INCOBRABLE".equals(cuenta.estado())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(104, 3), "Esa cuenta esta dada por incobrable: primero se rehabilita.");
            }

            // AP-CU104-05 · R-CTB-52. Se comprueba aca para explicarlo; quien lo impide es la base.
            if (cuenta.autor() == null) {
                throw new ErrorDeNegocio(
                        MISMA_PERSONA, "No consta quien abrio esta cuenta: antes la reconfirma otra persona.");
            }
            if (cuenta.autor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(MISMA_PERSONA, "El cobro lo registra otra persona que quien abrio la cuenta.");
            }

            // AP-CU104-09: un cobro de cero no cobra nada, y uno con tres decimales no existe.
            ImporteDeCompra.motivoPorElImporte(entrada.monto()).ifPresent(motivo -> {
                throw new ErrorDeNegocio(CodigoError.de(104, 9), motivo);
            });

            BigDecimal cobradoNuevo = cuenta.montoCobrado().add(entrada.monto());
            // AP-CU104-02 · R-CTB-06.
            if (cuenta.saldoCon(cobradoNuevo).signum() < 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(104, 2),
                        "El cobro (%s) excede el saldo pendiente (%s)."
                                .formatted(
                                        entrada.monto().toPlainString(),
                                        cuenta.saldoCon(cuenta.montoCobrado()).toPlainString()));
            }

            UUID cobroId = cobranzas.cobrar(
                    dsl,
                    entrada.cuentaPorCobrarId(),
                    entrada.monto(),
                    cuenta.moneda(),
                    entrada.formaCobro(),
                    cobradoNuevo,
                    cuenta.monto(),
                    ahora,
                    ctx.usuarioId(),
                    entrada.claveIdempotencia());

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "erp.cobro_registrado",
                            "cobro_cuenta_por_cobrar",
                            cobroId,
                            Map.of(
                                    "cuentaPorCobrarId",
                                            entrada.cuentaPorCobrarId().toString(),
                                    "monto", entrada.monto().toPlainString(),
                                    "saldoPendiente",
                                            cuenta.saldoCon(cobradoNuevo).toPlainString()),
                            UUID.fromString(ctx.traza().id())));

            InformarAlLibro.informar(
                    outbox,
                    dsl,
                    HechoContable.cobroRegistrado(
                            cobroId,
                            ahora.atZoneSameInstant(Reloj.ZONA).toLocalDate(),
                            cuenta.moneda(),
                            entrada.monto(),
                            cuenta.procedencia()),
                    ctx);

            return salida(cobroId, cuenta, cobradoNuevo);
        });
    }

    /** El mismo cobro, otra vez: nada se escribe. Con otros datos es otro cobro que reusa la clave, y se rechaza. */
    private static SalidaCobro repetido(
            CobranzasRepositorio.Cobro previo,
            EntradaCobro entrada,
            CobranzasRepositorio.Cuenta cuenta,
            ContextoSesion ctx) {
        if (previo.monto().compareTo(entrada.monto()) != 0
                || !previo.formaCobro().equals(entrada.formaCobro())
                || !ctx.usuarioId().equals(previo.registradoPor())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(104, 6), "Esa clave de idempotencia ya se uso para otro cobro de esta cuenta.");
        }
        // Responder «cobrado» por un cobro anulado le haria creer al cliente que vale.
        if (previo.anulado()) {
            throw RechazoDeAnulacion.ANULADO.error();
        }
        return salida(previo.id(), cuenta, previo.cobradoHasta());
    }

    private static SalidaCobro salida(UUID cobroId, CobranzasRepositorio.Cuenta cuenta, BigDecimal cobrado) {
        return new SalidaCobro(
                cobroId,
                cuenta.id(),
                cuenta.saldoCon(cobrado).signum() <= 0 ? "COBRADA" : "COBRADA_PARCIAL",
                cobrado,
                cuenta.saldoCon(cobrado));
    }

    public record EntradaCuenta(
            String origenTipo, UUID origenId, UUID terceroId, BigDecimal monto, String moneda, LocalDate vencimiento) {}

    /** {@code claveIdempotencia} es la cabecera {@code Idempotency-Key}: un cobro reintentable sin clave se duplica. */
    public record EntradaCobro(UUID cuentaPorCobrarId, BigDecimal monto, String formaCobro, UUID claveIdempotencia) {
        public EntradaCobro {
            Objects.requireNonNull(claveIdempotencia, "el cobro exige su clave de idempotencia");
        }
    }

    public record SalidaCobro(
            UUID cobroId, UUID cuentaPorCobrarId, String estado, BigDecimal cobrado, BigDecimal saldoPendiente) {}
}
