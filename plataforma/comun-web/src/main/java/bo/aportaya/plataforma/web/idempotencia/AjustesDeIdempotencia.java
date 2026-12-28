package bo.aportaya.plataforma.web.idempotencia;

import java.time.Duration;
import java.util.Set;

/**
 * Lo que un servicio declara de sus rutas. Sin declarar nada, la huella es la de los bytes y una reserva en proceso dura
 * lo mismo que una respuesta guardada.
 *
 * @param camposQueAutorizan los que no cuentan como otro pedido ({@link CuerpoQueIdentifica}).
 * @param operacionesRetomables las que se pueden volver a ejecutar sin repetir su efecto, porque el caso de uso ya es
 *     idempotente con esa clave. Si el proceso muere a mitad de una, el reintento la retoma pasado {@code enProceso} en
 *     vez de recibir 409 hasta que venza la respuesta.
 * @param enProceso cuanto se espera a una operacion retomable: mas que lo que puede tardar viva.
 * @param llaveDeHuella con la que se sella la huella que se guarda; vacia = sin llave ({@link HuellaDeLaPeticion}).
 */
public record AjustesDeIdempotencia(
        Set<String> camposQueAutorizan,
        Set<String> operacionesRetomables,
        Duration enProceso,
        String llaveDeHuella) {

    public AjustesDeIdempotencia(Set<String> autorizan, Set<String> retomables, Duration enProceso) {
        this(autorizan, retomables, enProceso, "");
    }

    public AjustesDeIdempotencia {
        camposQueAutorizan = Set.copyOf(camposQueAutorizan);
        operacionesRetomables = Set.copyOf(operacionesRetomables);
        if (enProceso.isZero() || enProceso.isNegative()) {
            throw new IllegalStateException("aportaya.idempotencia.en-proceso tiene que ser mayor que cero");
        }
    }

    public static AjustesDeIdempotencia ninguno() {
        return new AjustesDeIdempotencia(Set.of(), Set.of(), Duration.ofDays(1));
    }
}
