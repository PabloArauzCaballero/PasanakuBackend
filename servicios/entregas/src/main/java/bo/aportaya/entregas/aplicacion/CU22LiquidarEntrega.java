package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-22 · la autorizacion de una entrega ya fondeada.
 *
 * <p>La entrega nace SOLO del fondeo del pozo completo ({@link CU22EntregarPozoCompleto}), con el pozo afirmado por
 * aportes; la liquidacion con importes del pedido y el cierre manual con un monto libre se retiraron (F1.L2.M09,
 * F1.L2.M08, punto 3 del lote L2). Lo que queda aca es el paso de autorizacion que hoy precede a la orden de desembolso
 * (CU-28): se retira con F2.L2.M06, cuando el fondeo y la emision los dispare el sistema (F3.L2.M01/M02).
 */
@Service
public class CU22LiquidarEntrega {

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(CU22LiquidarEntrega.class);
    private final Datos datos;
    private final EntregaRepositorio entregas;
    private final Outbox outbox;
    private final Reloj reloj;
    private final ExigenciaDeStepUp stepUp;

    public CU22LiquidarEntrega(
            Datos datos, EntregaRepositorio entregas, Outbox outbox, Reloj reloj, ExigenciaDeStepUp stepUp) {
        this.datos = datos;
        this.entregas = entregas;
        this.outbox = outbox;
        this.reloj = reloj;
        this.stepUp = stepUp;
    }

    /**
     * Autoriza la entrega.
     *
     * <p>Una validacion bloqueante sin resolver la frena: son las que preguntan si el
     * beneficiario sigue al dia, si la cuenta esta verificada, si no hay una incidencia
     * abierta. Saltearlas para «no demorar la entrega» es como se entrega mal.
     *
     * <p>B-20: la firma se confirma con el segundo factor de quien autoriza ({@link ExigenciaDeStepUp}), consumido en
     * esta misma transaccion.
     */
    @Transactional
    public SalidaAutorizacion autorizar(UUID entregaId, String evidenciaMfa, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, CodigoError.de(22, 22)); // H9: antes de la base
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var entrega = entregas.bloquear(dsl, entregaId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(22, 3), "Esa entrega no existe."));

            stepUp.exigir(
                    dsl, ctx, entregaId, entrega.neto(), evidenciaMfa, ExigenciaDeStepUp.Acto.AUTORIZAR_ENTREGA, ahora);

            // AP-CU22-02.
            int bloqueantes = entregas.bloqueantesSinAprobar(dsl, entregaId);
            if (bloqueantes > 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(22, 2), "Hay " + bloqueantes + " validacion(es) bloqueante(s) sin resolver.");
            }
            if (!entregas.autorizar(dsl, entregaId, entrega.estado(), ctx.usuarioId(), ahora, entrega.version())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(22, 3), "Esa entrega ya no admite autorizacion: esta " + entrega.estado() + ".");
            }

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "entregas.entrega_autorizada",
                            "entrega_fondo",
                            entregaId,
                            Map.of(
                                    "autorizadaPor", ctx.usuarioId().toString(),
                                    "neto", entrega.neto().toString()),
                            UUID.fromString(ctx.traza().id())));

            BITACORA.info("CU-22 · Entrega autorizada: entrega={}, operador={}", entregaId, ctx.usuarioId());
            return new SalidaAutorizacion(entregaId, "AUTORIZADA", ctx.usuarioId());
        });
    }

    /**
     * H3.S2.M1 (supuesto a confirmar con Pablo) · la autorizacion de una entrega YA FONDEADA y completa la hace el actor
     * SISTEMA, sin persona ni segundo factor. Conserva la barrera de dinero: una validacion bloqueante sin resolver la
     * frena (AP-CU22-02). Idempotente: sobre una entrega ya AUTORIZADA no escribe ni publica nada. {@code autorizada_por}
     * queda nula (es FK a un usuario y el sistema no lo es); el historial y el evento dicen que fue el sistema.
     */
    @Transactional
    public SalidaAutorizacion autorizarPorSistema(UUID entregaId, ContextoSesion ctx) {
        if (ctx == null || !ctx.esSistema()) {
            throw new IllegalArgumentException("autorizarPorSistema solo la invoca el actor de sistema");
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var entrega = entregas.bloquear(dsl, entregaId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(22, 3), "Esa entrega no existe."));
            if ("AUTORIZADA".equals(entrega.estado())) {
                return new SalidaAutorizacion(entregaId, "AUTORIZADA", null);
            }
            int bloqueantes = entregas.bloqueantesSinAprobar(dsl, entregaId);
            if (bloqueantes > 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(22, 2), "Hay " + bloqueantes + " validacion(es) bloqueante(s) sin resolver.");
            }
            if (!entregas.autorizar(
                    dsl,
                    entregaId,
                    entrega.estado(),
                    null,
                    ahora,
                    entrega.version(),
                    "Autorizada por el sistema: el pozo esta fondeado y completo")) {
                throw new ErrorDeNegocio(
                        CodigoError.de(22, 3), "Esa entrega ya no admite autorizacion: esta " + entrega.estado() + ".");
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "entregas.entrega_autorizada",
                            "entrega_fondo",
                            entregaId,
                            Map.of(
                                    "autorizadaPor",
                                    "SISTEMA",
                                    "neto",
                                    entrega.neto().toString()),
                            UUID.fromString(ctx.traza().id())));
            BITACORA.info("CU-22 · Entrega autorizada por el sistema: entrega={}", entregaId);
            return new SalidaAutorizacion(entregaId, "AUTORIZADA", null);
        });
    }

    public record SalidaAutorizacion(UUID entregaId, String estado, UUID autorizadaPor) {}
}
