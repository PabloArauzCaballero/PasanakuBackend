package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.RecargasPorPreguntarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-174 · le sigue preguntando al banco por las recargas que vencieron: quien pago sobre la hora, o cuyo banco tardo en
 * avisar, pago igual. Un tiempo acotado y espaciado, porque casi todas son recargas abandonadas.
 *
 * <p>A diferencia de {@link CU10ConsultarRecargasPendientes}, la orden no queda tomada mientras el banco contesta: anotar cuando
 * se pregunto alcanza para que dos replicas no pregunten por la misma.
 */
@Service
public class CU10ConsultarRecargasVencidas {

    private static final Logger LOG = LoggerFactory.getLogger(CU10ConsultarRecargasVencidas.class);
    /** Con el banco caido cada consulta agota su espera: la corrida se corta para no demorar a los demas trabajos. */
    private static final Duration TOPE_DE_LA_CORRIDA = Duration.ofSeconds(20);

    /** Solo cuentas, ningun dato de personas. */
    public record Corrida(int consultadas, int acreditadas) {}

    private final TransactionTemplate transaccion;
    private final Datos datos;
    private final RecargasPorPreguntarRepositorio porPreguntar;
    private final RecargasConProveedor recargas;
    private final Reloj reloj;
    private final Duration plazo;
    private final Duration cada;

    public CU10ConsultarRecargasVencidas(
            PlatformTransactionManager manager,
            Datos datos,
            RecargasPorPreguntarRepositorio porPreguntar,
            RecargasConProveedor recargas,
            Reloj reloj,
            @Value("${aportaya.recarga.vencidas.plazo}") Duration plazo,
            @Value("${aportaya.recarga.vencidas.cada}") Duration cada) {
        if (plazo.isNegative() || plazo.isZero() || cada.isNegative() || cada.isZero()) {
            throw new IllegalStateException(
                    "aportaya.recarga.vencidas: el plazo y la frecuencia son mayores que cero.");
        }
        this.transaccion = new TransactionTemplate(manager);
        this.datos = datos;
        this.porPreguntar = porPreguntar;
        this.recargas = recargas;
        this.reloj = reloj;
        this.plazo = plazo;
        this.cada = cada;
    }

    public Corrida consultar(ContextoSesion sistema, int maximo) {
        Instant corte = Instant.now().plus(TOPE_DE_LA_CORRIDA);
        int consultadas = 0;
        int acreditadas = 0;
        while (consultadas < maximo && Instant.now().isBefore(corte)) {
            var tomada = tomar(sistema);
            if (tomada.isEmpty()) {
                break;
            }
            consultadas++;
            try {
                recargas.confirmar(tomada.get(), sistema);
                acreditadas++;
            } catch (ErrorDeNegocio sinAcreditar) {
                // Nadie la pago, el banco no contesto, o quedo para Tesoreria: lo que correspondia ya quedo escrito.
                LOG.debug("CU-174 · recarga vencida sin acreditar: {}", tomada.get());
            } catch (RuntimeException fallo) {
                // Una que falla no frena a las demas; vuelve a salir en la proxima vuelta.
                LOG.warn(
                        "CU-174 · no se pudo preguntar por la recarga {}: {}",
                        tomada.get(),
                        fallo.getClass().getSimpleName());
            }
        }
        return new Corrida(consultadas, acreditadas);
    }

    private Optional<UUID> tomar(ContextoSesion sistema) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return transaccion.execute(e -> datos.conContexto(
                sistema, dsl -> porPreguntar.tomarVencida(dsl, ahora, ahora.minus(plazo), ahora.minus(cada))));
    }
}
