package bo.aportaya.conversaciones.infraestructura.chat;

import java.sql.SQLException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.FixedBackOff;

/**
 * CU-145 · quien atiende un negocio no se pierde: con la base caida, el aviso se reintenta SIN tope y en su orden. Con el tope
 * comun iba a la cola muerta al minuto, y la baja que contenia dejaba el acceso abierto. Solo este tema: su consumidor es
 * propio y no demora a nadie mas. Lo ilegible, y lo que la base rechaza por su contenido, sigue yendo a la cola muerta.
 */
@Configuration
public class ReintentoDeMiembros {

    @Autowired
    void sinTope(
            ObjectProvider<CommonErrorHandler> manejador,
            @Value("${aportaya.chat.miembros-reintento-ms:5000}") long cadaMilisegundos) {
        if (manejador.getIfAvailable() instanceof DefaultErrorHandler deLaPlataforma) {
            deLaPlataforma.setBackOffFunction((registro, falla) -> espera(registro, falla, cadaMilisegundos));
        }
    }

    /** {@code null}: rige la espera comun, con su tope. */
    static BackOff espera(ConsumerRecord<?, ?> registro, Exception falla, long cadaMilisegundos) {
        return ConsumidorDeMiembrosKafka.TEMA.equals(registro.topic()) && !porSuContenido(falla)
                ? new FixedBackOff(cadaMilisegundos, FixedBackOff.UNLIMITED_ATTEMPTS)
                : null;
    }

    /** Clases 22 y 23 de SQLSTATE: dato invalido o restriccion. Reintentarlo no lo arregla y trabaria a los que siguen. */
    private static boolean porSuContenido(Throwable falla) {
        for (Throwable t = falla; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState().startsWith("22") || sql.getSQLState().startsWith("23");
            }
        }
        return false;
    }
}
