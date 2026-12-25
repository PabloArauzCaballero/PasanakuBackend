package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.infraestructura.soporte.HiloDelTicketRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Los topes por minuto, contados en la base y bajo el candado de quien escribe: valen igual con varias replicas. */
@Component
public class LimitesDeSoporte {

    private static final Duration VENTANA = Duration.ofMinutes(1);

    private final HiloDelTicketRepositorio hilo;
    private final ParametrosDeSoporte parametros;

    public LimitesDeSoporte(HiloDelTicketRepositorio hilo, ParametrosDeSoporte parametros) {
        this.hilo = hilo;
        this.parametros = parametros;
    }

    /** Quien llama ya tomo {@link HiloDelTicketRepositorio#serializar}. */
    public void exigirMensaje(DSLContext dsl, UUID autor, OffsetDateTime ahora) {
        exigir(hilo.enviadosDesde(dsl, autor, ahora.minus(VENTANA)), parametros.mensajesPorMinuto(), ahora);
    }

    public void exigirAdjunto(DSLContext dsl, UUID autor, OffsetDateTime ahora) {
        hilo.serializar(dsl, autor);
        exigir(hilo.subidosDesde(dsl, autor, ahora.minus(VENTANA)), parametros.adjuntosPorMinuto(), ahora);
    }

    private static void exigir(List<OffsetDateTime> enLaVentana, int tope, OffsetDateTime ahora) {
        if (enLaVentana.size() < tope) {
            return;
        }
        Duration espera = Duration.between(
                ahora, enLaVentana.get(enLaVentana.size() - tope).plus(VENTANA));
        throw ErroresDeSoporte.limite(espera.compareTo(Duration.ofSeconds(1)) < 0 ? Duration.ofSeconds(1) : espera);
    }
}
