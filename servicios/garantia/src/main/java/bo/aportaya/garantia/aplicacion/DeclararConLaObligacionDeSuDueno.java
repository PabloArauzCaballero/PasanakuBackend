package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * CU-25 por la via manual (dec9 lote5, H3.S1.M1): el monto involucrado y los dias de mora los afirma {@code aportes}
 * (dueno de la obligacion), no quien declara. Lee la obligacion FUERA de la transaccion de {@link CU25DeclararIncumplimiento}
 * (regla 96.3.4) y declara con sus cifras. Falla cerrado: sin respuesta del dueno, 503 sin abrir el expediente.
 *
 * <p>La obligacion tiene que ser del participante y del grupo que el cuerpo nombra: si no, es la misma respuesta que una
 * inexistente (AP-CU25-11, sin distinguir, D4) y nada se escribe.
 */
@Service
public class DeclararConLaObligacionDeSuDueno {

    private static final int REINTENTAR_EN_SEGUNDOS = 30;
    private static final Set<String> POR_ATRASO = Set.of("APORTE_ATRASADO", "APORTE_IMPAGO", "APORTE_PARCIAL");
    private static final String POR_VENCIMIENTO = "AUTOMATICO_VENCIMIENTO";

    private final CU25DeclararIncumplimiento cu25;
    private final ObjectProvider<ObligacionesEnMora> duenos;
    private final Reloj reloj;
    private final ExpedienteDeLaCuota previos;

    public DeclararConLaObligacionDeSuDueno(
            CU25DeclararIncumplimiento cu25,
            ObjectProvider<ObligacionesEnMora> duenos,
            Reloj reloj,
            ExpedienteDeLaCuota previos) {
        this.cu25 = cu25;
        this.duenos = duenos;
        this.reloj = reloj;
        this.previos = previos;
    }

    /** Lo que sigue afirmando quien declara: todo menos las cifras de la obligacion. */
    public record Declaracion(
            String codigoExpediente,
            UUID usuarioId,
            UUID participanteId,
            UUID grupoId,
            UUID periodoId,
            UUID cupoId,
            UUID obligacionId,
            String tipo,
            String severidad,
            String origenDeteccion,
            boolean afectoALaEntrega,
            String tipoDeEvidencia,
            String descripcionDeLaEvidencia,
            String urlDeLaEvidencia,
            String hashDeLaEvidencia) {}

    public CU25DeclararIncumplimiento.SalidaDeclaracion declarar(Declaracion d, ContextoSesion ctx) {
        var lectura = leer(d.obligacionId());
        if (!d.participanteId().equals(lectura.participanteId()) || !d.grupoId().equals(lectura.grupoId())) {
            throw new ErrorDeNegocio(CodigoError.de(25, 11), "Esa obligacion no existe para ese participante.");
        }
        if (!previos.existe(d.obligacionId(), ctx)) {
            exigirQueSeDeba(d, lectura);
        }
        return cu25.declarar(
                new CU25DeclararIncumplimiento.EntradaDeclaracion(
                        d.codigoExpediente(),
                        d.usuarioId(),
                        d.participanteId(),
                        d.grupoId(),
                        d.periodoId() != null ? d.periodoId() : lectura.periodoId(),
                        d.cupoId() != null ? d.cupoId() : lectura.cupoId(),
                        d.obligacionId(),
                        d.tipo(),
                        d.severidad(),
                        d.origenDeteccion(),
                        lectura.saldoPendiente(),
                        lectura.diasMora(),
                        d.afectoALaEntrega(),
                        d.tipoDeEvidencia(),
                        d.descripcionDeLaEvidencia(),
                        d.urlDeLaEvidencia(),
                        d.hashDeLaEvidencia()),
                ctx);
    }

    /**
     * CU-25, precondicion 1: por una cuota atrasada solo se señala a alguien si la gracia termino, en hora de Bolivia, y
     * queda saldo. Lo que no es un atraso (un comprobante falso, un abandono) no depende de esa fecha.
     */
    private void exigirQueSeDeba(Declaracion d, ObligacionesEnMora.Lectura lectura) {
        if (!POR_ATRASO.contains(d.tipo()) && !POR_VENCIMIENTO.equals(d.origenDeteccion())) {
            return;
        }
        if (!lectura.estaEnMora(reloj.hoy())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(25, 16),
                    lectura.saldoPendiente().esCero()
                            ? "Esa cuota no tiene saldo pendiente: no se declara."
                            : "Esa cuota todavia se puede pagar: no se declara hasta que termine su gracia.");
        }
        if (lectura.pagoEnProceso()) {
            throw new ConflictoDeEstado(
                    CodigoError.de(25, 17), "Hay un pago de esa cuota confirmandose: proba de nuevo mas tarde.");
        }
    }

    private ObligacionesEnMora.Lectura leer(UUID obligacionId) {
        var puerto = duenos.getIfAvailable();
        try {
            if (puerto != null) {
                var resultado = puerto.de(obligacionId);
                if (resultado.inexistente()) {
                    throw new ErrorDeNegocio(CodigoError.de(25, 11), "Esa obligacion no existe para ese participante.");
                }
                if (resultado.lectura().isPresent()) {
                    return resultado.lectura().get();
                }
            }
        } catch (ErrorDeNegocio sinEsaObligacion) {
            throw sinEsaObligacion;
        } catch (RuntimeException caido) {
            // Un fallo del dueno es «no se sabe»: la rama de abajo falla cerrado.
        }
        throw new ServicioNoDisponible(
                CodigoError.de(25, 12),
                "No pudimos leer el saldo de la obligacion ahora: no se declara. Reintenta en unos segundos.",
                REINTENTAR_EN_SEGUNDOS);
    }
}
