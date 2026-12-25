package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.EntradaBloque;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.SalidaBloque;
import bo.aportaya.transparencia.dominio.puertos.HechosDelMayor;
import bo.aportaya.transparencia.dominio.puertos.HechosRechazados;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * CU-72 · F1.L5.M22 · sellar un bloque con los hechos que da el MAYOR, no los que manda quien llama.
 *
 * <p>Falla cerrado: sin respuesta del dueno de los hechos (o sin adaptador todavia) no se sella nada y la cadena no
 * avanza ({@code AP-CU72-05}, 503 reintentable); si el dueno rechaza el pedido, {@link HechosRechazados} (422). Un periodo sin hechos tampoco se sella ({@code AP-CU72-06}): un
 * bloque vacio firmaria que no paso nada sin que nadie lo haya comprobado. El resto (excepciones abiertas, cadena)
 * lo decide {@link CU72SellarBloque}.
 */
@Service
public class CU72SellarDesdeElMayor {

    private static final int REINTENTAR_EN_SEGUNDOS = 30;
    /** El periodo mas largo que aceptan el mayor (AP-CU72-08) y aportes (AP-CU72-10): una ventana mayor va en tramos. */
    static final Duration TRAMO = Duration.ofDays(366);

    private final CU72SellarBloque sello;
    private final ObjectProvider<HechosDelMayor> mayor;

    public CU72SellarDesdeElMayor(CU72SellarBloque sello, ObjectProvider<HechosDelMayor> mayor) {
        this.sello = sello;
        this.mayor = mayor;
    }

    public SalidaBloque sellar(
            UUID grupoId, String motivo, OffsetDateTime desde, OffsetDateTime hasta, ContextoSesion ctx) {
        // La base guarda microsegundos. Preguntar con mas precision que la que queda escrita sellaria dos veces un
        // asiento
        // del ultimo microsegundo: en este bloque y en el siguiente, que arranca donde este dice que termino.
        desde = desde.truncatedTo(ChronoUnit.MICROS);
        hasta = hasta.truncatedTo(ChronoUnit.MICROS);
        var hechos = leerPorTramos(grupoId, desde, hasta);
        if (hechos.hechos().isEmpty()) {
            throw sinHechos();
        }
        return sello.sellarSinPisar(
                new EntradaBloque(
                        grupoId, motivo, hechos.hechos(), desde, hasta, hechos.excepcionesDeConciliacionAbiertas()),
                ctx);
    }

    static ErrorDeNegocio sinHechos() {
        return new ErrorDeNegocio(
                CodigoError.de(72, 6), "El mayor no tiene hechos de ese periodo: no se sella un bloque vacio.");
    }

    /** Desde cuando hay hechos del grupo segun el mayor: donde arranca su primer bloque. Vacio si no hay ninguno. */
    public Optional<OffsetDateTime> inicioDe(UUID grupoId) {
        return preguntar(puerto -> puerto.primero(grupoId)).ocurridoEn();
    }

    /**
     * La ventana entera en tramos contiguos {@code [a, b), [b, c)...}: el borde de uno es el arranque del otro, asi que no
     * quedan huecos ni un asiento entra dos veces. Si un tramo falla no se sella nada: es un solo bloque.
     */
    private HechosDelMayor.HechosDelPeriodo leerPorTramos(UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta) {
        List<CU72SellarBloque.Hecho> hechos = new ArrayList<>();
        int excepciones = 0;
        for (OffsetDateTime inicio = desde; inicio.isBefore(hasta); ) {
            OffsetDateTime tope = inicio.plus(TRAMO);
            OffsetDateTime a = inicio;
            OffsetDateTime b = tope.isBefore(hasta) ? tope : hasta;
            var tramo = preguntar(puerto -> puerto.de(grupoId, a, b));
            hechos.addAll(tramo.hechos());
            excepciones += tramo.excepcionesDeConciliacionAbiertas();
            inicio = b;
        }
        return new HechosDelMayor.HechosDelPeriodo(hechos, excepciones);
    }

    private <T> T preguntar(Function<HechosDelMayor, Optional<T>> pregunta) {
        var puerto = mayor.getIfAvailable();
        try {
            if (puerto != null) {
                var respuesta = pregunta.apply(puerto);
                if (respuesta.isPresent()) {
                    return respuesta.get();
                }
            }
        } catch (HechosRechazados rechazo) {
            throw rechazo; // no es una caida: decir «reintenta en unos segundos» seria mentir
        } catch (RuntimeException caido) {
            // Cualquier fallo del dueno es «no se sabe»: la rama de abajo falla cerrado.
        }
        throw new ServicioNoDisponible(
                CodigoError.de(72, 5),
                "No pudimos leer los hechos del mayor ahora: no se sella. Reintenta en unos segundos.",
                REINTENTAR_EN_SEGUNDOS);
    }
}
