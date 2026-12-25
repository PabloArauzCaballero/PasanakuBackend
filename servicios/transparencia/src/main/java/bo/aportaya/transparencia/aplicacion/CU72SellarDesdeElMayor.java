package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.EntradaBloque;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.SalidaBloque;
import bo.aportaya.transparencia.dominio.puertos.HechosDelMayor;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * CU-72 · F1.L5.M22 · sellar un bloque con los hechos que da el MAYOR, no los que manda quien llama.
 *
 * <p>Falla cerrado: sin respuesta del dueno de los hechos (o sin adaptador todavia) no se sella nada y la cadena no
 * avanza ({@code AP-CU72-05}, 503 reintentable). Un periodo sin hechos tampoco se sella ({@code AP-CU72-06}): un
 * bloque vacio firmaria que no paso nada sin que nadie lo haya comprobado. El resto (excepciones abiertas, cadena)
 * lo decide {@link CU72SellarBloque}.
 */
@Service
public class CU72SellarDesdeElMayor {

    private static final int REINTENTAR_EN_SEGUNDOS = 30;

    private final CU72SellarBloque sello;
    private final ObjectProvider<HechosDelMayor> mayor;

    public CU72SellarDesdeElMayor(CU72SellarBloque sello, ObjectProvider<HechosDelMayor> mayor) {
        this.sello = sello;
        this.mayor = mayor;
    }

    public SalidaBloque sellar(
            UUID grupoId, String motivo, OffsetDateTime desde, OffsetDateTime hasta, ContextoSesion ctx) {
        var hechos = leer(grupoId, desde, hasta);
        if (hechos.hechos().isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(72, 6), "El mayor no tiene hechos de ese periodo: no se sella un bloque vacio.");
        }
        return sello.sellar(
                new EntradaBloque(
                        grupoId, motivo, hechos.hechos(), desde, hasta, hechos.excepcionesDeConciliacionAbiertas()),
                ctx);
    }

    private HechosDelMayor.HechosDelPeriodo leer(UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta) {
        var puerto = mayor.getIfAvailable();
        try {
            if (puerto != null) {
                var respuesta = puerto.de(grupoId, desde, hasta);
                if (respuesta.isPresent()) {
                    return respuesta.get();
                }
            }
        } catch (RuntimeException caido) {
            // Cualquier fallo del dueno es «no se sabe»: la rama de abajo falla cerrado.
        }
        throw new ServicioNoDisponible(
                CodigoError.de(72, 5),
                "No pudimos leer los hechos del mayor ahora: no se sella. Reintenta en unos segundos.",
                REINTENTAR_EN_SEGUNDOS);
    }
}
