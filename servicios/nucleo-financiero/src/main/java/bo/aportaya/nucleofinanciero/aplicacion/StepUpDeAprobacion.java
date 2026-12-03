package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.EvidenciaDeOperador;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * B-20 (EJEC10) · La segunda firma de un retiro (ADR-049) se confirma con el segundo factor del OPERADOR que aprueba
 * o rechaza, verificado en el servidor (regla 95.6.1). Reusa los codigos del retiro: AP-CU11-02 MFA_REQUERIDO y
 * AP-CU11-07 MFA_INVALIDO.
 *
 * <p><b>Convivencia declarada</b> (contrato 2.x de nucleo-financiero, regla 96.4.1): {@code evidenciaMfa} es opcional
 * hasta {@code aportaya.step-up.operadores.exigido-desde}; antes de esa fecha, sin evidencia pasa con aviso en la
 * bitacora; una evidencia presente se valida y se consume siempre. R10-16: esa fecha es configuracion validada al
 * arrancar (falla si falta o es invalida), documentada en {@code docs/operacion/step-up-corte.md} (P-18, Pablo). R10-03: la evidencia confirma el acto
 * (aprobar o rechazar), la orden y su monto.
 *
 * <p>Se llama DENTRO de la transaccion de la aprobacion y con el contexto del aprobador ya fijado (defecto #555/#556):
 * el {@code jti} se consume en {@code evidencia_mfa_consumida} y, si la aprobacion revierte, no se gasto. El reintento
 * con la misma {@code Idempotency-Key} devuelve el recibo ANTES de llegar aca: no pide otra firma.
 */
@Component
public class StepUpDeAprobacion {

    private static final Logger BITACORA = LoggerFactory.getLogger(StepUpDeAprobacion.class);
    private static final String PROPOSITO = "ADMIN";

    private final EvidenciaDeOperador evidencias;
    private final EvidenciaMfaConsumidaRepositorio consumos;
    private final OffsetDateTime exigidoDesde;

    public StepUpDeAprobacion(
            EvidenciaDeOperador evidencias,
            EvidenciaMfaConsumidaRepositorio consumos,
            @Value("${aportaya.step-up.operadores.exigido-desde}") String exigidoDesde) {
        this.evidencias = evidencias;
        this.consumos = consumos;
        if (exigidoDesde == null || exigidoDesde.isBlank()) {
            // Regla 90.3.4: sin el corte declarado no se arranca con uno inventado.
            throw new IllegalStateException(
                    "aportaya.step-up.operadores.exigido-desde es obligatorio (ISO-8601 con zona)");
        }
        try {
            this.exigidoDesde = OffsetDateTime.parse(exigidoDesde);
        } catch (DateTimeParseException e) {
            throw new IllegalStateException(
                    "aportaya.step-up.operadores.exigido-desde no es una fecha ISO-8601 con zona: " + exigidoDesde, e);
        }
        // R10-16: el corte es CONFIGURACION (la fecha la decide Pablo, P-18), validada al arrancar y visible: se
        // registra al iniciar. Runbook: docs/operacion/step-up-corte.md.
        BITACORA.info(
                "Step-up de operadores obligatorio desde {} (aportaya.step-up.operadores.exigido-desde)",
                this.exigidoDesde);
    }

    public OffsetDateTime exigidoDesde() {
        return exigidoDesde;
    }

    /** {@code autorizar}: aprobar (true) o rechazar (false); {@code monto}: lo solicitado en la orden. */
    public void exigir(
            DSLContext dsl,
            ContextoSesion ctx,
            UUID ordenId,
            boolean autorizar,
            Dinero monto,
            String evidencia,
            OffsetDateTime ahora) {
        if (evidencia == null || evidencia.isBlank()) {
            if (ahora.isBefore(exigidoDesde)) {
                BITACORA.warn(
                        "Step-up ausente en convivencia (obligatorio desde {}): aprobacion de retiro orden={}, operador={}",
                        exigidoDesde,
                        ordenId,
                        ctx.usuarioId());
                return;
            }
            throw new ErrorDeNegocio(
                    CodigoError.de(11, 2),
                    "Confirma esta firma con tu segundo factor (evidenciaMfa) y volve a intentarlo.");
        }
        var valida = evidencias
                .validar(
                        ctx.usuarioId(),
                        evidencia,
                        new EvidenciaDeOperador.Atadura(
                                autorizar ? "APROBAR_RETIRO" : "RECHAZAR_RETIRO",
                                ordenId,
                                monto.monto(),
                                monto.moneda().name()))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(11, 7),
                        "La confirmacion de segundo factor no es valida para vos, para esta orden o este monto, o ya"
                                + " vencio: pedi una nueva."));
        if (!consumos.consumir(dsl, valida.jti(), ctx.usuarioId(), PROPOSITO, ahora)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(11, 7),
                    "Esa confirmacion de segundo factor ya se uso: cada firma necesita una nueva.");
        }
    }
}
