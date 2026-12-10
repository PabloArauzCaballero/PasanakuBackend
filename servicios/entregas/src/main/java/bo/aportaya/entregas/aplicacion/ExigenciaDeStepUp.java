package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.puertos.EvidenciaDeStepUp;
import bo.aportaya.entregas.infraestructura.EvidenciaStepUpRepositorio;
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
 * B-20 (EJEC10) · Las dos firmas que liberan el pozo de un turno —autorizar la entrega y emitir su orden de
 * desembolso— se confirman con el segundo factor de quien firma, verificado en el SERVIDOR (regla 95.6.1: pedirlo
 * solo en la pantalla no protege nada).
 *
 * <p><b>Convivencia declarada</b> (regla 96.4.1 / 98.1.3): el campo {@code evidenciaMfa} es opcional en el contrato
 * hasta {@code aportaya.step-up.operadores.exigido-desde}. Antes de esa fecha, un pedido SIN evidencia pasa con aviso
 * en la bitacora (el portal todavia no la manda); una evidencia PRESENTE se valida y se consume siempre, y una
 * invalida se rechaza siempre. Desde esa fecha, sin evidencia no hay firma. R10-16: la fecha es configuracion validada al
 * arrancar (falla si falta o es invalida) y documentada en {@code docs/operacion/step-up-corte.md}; la decide Pablo
 * (P-18). Reemplaza el tope duro de R10-04 a pedido de la orquestadora.
 *
 * <p>Se llama DENTRO de {@code Datos.conContexto}: el contexto de sesion ya esta fijado cuando se consume el
 * {@code jti} (el defecto #555/#556 de identidad era consumir antes de fijarlo), y el consumo va en la transaccion
 * del acto: si el acto revierte, la evidencia no se gasto.
 */
@Component
public class ExigenciaDeStepUp {

    private static final Logger BITACORA = LoggerFactory.getLogger(ExigenciaDeStepUp.class);

    /** Para que se gasta la evidencia, y con que codigos responde cada acto. */
    public enum Acto {
        AUTORIZAR_ENTREGA(CodigoError.de(22, 13), CodigoError.de(22, 14)),
        EMITIR_DESEMBOLSO(CodigoError.de(28, 10), CodigoError.de(28, 11)),
        /** R10-18: anular una orden RETENIDA. REV-13 B6: el recurso de la atadura es la ORDEN; el monto, el suyo. */
        ANULAR_DESEMBOLSO(CodigoError.de(28, 19), CodigoError.de(28, 20)),
        /** P-25: un operador verifica la cuenta destino de un beneficiario. Recurso = la cuenta; sin monto. */
        VERIFICAR_CUENTA_DESTINO(CodigoError.de(18, 8), CodigoError.de(18, 9));

        private final CodigoError requerida;
        private final CodigoError invalida;

        Acto(CodigoError requerida, CodigoError invalida) {
            this.requerida = requerida;
            this.invalida = invalida;
        }
    }

    private final EvidenciaDeStepUp evidencias;
    private final EvidenciaStepUpRepositorio consumos;
    private final OffsetDateTime exigidoDesde;

    public ExigenciaDeStepUp(
            EvidenciaDeStepUp evidencias,
            EvidenciaStepUpRepositorio consumos,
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
            // Regla 90.3.4: una configuracion invalida no arranca con un valor por omision silencioso.
            throw new IllegalStateException(
                    "aportaya.step-up.operadores.exigido-desde no es una fecha ISO-8601 con zona: " + exigidoDesde, e);
        }
        // R10-16: el corte es CONFIGURACION (la fecha la decide Pablo, P-18), validada al arrancar y visible: se
        // registra al iniciar y la publica GET /desembolsos/estado-de-las-firmas (R10-20). Sin omision: si falta la
        // variable, el servicio no arranca. Runbook: docs/operacion/step-up-corte.md.
        BITACORA.info(
                "Step-up de operadores obligatorio desde {} (aportaya.step-up.operadores.exigido-desde)",
                this.exigidoDesde);
    }

    /** Desde cuando la evidencia es obligatoria (fin de la convivencia). */
    public OffsetDateTime exigidoDesde() {
        return exigidoDesde;
    }

    /**
     * {@code monto}: el neto de la entrega, que la evidencia tiene que confirmar junto con el acto y la entrega
     * (R10-03). El recurso de la atadura es la entrega.
     */
    public void exigir(
            DSLContext dsl,
            ContextoSesion ctx,
            UUID entregaId,
            Dinero monto,
            String evidencia,
            Acto acto,
            OffsetDateTime ahora) {
        exigirAtada(dsl, ctx, entregaId, entregaId, monto, evidencia, acto, ahora);
    }

    /**
     * REV-13 B6 · la evidencia se ata a {@code recurso} (para ANULAR_DESEMBOLSO, la ORDEN: la pedida para anular la
     * orden A no anula la orden B de la misma entrega) y su consumo queda registrado contra {@code entregaId}.
     */
    public void exigirAtada(
            DSLContext dsl,
            ContextoSesion ctx,
            UUID entregaId,
            UUID recurso,
            Dinero monto,
            String evidencia,
            Acto acto,
            OffsetDateTime ahora) {
        // H3.S2.M1: la entrega automatica es un PROCESO del sistema: no tiene segundo factor, y ninguna evidencia se
        // gasta.
        if (ctx.esSistema()) {
            return;
        }
        if (evidencia == null || evidencia.isBlank()) {
            if (ahora.isBefore(exigidoDesde)) {
                BITACORA.warn(
                        "Step-up ausente en convivencia (obligatorio desde {}): acto={}, entrega={}, operador={}",
                        exigidoDesde,
                        acto,
                        entregaId,
                        ctx.usuarioId());
                return;
            }
            throw requerida(acto);
        }
        var valida = validar(ctx, recurso, monto, evidencia, acto);
        if (!consumos.consumir(dsl, valida.jti(), ctx.usuarioId(), entregaId, acto.name(), ahora, valida.venceEn())) {
            throw yaUsada(acto);
        }
    }

    /**
     * P-25 · un acto SIN monto (verificar la cuenta destino de un beneficiario): la evidencia v2 se ata al acto y al
     * recurso, y no trae monto ni moneda. SIN convivencia: es una operacion nueva, sin clientes que todavia no manden
     * la evidencia; falta = rechazo. Devuelve la evidencia valida SIN consumirla: el {@code jti} lo consume quien
     * actua, en su propia tabla y en su transaccion.
     */
    public EvidenciaDeStepUp.Valida exigirSinMonto(ContextoSesion ctx, UUID recurso, String evidencia, Acto acto) {
        if (evidencia == null || evidencia.isBlank()) {
            throw requerida(acto);
        }
        return validar(ctx, recurso, null, evidencia, acto);
    }

    /** La evidencia ya consumida por otro acto: mismo codigo que una invalida. */
    public static ErrorDeNegocio yaUsada(Acto acto) {
        return new ErrorDeNegocio(
                acto.invalida, "Esa confirmacion de segundo factor ya se uso: cada firma necesita una nueva.");
    }

    private EvidenciaDeStepUp.Valida validar(
            ContextoSesion ctx, UUID recurso, Dinero monto, String evidencia, Acto acto) {
        return evidencias
                .validar(
                        ctx.usuarioId(),
                        evidencia,
                        new EvidenciaDeStepUp.Atadura(
                                acto.name(),
                                recurso,
                                monto == null ? null : monto.monto(),
                                monto == null ? null : monto.moneda().name()))
                .orElseThrow(() -> new ErrorDeNegocio(
                        acto.invalida,
                        "La confirmacion de segundo factor no es valida para vos, para esta firma o este monto, o ya"
                                + " vencio: pedi una nueva y volve a intentarlo."));
    }

    private static ErrorDeNegocio requerida(Acto acto) {
        return new ErrorDeNegocio(
                acto.requerida, "Confirma esta firma con tu segundo factor (evidenciaMfa) y volve a intentarlo.");
    }
}
