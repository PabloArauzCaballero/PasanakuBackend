package bo.aportaya.garantia.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * H3.S4.M5 · Ejecuta la disolucion que el grupo aprobo. {@code grupos} emite {@code acuerdo_resuelto} con el tipo; solo
 * un acuerdo {@code DISOLUCION} {@code APROBADO} dispara algo. Las cifras NO viajan en el evento: se leen de sus duenos
 * (regla 91.1.5) por {@link CU67DisolverConCifrasDeSusDuenos}, que falla cerrado si alguno no responde y deja que el
 * mensaje se reintente.
 *
 * <p>Con el interruptor apagado ({@link InterruptorDeReemplazoYDisolucion}) el acuerdo no se da por atendido: se rechaza
 * con {@code AP-CU67-07}, no se toca nada y el mensaje queda en la cola muerta, desde donde se vuelve a mandar cuando
 * disolver ya pague. Descartarlo perderia lo que el grupo voto.
 *
 * <p>Idempotente sin tabla propia: CU-67 admite UNA disolucion por grupo y el reintento o el duplicado devuelven
 * {@code YA_INICIADA} sin escribir nada.
 */
@Service
public class DisolucionPorAcuerdo {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f6");
    private static final String CAUSAL = "ACUERDO";
    private static final String TIPO_DISOLUCION = "DISOLUCION";
    private static final String APROBADO = "APROBADO";

    /** Lo que {@code garantia} lee de {@code grupos.acuerdo_resuelto}. */
    public record AcuerdoResuelto(UUID eventoId, UUID correlationId, UUID grupoId, String tipo, String estado) {}

    public enum Resultado {
        DISOLUCION_CALCULADA,
        YA_INICIADA,
        NO_APLICA
    }

    private final CU67DisolverConCifrasDeSusDuenos disolucion;

    public DisolucionPorAcuerdo(CU67DisolverConCifrasDeSusDuenos disolucion) {
        this.disolucion = disolucion;
    }

    public Resultado ejecutar(AcuerdoResuelto e) {
        // Un acuerdo sin tipo (evento de antes de que el tipo viajara) o de otro tipo no es una disolucion.
        if (!TIPO_DISOLUCION.equals(e.tipo()) || !APROBADO.equals(e.estado())) {
            return Resultado.NO_APLICA;
        }
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        var salida = disolucion.iniciar(
                e.grupoId(), CAUSAL, "El grupo aprobo la disolucion por acuerdo (votacion resuelta).", ctx);
        return salida.esNueva() ? Resultado.DISOLUCION_CALCULADA : Resultado.YA_INICIADA;
    }
}
