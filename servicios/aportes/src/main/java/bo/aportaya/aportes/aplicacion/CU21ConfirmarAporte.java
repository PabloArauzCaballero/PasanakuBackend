package bo.aportaya.aportes.aplicacion;

import static bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio.ACREDITADO;
import static bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio.EN_PROCESO;

import bo.aportaya.aportes.dominio.SaldoDeLaObligacion;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.RecaudoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-21 · {@code nucleo-financiero} debito el saldo ({@code nucleo_financiero.aporte_aplicado}): recien ahora el pago vale y
 * la cuota queda pagada. Aca, y no al pedir el debito, se mide si el periodo quedo completo.
 *
 * <p>Una sola vez por evento (marca en la misma transaccion) y por pago (sale de {@code EN_PROCESO} una sola vez, R-BIL-30).
 * Un pago que nacio {@code ACREDITADO} (QR, o anterior a este cambio) se deja como esta.
 */
@Service
public class CU21ConfirmarAporte {

    public static final String CONSUMIDOR = "aportes.aportes-aplicados";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e4");

    public enum Resultado {
        CONFIRMADO,
        DUPLICADO,
        YA_CONFIRMADO,
        PAGO_INEXISTENTE,
        /** Se debito un pago que aca se dio por rechazado: las dos fuentes discrepan y lo mira una persona. */
        CONTRADICCION
    }

    public record AporteAplicado(UUID eventoId, UUID correlationId, UUID pagoId, UUID obligacionId) {}

    private final Datos datos;
    private final PagoRepositorio pagos;
    private final PagoEnProcesoRepositorio enProceso;
    private final ObligacionRepositorio obligaciones;
    private final Consumidos consumidos;
    private final AuditoriaRepositorio auditoria;
    private final MoraDeCuotasVencidas mora;
    private final Reloj reloj;
    private final AvisoDePeriodoRecaudado periodoRecaudado;

    public CU21ConfirmarAporte(
            Datos datos,
            PagoRepositorio pagos,
            PagoEnProcesoRepositorio enProceso,
            ObligacionRepositorio obligaciones,
            Consumidos consumidos,
            AuditoriaRepositorio auditoria,
            MoraDeCuotasVencidas mora,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.pagos = pagos;
        this.enProceso = enProceso;
        this.obligaciones = obligaciones;
        this.consumidos = consumidos;
        this.auditoria = auditoria;
        this.mora = mora;
        this.reloj = reloj;
        this.periodoRecaudado = new AvisoDePeriodoRecaudado(new RecaudoRepositorio(), outbox);
    }

    @Transactional
    public Resultado procesar(AporteAplicado e) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            var previo = pagos.ver(dsl, e.pagoId());
            if (previo.isEmpty()) {
                return Resultado.PAGO_INEXISTENTE;
            }
            if (!previo.get().obligacionId().equals(e.obligacionId())) {
                throw new IllegalArgumentException("El pago " + e.pagoId() + " no es de la obligacion del evento.");
            }
            var obligacion = obligaciones
                    .bloquear(dsl, e.obligacionId())
                    .orElseThrow(() -> new IllegalStateException("La obligacion del pago no existe."));
            // Con el candado en la mano se vuelve a mirar: otro evento del mismo pago pudo resolverlo mientras
            // esperaba.
            var pago = pagos.ver(dsl, e.pagoId()).orElseThrow();
            if (!EN_PROCESO.equals(pago.estado())) {
                return PagoEnProcesoRepositorio.RECHAZADO.equals(pago.estado())
                        ? Resultado.CONTRADICCION
                        : Resultado.YA_CONFIRMADO;
            }
            boolean periodoYaCompleto = periodoRecaudado.antes(dsl, obligacion);
            var saldoDespues = new SaldoDeLaObligacion.Estado(
                    obligacion.saldo().esperado(),
                    obligacion.saldo().pagado().mas(pago.monto()),
                    obligacion.saldo().condonado(),
                    obligacion.saldo().cubiertoPorGarantia());
            String estadoSinMora = SaldoDeLaObligacion.estadoSinMora(saldoDespues);
            // La fecha que cuenta es cuando pago la persona, no cuando se debito.
            var pagadoEn = enProceso.pagadoEn(dsl, pago.id()).orElse(ahora);
            if (!enProceso.resolver(dsl, pago.id(), ACREDITADO, "nucleo-financiero debito el saldo")
                    || !obligaciones.acreditar(
                            dsl, obligacion.id(), pago.monto(), estadoSinMora, obligacion.version(), pagadoEn)) {
                throw new IllegalStateException("El pago " + pago.id() + " cambio bajo el candado: se reintenta.");
            }
            String estadoNuevo = mora.alMoverElSaldo(
                    dsl, obligacion.id(), estadoSinMora, MoraDeCuotasVencidas.POR_COBRO_PARCIAL, e.correlationId());
            auditoria.registrar(
                    dsl,
                    "pago",
                    pago.id(),
                    "CAMBIO_ESTADO",
                    null,
                    "SISTEMA",
                    e.correlationId(),
                    "{\"estado\":\"EN_PROCESO\"}",
                    "{\"estado\":\"ACREDITADO\",\"obligacionId\":\"%s\",\"cuota\":\"%s\"}"
                            .formatted(obligacion.id(), estadoNuevo),
                    "nucleo-financiero debito el saldo",
                    ahora);
            periodoRecaudado.siSeCompleto(dsl, periodoYaCompleto, obligacion, e.correlationId(), ahora);
            return Resultado.CONFIRMADO;
        });
    }
}
