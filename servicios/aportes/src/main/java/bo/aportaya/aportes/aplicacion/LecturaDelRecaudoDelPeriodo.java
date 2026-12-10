package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.RecaudoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La mitad LOCAL del recaudo del periodo: las obligaciones de este servicio, leidas en su propia transaccion de solo lectura.
 * Aparte de {@link ConsultarRecaudoDelPeriodo} para que la pregunta al mayor (una llamada de red) ocurra FUERA de la
 * transaccion (invariante 6: no se retiene una conexion mientras se espera a otro servicio).
 */
@Service
public class LecturaDelRecaudoDelPeriodo {

    private final Datos datos;
    private final RecaudoRepositorio recaudos;

    public LecturaDelRecaudoDelPeriodo(Datos datos, RecaudoRepositorio recaudos) {
        this.datos = datos;
        this.recaudos = recaudos;
    }

    @Transactional(readOnly = true)
    public RecaudoRepositorio.Fila obligaciones(UUID periodoId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var fila = recaudos.obligacionesDelPeriodo(dsl, periodoId);
            if (fila.obligaciones().isEmpty()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(21, 5), "Ese periodo no tiene obligaciones de aporte: no hay pozo que medir.");
            }
            return fila;
        });
    }
}
