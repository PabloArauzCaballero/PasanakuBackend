package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo.EntradaDisolucion;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo.SalidaDisolucion;
import bo.aportaya.garantia.dominio.puertos.CifrasDeLosDuenos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * CU-67 · F1.L2.M04 · disolver con las cifras de sus duenos, no con las que manda quien pide.
 *
 * <p>Falla cerrado: sin respuesta de alguno de los duenos (o sin adaptador todavia) no se calcula ni se guarda nada
 * ({@code AP-CU67-05}, 503 reintentable). El reparto, la causal y la unicidad los sigue decidiendo
 * {@link CU67DisolverGrupo}.
 */
@Service
public class CU67DisolverConCifrasDeSusDuenos {

    private static final int REINTENTAR_EN_SEGUNDOS = 30;

    private final CU67DisolverGrupo disolucion;
    private final ObjectProvider<CifrasDeLosDuenos> duenos;

    public CU67DisolverConCifrasDeSusDuenos(CU67DisolverGrupo disolucion, ObjectProvider<CifrasDeLosDuenos> duenos) {
        this.disolucion = disolucion;
        this.duenos = duenos;
    }

    public SalidaDisolucion iniciar(UUID grupoId, String causal, String motivo, ContextoSesion ctx) {
        disolucion.exigirHabilitada();
        var cifras = leer(grupoId);
        return disolucion.iniciar(
                new EntradaDisolucion(
                        grupoId,
                        causal,
                        motivo,
                        cifras.totalAportado(),
                        cifras.totalEntregado(),
                        cifras.masaDisponible(),
                        cifras.posiciones()),
                ctx);
    }

    private CifrasDeLosDuenos.CifrasDelGrupo leer(UUID grupoId) {
        var puerto = duenos.getIfAvailable();
        try {
            if (puerto != null) {
                var respuesta = puerto.de(grupoId);
                if (respuesta.isPresent()) {
                    return respuesta.get();
                }
            }
        } catch (RuntimeException caido) {
            // Un fallo de cualquier dueno es «no se sabe»: la rama de abajo falla cerrado.
        }
        throw new ServicioNoDisponible(
                CodigoError.de(67, 5),
                "No pudimos leer las cifras del grupo ahora: no se calcula la disolucion. Reintenta en unos segundos.",
                REINTENTAR_EN_SEGUNDOS);
    }
}
