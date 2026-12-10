package bo.aportaya.garantia.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * H3.S4.M5 · ejecuta la disolucion que el grupo APROBO por votacion ({@code grupos.acuerdo_resuelto}, tipo
 * {@code DISOLUCION}, estado {@code APROBADO}). Nunca se ejecuta por otro tipo ni por otro estado: sin quorum el acuerdo
 * EXPIRA o se RECHAZA y aca no pasa nada (nunca se aprueba por silencio).
 *
 * <p>La liquidacion la calcula {@link CU67DisolverConCifrasDeSusDuenos} con las cifras de sus duenos (el mayor), no con
 * las que traiga el evento; si un dueno no responde falla cerrado (503 reintentable) y el consumidor reintenta. Repetir
 * el evento no duplica: CU-67 devuelve la disolucion que ya existe del grupo.
 */
@Service
public class DisolucionAprobadaPorElGrupo {

    private static final Logger BITACORA = LoggerFactory.getLogger(DisolucionAprobadaPorElGrupo.class);
    private static final UUID PROCESO =
            UUID.nameUUIDFromBytes("disolucion-aprobada-por-el-grupo".getBytes(StandardCharsets.UTF_8));
    static final String CAUSAL = "ACUERDO";
    static final String MOTIVO = "Disolucion aprobada por votacion del grupo.";

    public enum Resultado {
        INICIADA,
        YA_INICIADA,
        NO_CORRESPONDE
    }

    public record AcuerdoResuelto(UUID eventoId, UUID correlationId, UUID grupoId, String estado, String tipo) {}

    private final CU67DisolverConCifrasDeSusDuenos disolucion;

    public DisolucionAprobadaPorElGrupo(CU67DisolverConCifrasDeSusDuenos disolucion) {
        this.disolucion = disolucion;
    }

    public Resultado procesar(AcuerdoResuelto acuerdo) {
        if (!"DISOLUCION".equals(acuerdo.tipo()) || !"APROBADO".equals(acuerdo.estado())) {
            return Resultado.NO_CORRESPONDE;
        }
        ContextoSesion ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(acuerdo.correlationId().toString()));
        var salida = disolucion.iniciar(acuerdo.grupoId(), CAUSAL, MOTIVO, ctx);
        BITACORA.info("disolucion aprobada por el grupo {}: {}", acuerdo.grupoId(), salida.estado());
        return "YA_INICIADA".equals(salida.estado()) ? Resultado.YA_INICIADA : Resultado.INICIADA;
    }
}
