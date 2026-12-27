package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.TurnosDeCalculo;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import de.mkammerer.argon2.Argon2;
import de.mkammerer.argon2.Argon2Factory;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Argon2id con pimienta, que es lo unico admisible para una credencial.
 *
 * <p>Un hash rapido —SHA-256, incluso con sal— se rompe en una GPU a millones por
 * segundo: el punto de Argon2 es costar memoria, no ser veloz. La pimienta va aparte
 * de la base para que filtrar la tabla no alcance.
 */
@Component
public class Argon2Hasheador implements HasheadorDeCredencial {

    private static final int ITERACIONES = 3;
    private static final int MEMORIA_KIB = 65536;
    static final int MEMORIA_MIB = MEMORIA_KIB / 1024;
    private static final int PARALELISMO = 2;

    private final Argon2 argon2 = Argon2Factory.create(Argon2Factory.Argon2Types.ARGON2id);
    private final String pimienta;
    private final TurnosDeCalculo turnos;

    @Autowired
    public Argon2Hasheador(@Value("${aportaya.seguridad.pimienta}") String pimienta, TurnosDeCalculo turnos) {
        this.pimienta = pimienta;
        this.turnos = turnos;
    }

    /** Armado a mano (pruebas): con turnos de sobra. */
    public Argon2Hasheador(String pimienta) {
        this(pimienta, new TurnosDeCalculo(16, 1, 1_000, Duration.ofMinutes(1)));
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
            return turnos.calcular(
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
            return turnos.calcular(() -> argon2.verify(hashGuardado, conPimienta, StandardCharsets.UTF_8));
        } finally {
            argon2.wipeArray(conPimienta);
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
