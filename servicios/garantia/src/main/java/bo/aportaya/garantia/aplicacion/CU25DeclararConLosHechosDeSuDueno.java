package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.SalidaDeclaracion;
import bo.aportaya.garantia.dominio.puertos.HechosDeLaObligacion;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * CU-25 · H1.S2.M2 · declarar el incumplimiento con el saldo y los dias de mora de su DUENO, no con los que manda quien
 * declara (supuesto a confirmar con Pablo; regla 98.1.1).
 *
 * <p>Se pregunta a {@code aportes} FUERA de la transaccion de {@link CU25DeclararIncumplimiento} (regla 96.3.4). Falla
 * cerrado: sin respuesta del dueno no se abre ningun expediente ({@code AP-CU25-20}, 503 reintentable); una obligacion que
 * no existe, o cuyo grupo, periodo, cupo o participante no son los del cuerpo, se rechaza ({@code AP-CU25-22}, 422): quien
 * declara no puede apuntar a otra persona con la obligacion de un tercero. Que el expediente nazca de la obligacion
 * (un expediente por obligacion), con su plazo de descargo y su evidencia, lo sigue decidiendo {@link
 * CU25DeclararIncumplimiento}; la deteccion automatica (que ya recibe estas cifras del evento de aportes) no pasa por aqui.
 */
@Service
public class CU25DeclararConLosHechosDeSuDueno {

    private static final int REINTENTAR_EN_SEGUNDOS = 30;

    private final CU25DeclararIncumplimiento declaracion;
    private final ObjectProvider<HechosDeLaObligacion> duenos;

    public CU25DeclararConLosHechosDeSuDueno(
            CU25DeclararIncumplimiento declaracion, ObjectProvider<HechosDeLaObligacion> duenos) {
        this.declaracion = declaracion;
        this.duenos = duenos;
    }

    /** Lo que manda quien declara: sin importe ni dias de mora. */
    public record Pedido(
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

    public SalidaDeclaracion declarar(Pedido p, ContextoSesion ctx) {
        var hechos = leer(p.obligacionId());
        if (!p.grupoId().equals(hechos.grupoId())
                || !p.participanteId().equals(hechos.participanteId())
                || (p.periodoId() != null && !p.periodoId().equals(hechos.periodoId()))
                || (p.cupoId() != null && !p.cupoId().equals(hechos.cupoId()))) {
            throw noCoincide();
        }
        return declaracion.declarar(
                new EntradaDeclaracion(
                        p.codigoExpediente(),
                        p.usuarioId(),
                        p.participanteId(),
                        p.grupoId(),
                        hechos.periodoId(),
                        hechos.cupoId(),
                        p.obligacionId(),
                        p.tipo(),
                        p.severidad(),
                        p.origenDeteccion(),
                        hechos.saldoPendiente(),
                        hechos.diasMora(),
                        p.afectoALaEntrega(),
                        p.tipoDeEvidencia(),
                        p.descripcionDeLaEvidencia(),
                        p.urlDeLaEvidencia(),
                        p.hashDeLaEvidencia()),
                ctx);
    }

    private HechosDeLaObligacion.Hechos leer(UUID obligacionId) {
        var puerto = duenos.getIfAvailable();
        HechosDeLaObligacion.Lectura lectura = HechosDeLaObligacion.Lectura.noSeSabe();
        if (puerto != null) {
            try {
                lectura = puerto.de(obligacionId);
            } catch (RuntimeException caido) {
                // Un fallo del dueno es «no se sabe»: la rama de abajo falla cerrado.
            }
        }
        return switch (lectura.veredicto()) {
            case HAY -> lectura.hechos();
            case NO_EXISTE -> throw noCoincide();
            case NO_SE_SABE ->
                throw new ServicioNoDisponible(
                        CodigoError.de(25, 20),
                        "No pudimos confirmar el saldo y los dias de mora de esa obligacion ahora: no se declara nada. "
                                + "Reintenta en unos segundos.",
                        REINTENTAR_EN_SEGUNDOS);
        };
    }

    private static ErrorDeNegocio noCoincide() {
        return new ErrorDeNegocio(
                CodigoError.de(25, 22),
                "La obligacion no existe o no corresponde al grupo, periodo, cupo o participante que se declara.");
    }
}
