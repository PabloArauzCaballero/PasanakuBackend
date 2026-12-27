package bo.aportaya.conversaciones.infraestructura.chat;

import java.sql.SQLException;
import java.sql.SQLRecoverableException;
import java.sql.SQLTransientException;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.FixedBackOff;

/**
 * CU-145 · quien atiende un negocio no se pierde: con la base caida, el aviso se reintenta SIN tope y en su orden. Con el tope
 * comun iba a la cola muerta al minuto. Tambien sin tope el cambio que no se pudo ni aplicar ni marcar. Solo este tema: su
 * consumidor es propio y no demora a nadie mas. Toda otra falla sigue con el tope comun y va a la cola muerta.
 */
@Configuration
public class ReintentoDeMiembros {

    private static final Set<String> PASAJERAS = Set.of("08", "40", "53", "55", "57", "58");

    /** La transaccion ya habia fallado: lo dice toda consulta posterior, y no por que fallo. No decide nada. */
    private static final String ECO = "25P02";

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
        return ConsumidorDeMiembrosKafka.TEMA.equals(registro.topic())
                        && (porqueLaBaseNoEsta(falla) || esUnAccesoSinMarcar(falla))
                ? new FixedBackOff(cadaMilisegundos, FixedBackOff.UNLIMITED_ATTEMPTS)
                : null;
    }

    /**
     * La base no esta o no puede ahora: conexion (08), sin recursos (53), apagado o cancelado (57), choque (40), bloqueo (55),
     * sistema (58) o en solo lectura tras un cambio de base (25006). Tambien una falla sin codigo: es la del grupo de
     * conexiones cuando la suya ya se cerro. Todo lo demas (un permiso, una columna, un defecto nuestro) no se arregla
     * esperando, y sin tope trabaria a los que siguen; por eso un solo codigo de esos, en cualquier lugar, manda.
     */
    static boolean porqueLaBaseNoEsta(Throwable falla) {
        boolean pasajera = false;
        Set<Throwable> vistas = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Throwable> porVer = new ArrayDeque<>(List.of(falla));
        while (!porVer.isEmpty()) {
            Throwable t = porVer.pop();
            if (!vistas.add(t)) {
                continue;
            }
            if (t instanceof SQLTransientException || t instanceof SQLRecoverableException) {
                // Su causa es por que no se conecto, no lo que la base respondio a la consulta.
                pasajera = true;
                continue;
            }
            if (t instanceof SQLException sql && !ECO.equals(sql.getSQLState())) {
                if (!esPasajero(sql.getSQLState())) {
                    return false;
                }
                pasajera = true;
            }
            porVer.addAll(List.of(t.getSuppressed()));
            Stream.of(t.getCause(), laQueTapoElRollback(t))
                    .filter(Objects::nonNull)
                    .forEach(porVer::add);
        }
        return pasajera;
    }

    private static boolean esUnAccesoSinMarcar(Throwable falla) {
        for (Throwable t = falla; t != null; t = t.getCause()) {
            if (t instanceof ConsumidorDeMiembrosKafka.AccesoSinMarcar) {
                return true;
            }
        }
        return false;
    }

    private static boolean esPasajero(String estado) {
        return estado == null
                || estado.equals("25006")
                || (estado.length() == 5 && PASAJERAS.contains(estado.substring(0, 2)));
    }

    /** Si el rollback tambien falla, Spring entrega esa falla y guarda aparte la original. */
    private static Throwable laQueTapoElRollback(Throwable t) {
        return t instanceof TransactionSystemException tx ? tx.getApplicationException() : null;
    }
}
