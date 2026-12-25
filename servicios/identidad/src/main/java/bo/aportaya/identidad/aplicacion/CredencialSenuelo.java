package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import java.util.UUID;

/** IDCU-SEG-091: nonexistent accounts pay the same password verification cost as real ones. */
final class CredencialSenuelo {
    private final HasheadorDeCredencial hasheador;
    private volatile String hash;

    CredencialSenuelo(HasheadorDeCredencial hasheador) {
        this.hasheador = hasheador;
    }

    String hash() {
        String actual = hash;
        if (actual == null) {
            actual = hasheador.hashear(UUID.randomUUID().toString().toCharArray());
            hash = actual;
        }
        return actual;
    }
}
