package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.RecargoPorMora;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.ParametrosDelModeloA;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F3.S3.M4 · el recargo por mora, automatico al vencer la gracia, a favor del perjudicado, anulable con contra-asiento
 * si prospera el descargo. Se suma a la deuda del expediente (la deuda con el fondo nace en M2/M3), una sola vez: la
 * base lo sostiene con la precondicion en el UPDATE. Sin humano; el asiento se PROPONE en el evento (invariante 12).
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class RecargoPorMoraAutomatico {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f3");

    public enum Resultado {
        APLICADO,
        YA_APLICADO,
        SIN_DEUDA,
        ANULADO
    }

    private final Datos datos;
    private final DeudaRepositorio deudas;
    private final Outbox outbox;
    private final ParametrosDelModeloA parametros;
    private final Reloj reloj;

    public RecargoPorMoraAutomatico(
            Datos datos, DeudaRepositorio deudas, Outbox outbox, ParametrosDelModeloA parametros, Reloj reloj) {
        this.datos = datos;
        this.deudas = deudas;
        this.outbox = outbox;
        this.parametros = parametros;
        this.reloj = reloj;
    }

    /** {@code cuotaVencida}: lo que no se pago a tiempo. Antes de que la gracia venza no hay recargo. */
    @Transactional
    public Resultado aplicar(
            UUID registroId, Dinero cuotaVencida, java.time.LocalDate finDeGracia, UUID correlationId) {
        if (!reloj.hoy().isAfter(finDeGracia)) {
            throw new ErrorDeDominio("La gracia vence el " + finDeGracia + ": todavia no hay recargo.");
        }
        var tope = parametros.topeDelRecargo();
        var recargo = RecargoPorMora.calcular(cuotaVencida, parametros.tasaDeRecargo(), tope.unidad(), tope.valor());
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
        return datos.conContexto(ctx, dsl -> {
            var deuda = deudas.bloquearDelExpediente(dsl, registroId);
            if (deuda.isEmpty()) {
                // Sin cobertura no hay deuda con el fondo todavia: el recargo espera a que nazca (no se inventa deuda).
                return Resultado.SIN_DEUDA;
            }
            if (deuda.get().capital().moneda() != recargo.monto().moneda()) {
                throw new ErrorDeDominio("El recargo y la deuda estan en monedas distintas (regla 91.1.2).");
            }
            if (!deuda.get().recargos().esCero()) {
                return Resultado.YA_APLICADO;
            }
            if (recargo.monto().esCero()) {
                return Resultado.APLICADO;
            }
            if (!deudas.sumarRecargo(
                    dsl, deuda.get().id(), recargo.monto(), deuda.get().version())) {
                return Resultado.YA_APLICADO;
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "garantia.recargo_aplicado",
                            "deuda_participante",
                            deuda.get().id(),
                            Map.of(
                                    "grupoId", deuda.get().grupoId().toString(),
                                    "monto", recargo.monto().toString(),
                                    "moneda", recargo.monto().moneda().name(),
                                    "topado", Boolean.toString(recargo.topado()),
                                    "asiento", Map.of("partidas", recargo.asiento())),
                            correlationId));
            return Resultado.APLICADO;
        });
    }

    /** El descargo prospero: el recargo se quita con el contra-asiento, nunca borrando el asiento original. */
    @Transactional
    public Resultado anularPorDescargo(UUID registroId, UUID descargoId, UUID correlationId) {
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!deudas.hayDescargoAceptado(dsl, registroId, descargoId)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(30, 1), "El descargo no esta aceptado: el recargo no se anula.");
            }
            var deuda = deudas.bloquearDelExpediente(dsl, registroId).orElse(null);
            if (deuda == null || deuda.recargos().esCero()) {
                return Resultado.SIN_DEUDA;
            }
            Dinero monto = deuda.recargos();
            if (!deudas.quitarRecargo(dsl, deuda.id(), monto, deuda.version())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(30, 2),
                        "El recargo ya se pago o cambio: se devuelve por reembolso, no por anulacion.");
            }
            var anulacion = new RecargoPorMora(monto, monto, false);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "garantia.recargo_anulado",
                            "deuda_participante",
                            deuda.id(),
                            Map.of(
                                    "grupoId", deuda.grupoId().toString(),
                                    "descargoId", descargoId.toString(),
                                    "monto", monto.toString(),
                                    "moneda", monto.moneda().name(),
                                    "asiento", Map.of("partidas", anulacion.contraAsiento())),
                            correlationId));
            return Resultado.ANULADO;
        });
    }
}
