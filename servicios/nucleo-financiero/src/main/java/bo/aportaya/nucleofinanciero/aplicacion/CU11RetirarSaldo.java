package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-11 · Retirar saldo.
 *
 * <p>**Retencion primero, pago despues. Nunca al reves.** Si se instruyera el pago
 * antes de retener, entre las dos cosas la persona podria gastar el mismo saldo en
 * otra operacion y el retiro saldria contra un disponible que ya no existe. Retener
 * primero cuesta un paso mas y cierra ese hueco entero.
 *
 * <p>Al banco le habla {@link RetirosConProveedor}, fuera de toda transaccion y con la orden ya guardada (condicion 175).
 */
@Service
public class CU11RetirarSaldo {

    private final Datos datos;
    private final OrdenRetiroRepositorio ordenes;
    private final ResolucionDeRetiro resolucion;
    private final SolicitudDeRetiro solicitud;

    // H4.S2.M6 · metricas de negocio, no tecnicas: cuantos retiros se piden, se autorizan (automatico o por
    // aprobacion) y se rechazan (en cualquiera de sus motivos). `withdrawal_*_total`.

    public CU11RetirarSaldo(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            OrdenRetiroRepositorio ordenes,
            CU13RetenerSaldo retenciones,
            CU40EvaluarLimites limites,
            LibroDeBilletera libro,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.custodia.cuenta-puente}") UUID cuentaPuenteDeCustodia,
            MeterRegistry metricas,
            bo.aportaya.nucleofinanciero.dominio.puertos.MonitoreoDeRetiros monitoreo,
            AsientoEspejoDeSalida asientos) {
        this.datos = datos;
        this.ordenes = ordenes;
        Counter retirosSolicitados = Counter.builder("withdrawal_requested_total")
                .description("Retiros solicitados, cualquiera sea su estado inicial")
                .register(metricas);
        Counter retirosAutorizados = Counter.builder("withdrawal_approved_total")
                .description("Retiros que llegaron a AUTORIZADA, automatico o por aprobacion")
                .register(metricas);
        Counter retirosRechazados = Counter.builder("withdrawal_failed_total")
                .description("Retiros rechazados: MFA, limites, proveedor, revision o aprobador")
                .register(metricas);
        this.solicitud = new SolicitudDeRetiro(
                datos,
                cuentas,
                ordenes,
                retenciones,
                limites,
                monitoreo,
                outbox,
                reloj,
                retirosSolicitados,
                retirosAutorizados,
                retirosRechazados);
        this.resolucion = new ResolucionDeRetiro(
                datos,
                cuentas,
                ordenes,
                retenciones,
                libro,
                outbox,
                reloj,
                cuentaPuenteDeCustodia,
                retirosRechazados,
                asientos);
    }

    @Transactional
    public SalidaRetiro solicitar(EntradaRetiro entrada, ContextoSesion ctx) {
        return solicitud.solicitar(entrada, ctx, resolucion);
    }

    @Transactional
    public SalidaPago confirmarPago(UUID ordenId, ContextoSesion ctx) {
        return resolucion.confirmarPago(ordenId, ctx);
    }

    @Transactional
    public SalidaRechazo rechazar(UUID ordenId, String motivo, ContextoSesion ctx) {
        return resolucion.rechazar(ordenId, motivo, ctx);
    }

    public record EntradaRetiro(
            String claveIdempotencia,
            UUID cuentaBilleteraId,
            Dinero monto,
            Dinero costo,
            UUID instrumentoDestinoId,
            boolean mfaVerificado,
            // H2: si vino ALGO en evidenciaMfa/factorMfa, aunque no haya pasado la
            // verificacion — es lo que separa MFA_REQUERIDO (nada) de MFA_INVALIDO
            // (algo, pero no vale).
            boolean evidenciaMfaProvista,
            Optional<UUID> cotizacionId,
            // La persona ya vio que hay uno igual y reciente, y dice que este es otro.
            boolean esOtro) {

        /** Sin decir que es otro. */
        public EntradaRetiro(
                String claveIdempotencia,
                UUID cuentaBilleteraId,
                Dinero monto,
                Dinero costo,
                UUID instrumentoDestinoId,
                boolean mfaVerificado,
                boolean evidenciaMfaProvista,
                Optional<UUID> cotizacionId) {
            this(
                    claveIdempotencia,
                    cuentaBilleteraId,
                    monto,
                    costo,
                    instrumentoDestinoId,
                    mfaVerificado,
                    evidenciaMfaProvista,
                    cotizacionId,
                    false);
        }

        /** Con evidencia de MFA pero sin cotizacion previa aceptada. */
        public EntradaRetiro(
                String claveIdempotencia,
                UUID cuentaBilleteraId,
                Dinero monto,
                Dinero costo,
                UUID instrumentoDestinoId,
                boolean mfaVerificado,
                boolean evidenciaMfaProvista) {
            this(
                    claveIdempotencia,
                    cuentaBilleteraId,
                    monto,
                    costo,
                    instrumentoDestinoId,
                    mfaVerificado,
                    evidenciaMfaProvista,
                    Optional.empty());
        }

        /** Sin cotizacion previa aceptada; quien paso el MFA es quien presento evidencia. */
        public EntradaRetiro(
                String claveIdempotencia,
                UUID cuentaBilleteraId,
                Dinero monto,
                Dinero costo,
                UUID instrumentoDestinoId,
                boolean mfaVerificado) {
            this(
                    claveIdempotencia,
                    cuentaBilleteraId,
                    monto,
                    costo,
                    instrumentoDestinoId,
                    mfaVerificado,
                    mfaVerificado,
                    Optional.empty());
        }

        /** Con cotizacion previa aceptada; quien paso el MFA es quien presento evidencia. */
        public EntradaRetiro(
                String claveIdempotencia,
                UUID cuentaBilleteraId,
                Dinero monto,
                Dinero costo,
                UUID instrumentoDestinoId,
                boolean mfaVerificado,
                Optional<UUID> cotizacionId) {
            this(
                    claveIdempotencia,
                    cuentaBilleteraId,
                    monto,
                    costo,
                    instrumentoDestinoId,
                    mfaVerificado,
                    mfaVerificado,
                    cotizacionId);
        }
    }

    public record SalidaRetiro(
            UUID ordenRetiroId, String estado, Dinero costoRetiro, Dinero montoNeto, UUID retencionId) {}

    public record SalidaPago(UUID ordenRetiroId, UUID transaccionId, Dinero saldoDespues) {}

    public record SalidaRechazo(UUID ordenRetiroId, String motivo, Dinero saldoDespues) {}
}
