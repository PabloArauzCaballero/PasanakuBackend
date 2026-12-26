package bo.aportaya.conversaciones.infraestructura.chat;

import java.sql.SQLException;
import java.sql.SQLRecoverableException;
import java.sql.SQLTransientException;
import java.util.Set;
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
 * propio y no demora a nadie mas. Toda otra falla sigue con el tope comun y va a la cola muerta.
 */
@Configuration
public class ReintentoDeMiembros {

    private static final Set<String> PASAJERAS = Set.of("08", "40", "53", "55", "57", "58");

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
        return ConsumidorDeMiembrosKafka.TEMA.equals(registro.topic()) && porqueLaBaseNoEsta(falla)
                ? new FixedBackOff(cadaMilisegundos, FixedBackOff.UNLIMITED_ATTEMPTS)
                : null;
    }

    /**
     * La base no esta o no puede ahora: conexion (08), sin recursos (53), apagado o cancelado (57), choque (40), bloqueo (55),
     * sistema (58) o en solo lectura tras un cambio de base (25006). Todo lo demas (un permiso, una columna, un defecto nuestro)
     * no se arregla esperando, y sin tope trabaria a los que siguen.
     */
    private static boolean porqueLaBaseNoEsta(Throwable falla) {
        for (Throwable t = falla; t != null; t = t.getCause()) {
            if (t instanceof SQLTransientException || t instanceof SQLRecoverableException) {
                return true;
            }
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                String estado = sql.getSQLState();
                return estado.equals("25006") || (estado.length() == 5 && PASAJERAS.contains(estado.substring(0, 2)));
            }
        }
        return false;
    }
}
