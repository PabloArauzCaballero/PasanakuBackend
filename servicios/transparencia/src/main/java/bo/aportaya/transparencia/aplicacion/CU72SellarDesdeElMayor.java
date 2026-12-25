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
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger BITACORA = LoggerFactory.getLogger(CU72SellarDesdeElMayor.class);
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

    /**
     * El sello de un aviso: lo nuevo desde el ultimo bloque y, ademas, lo que quedo atras. Un asiento puede aparecer en el
     * mayor despues de que se leyo su ventana; sin volver a mirar quedaria fuera de todo sello y nadie lo sabria. Se relee
     * la historia del grupo (unos cientos de asientos) y entra lo que no este en ningun bloque, con su fecha verdadera.
     *
     * @return vacio si el grupo tiene asientos y todos los que caen antes de {@code hasta} ya estan sellados
     * @param yaSellados se consulta DESPUES de leer el mayor: si otro aviso sello en el medio, {@code sellarSinPisar} lo nota
     */
    public Optional<SalidaBloque> sellarAlDia(
            UUID grupoId,
            String motivo,
            Optional<OffsetDateTime> selladoHasta,
            OffsetDateTime hasta,
            Supplier<Set<String>> yaSellados,
            ContextoSesion ctx) {
        OffsetDateTime inicio = preguntar(puerto -> puerto.primero(grupoId))
                .ocurridoEn()
                .orElseThrow(CU72SellarDesdeElMayor::sinHechos)
                .truncatedTo(ChronoUnit.MICROS);
        OffsetDateTime desde = selladoHasta.orElse(inicio);
        OffsetDateTime tope = hasta.truncatedTo(ChronoUnit.MICROS);
        if (!tope.isAfter(desde)) {
            throw sinHechos(); // el primer asiento del grupo es posterior al aviso
        }
        var ventana = leerPorTramos(grupoId, desde, tope);
        var atras = leerPorTramos(grupoId, inicio, desde);
        Set<String> sellados = yaSellados.get();
        List<CU72SellarBloque.Hecho> hechos = new ArrayList<>(sinSellar(atras.hechos(), sellados));
        int tardios = hechos.size();
        hechos.addAll(sinSellar(ventana.hechos(), sellados));
        if (hechos.isEmpty()) {
            return Optional.empty();
        }
        int excepciones = ventana.excepcionesDeConciliacionAbiertas();
        if (tardios > 0) {
            BITACORA.warn("grupo {}: {} asiento(s) de un periodo ya sellado entran en este bloque", grupoId, tardios);
            excepciones += atras.excepcionesDeConciliacionAbiertas();
        }
        return Optional.of(
                sello.sellarSinPisar(new EntradaBloque(grupoId, motivo, hechos, desde, tope, excepciones), ctx));
    }

    /** Si el primer asiento del grupo no entra en una ventana que termina ahi. Falso si no tiene ninguno. */
    boolean empiezaDespuesDe(UUID grupoId, OffsetDateTime hasta) {
        return preguntar(puerto -> puerto.primero(grupoId))
                .ocurridoEn()
                .map(primero -> !hasta.truncatedTo(ChronoUnit.MICROS).isAfter(primero.truncatedTo(ChronoUnit.MICROS)))
                .orElse(false);
    }

    private static List<CU72SellarBloque.Hecho> sinSellar(List<CU72SellarBloque.Hecho> hechos, Set<String> sellados) {
        return hechos.stream()
                .filter(h -> !sellados.contains(h.campos().getOrDefault("asientoId", "")))
                .toList();
    }

    static ErrorDeNegocio sinHechos() {
        return new ErrorDeNegocio(
                CodigoError.de(72, 6), "El mayor no tiene hechos de ese periodo: no se sella un bloque vacio.");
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
