package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.dominio.CotizacionOficialNoDisponible;
import bo.aportaya.tarifas.dominio.LectorDeLaPaginaDelBcb;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import bo.aportaya.tarifas.dominio.puertos.PaginaOficialDelBcb;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio.Guardado;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * D29 · Descarga la cotizacion oficial del BCB y la guarda en {@code catalogo.tipo_cambio} con su URL, su fecha y la
 * hora de la descarga. Es lo que alimenta a {@link ConversionConTipoDeCambioOficial}: sin esta carga no hay cotizacion
 * y la conversion se rechaza (AP-CU30-05); con una vencida, tambien.
 *
 * <p>Reglas, todas de falla cerrada: si la pagina no responde, cambia de forma, trae una fecha futura o vencida, o ya hay
 * una cotizacion distinta para esa fecha, se lanza {@link CotizacionOficialNoDisponible} y NO se escribe nada ni se
 * inventa un valor; la tarea ({@code CotizacionOficialDiaria}) alerta. Idempotente: la misma cotizacion dos veces es
 * un solo registro. La descarga ocurre fuera de la transaccion (invariante 6); el guardado es
 * {@link RegistroDeTipoDeCambioOficial}.
 *
 * <p>Solo carga el par que el BCB publica, USD -> BOB: el inverso no es oficial y no se deriva (regla 97.5.4).
 */
@Service
public class CargarTipoDeCambioOficial {

    /** El nombre de la fuente en {@code catalogo.tipo_cambio.fuente}. */
    public static final String FUENTE = "BCB";

    /** Lo que paso en la vuelta. */
    public record Resultado(Guardado guardado, TipoDeCambioOficial cotizacion) {}

    private final PaginaOficialDelBcb pagina;
    private final RegistroDeTipoDeCambioOficial registro;
    private final Reloj reloj;
    private final int antiguedadMaximaEnDias;

    public CargarTipoDeCambioOficial(
            PaginaOficialDelBcb pagina,
            RegistroDeTipoDeCambioOficial registro,
            Reloj reloj,
            @Value("${aportaya.tarifas.tipo-cambio.antiguedad-maxima-dias}") int antiguedadMaximaEnDias) {
        this.pagina = pagina;
        this.registro = registro;
        this.reloj = reloj;
        this.antiguedadMaximaEnDias = antiguedadMaximaEnDias;
    }

    public Resultado cargar(Traza traza) {
        var descarga = pagina.descargar();
        var lectura = LectorDeLaPaginaDelBcb.leer(descarga.html());
        var hoy = reloj.hoy();
        if (lectura.fecha().isAfter(hoy)) {
            throw new CotizacionOficialNoDisponible("la pagina del BCB trae una cotizacion de fecha futura");
        }
        if (ChronoUnit.DAYS.between(lectura.fecha(), hoy) > antiguedadMaximaEnDias) {
            throw new CotizacionOficialNoDisponible("la pagina del BCB trae una cotizacion vencida");
        }
        var cotizacion =
                new TipoDeCambioOficial(Moneda.USD, Moneda.BOB, lectura.bolivianosPorDolar(), lectura.fecha(), FUENTE);
        return new Resultado(registro.registrar(cotizacion, descarga.url(), traza), cotizacion);
    }
}
