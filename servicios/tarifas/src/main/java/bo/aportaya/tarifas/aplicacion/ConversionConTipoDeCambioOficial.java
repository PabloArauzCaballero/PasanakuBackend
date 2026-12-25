package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import bo.aportaya.tarifas.dominio.puertos.FuenteDeTipoDeCambio;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Convierte un importe con el tipo de cambio OFICIAL (D14, Pablo 2026-12-08) y devuelve la conversion con la fecha y la
 * fuente que se usaron, para que quede guardada en el calculo.
 *
 * <p>Reglas, todas de falla cerrada (nunca un valor inventado):
 * <ul>
 *   <li>la cotizacion tiene que venir de la fuente configurada ({@code fuenteEsperada}, hoy {@code BCB});
 *   <li>no puede ser de una fecha futura ni mas vieja que {@code antiguedadMaximaEnDias};
 *   <li>tiene que ser de la direccion pedida y con tasa positiva (lo exige {@link TipoDeCambioOficial});
 *   <li>sin cotizacion, o con una fuente que responde algo ilegible, es 422 {@code AP-CU30-05}.
 * </ul>
 *
 * <p>Redondeo declarado: {@code HALF_EVEN} a 2 decimales ({@link Dinero#ESCALA}). El residuo del redondeo no se
 * reparte: la conversion es de UN importe y la comision se calcula despues sobre el importe ya convertido.
 */
@Service
public class ConversionConTipoDeCambioOficial {

    public static final RoundingMode REDONDEO = RoundingMode.HALF_EVEN;

    private final String fuenteEsperada;
    private final int antiguedadMaximaEnDias;

    /**
     * @param fuenteEsperada la fuente oficial configurada ({@code aportaya.tarifas.tipo-cambio.fuente}); sin ella el
     *     servicio no arranca (regla 90.3.4)
     * @param antiguedadMaximaEnDias cuantos dias de atraso tolera la cotizacion; valor PROPUESTO, a confirmar por
     *     negocio/cumplimiento (regla 97.5.4)
     */
    public ConversionConTipoDeCambioOficial(
            @Value("${aportaya.tarifas.tipo-cambio.fuente}") String fuenteEsperada,
            @Value("${aportaya.tarifas.tipo-cambio.antiguedad-maxima-dias}") int antiguedadMaximaEnDias) {
        if (fuenteEsperada == null || fuenteEsperada.isBlank()) {
            throw new IllegalArgumentException("la fuente del tipo de cambio es obligatoria: no hay valor por omision");
        }
        if (antiguedadMaximaEnDias < 0) {
            throw new IllegalArgumentException("la antiguedad maxima no puede ser negativa");
        }
        this.fuenteEsperada = fuenteEsperada;
        this.antiguedadMaximaEnDias = antiguedadMaximaEnDias;
    }

    public Conversion convertir(Dinero origen, Moneda destino, LocalDate hoy, FuenteDeTipoDeCambio fuente) {
        if (origen.moneda() == destino) {
            throw new IllegalArgumentException("no hay nada que convertir: es la misma moneda");
        }
        Optional<TipoDeCambioOficial> cotizacion;
        try {
            cotizacion = fuente.oficial(origen.moneda(), destino, hoy);
        } catch (RuntimeException ilegible) {
            // Una fuente que falla o devuelve algo que no cumple el contrato (tasa <= 0, sin fuente...) es lo mismo que
            // no tener fuente: no se cobra con un numero dudoso.
            throw noDisponible("la fuente del tipo de cambio no respondio algo valido");
        }
        var tipo = cotizacion.orElseThrow(() -> noDisponible("no hay tipo de cambio oficial cargado"));
        if (!fuenteEsperada.equals(tipo.fuente())) {
            throw noDisponible("el tipo de cambio no es de la fuente oficial configurada");
        }
        if (tipo.origen() != origen.moneda() || tipo.destino() != destino) {
            throw noDisponible("el tipo de cambio es de otro par de monedas");
        }
        if (tipo.fecha().isAfter(hoy)) {
            throw noDisponible("el tipo de cambio es de una fecha futura");
        }
        if (ChronoUnit.DAYS.between(tipo.fecha(), hoy) > antiguedadMaximaEnDias) {
            throw noDisponible("el tipo de cambio oficial esta vencido");
        }
        return new Conversion(
                origen,
                Dinero.de(origen.monto().multiply(tipo.tasa()).setScale(Dinero.ESCALA, REDONDEO), destino),
                tipo);
    }

    private static ErrorDeNegocio noDisponible(String motivo) {
        // El mensaje nombra la causa, nunca importes ni personas.
        return new ErrorDeNegocio(
                CodigoError.de(30, 5), "No se puede cotizar en esa moneda: " + motivo + ".", Map.of("motivo", motivo));
    }

    /** El importe de origen, el convertido y la cotizacion con su fecha y su fuente. */
    public record Conversion(Dinero origen, Dinero convertido, TipoDeCambioOficial tipoDeCambio) {}
}
