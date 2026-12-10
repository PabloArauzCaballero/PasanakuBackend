package bo.aportaya.garantia.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * H3.S4.M5 · Ejecuta la disolucion que el grupo aprobo por votacion ({@code grupos.acuerdo_resuelto} con
 * {@code estado=APROBADO} y {@code tipo=DISOLUCION_ANTICIPADA}). Nunca por silencio: un acuerdo expirado, rechazado o de
 * otro tipo se ignora.
 *
 * <p>La liquidacion la hace {@link CU67DisolverConCifrasDeSusDuenos} con las cifras de quienes las tienen (la masa
 * disponible sale del mayor, regla 91.1.5), no con lo que diga el evento. Sin cifras falla cerrado
 * ({@code ServicioNoDisponible}, AP-CU67-05): el mensaje se reintenta y no se disuelve nada a medias. Es idempotente
 * por grupo: una segunda entrega del mismo acuerdo devuelve {@code YA_INICIADA} sin otro reparto.
 */
@Service
public class DisolucionPorAcuerdoDelGrupo {

    static final String TIPO_DE_DISOLUCION = "DISOLUCION_ANTICIPADA";
    static final String CAUSAL = "ACUERDO";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f5");

    public enum Resultado {
        INICIADA,
        YA_INICIADA,
        IGNORADO
    }

    /** Lo que dice {@code grupos.acuerdo_resuelto}: identificadores y el desenlace; sin votos ni personas. */
    public record AcuerdoResuelto(UUID eventoId, UUID correlationId, UUID grupoId, String tipo, String estado) {}

    private final CU67DisolverConCifrasDeSusDuenos disolucion;

    public DisolucionPorAcuerdoDelGrupo(CU67DisolverConCifrasDeSusDuenos disolucion) {
        this.disolucion = disolucion;
    }

    public Resultado procesar(AcuerdoResuelto e) {
        if (!"APROBADO".equals(e.estado()) || !TIPO_DE_DISOLUCION.equals(e.tipo())) {
            return Resultado.IGNORADO;
        }
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        var salida = disolucion.iniciar(
                e.grupoId(), CAUSAL, "Disolucion aprobada por votacion del grupo (acuerdo resuelto).", ctx);
        return salida.esNueva() ? Resultado.INICIADA : Resultado.YA_INICIADA;
    }
}
