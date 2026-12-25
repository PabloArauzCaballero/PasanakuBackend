package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import de.mkammerer.argon2.Argon2;
import de.mkammerer.argon2.Argon2Factory;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Argon2id con pimienta, que es lo unico admisible para una credencial.
 *
 * <p>Un hash rapido —SHA-256, incluso con sal— se rompe en una GPU a millones por
 * segundo: el punto de Argon2 es costar memoria, no ser veloz. La pimienta va aparte
 * de la base para que filtrar la tabla no alcance.
 *
 * <p><b>Cupo de calculos simultaneos.</b> Cada uno reserva 64 MB de memoria NATIVA, fuera del heap: con 512 MB de
 * contenedor, cuatro ingresos a la vez hacian que el kernel matara el proceso. Con hilos virtuales el unico portador de
 * 0,5 CPU los ponia en fila sin querer; con hilos de plataforma (ADR-076) la fila hay que declararla. Los que esperan no
 * reservan nada. {@code aportaya.seguridad.hashes-simultaneos}: 0 = uno por procesador que ve la JVM.
 */
@Component
public class Argon2Hasheador implements HasheadorDeCredencial {

    private static final int ITERACIONES = 3;
    private static final int MEMORIA_KIB = 65536;
    private static final int PARALELISMO = 2;

    private final Argon2 argon2;
    private final String pimienta;
    private final Semaphore cupo;

    /** Cupo por omision (uno por procesador). */
    public Argon2Hasheador(String pimienta) {
        this(pimienta, 0);
    }

    @Autowired
    public Argon2Hasheador(
            @Value("${aportaya.seguridad.pimienta}") String pimienta,
            @Value("${aportaya.seguridad.hashes-simultaneos:0}") int simultaneos) {
        this(
                pimienta,
                simultaneos > 0 ? simultaneos : Runtime.getRuntime().availableProcessors(),
                Argon2Factory.create(Argon2Factory.Argon2Types.ARGON2id));
    }

    Argon2Hasheador(String pimienta, int simultaneos, Argon2 argon2) {
        this.pimienta = pimienta;
        this.cupo = new Semaphore(simultaneos, true);
        this.argon2 = argon2;
    }

    @Override
    public Parametros parametros() {
        return new Parametros(
                "ARGON2ID",
                "{\"iteraciones\":%d,\"memoriaKiB\":%d,\"paralelismo\":%d}"
                        .formatted(ITERACIONES, MEMORIA_KIB, PARALELISMO));
    }

    @Override
    public String hashear(char[] credencial) {
        char[] conPimienta = sazonar(credencial);
        try {
            return conCupo(
                    () -> argon2.hash(ITERACIONES, MEMORIA_KIB, PARALELISMO, conPimienta, StandardCharsets.UTF_8));
        } finally {
            argon2.wipeArray(conPimienta);
        }
    }

    @Override
    public boolean coincide(char[] credencial, String hashGuardado) {
        char[] conPimienta = sazonar(credencial);
        try {
            // verify de Argon2 compara en tiempo constante.
            return conCupo(() -> argon2.verify(hashGuardado, conPimienta, StandardCharsets.UTF_8));
        } finally {
            argon2.wipeArray(conPimienta);
        }
    }

    private <T> T conCupo(Supplier<T> calculo) {
        cupo.acquireUninterruptibly();
        try {
            return calculo.get();
        } finally {
            cupo.release();
        }
    }

    private char[] sazonar(char[] credencial) {
        char[] pimientaChars = pimienta.toCharArray();
        char[] resultado = new char[credencial.length + pimientaChars.length];
        System.arraycopy(credencial, 0, resultado, 0, credencial.length);
        System.arraycopy(pimientaChars, 0, resultado, credencial.length, pimientaChars.length);
        return resultado;
    }
}
