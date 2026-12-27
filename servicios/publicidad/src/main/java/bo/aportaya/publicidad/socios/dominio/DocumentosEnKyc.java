package bo.aportaya.publicidad.socios.dominio;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Si alguno de los documentos declarados de un negocio es de esa persona (condicion 190). Lo sabe kyc, que no dice cual. */
public interface DocumentosEnKyc {

    /** {@code SIN_COMPARAR}: la persona no tiene un documento que se pueda comparar. NO quiere decir que sea ajena. */
    enum Comparacion {
        IGUAL,
        MISMO_NUMERO,
        DISTINTO,
        SIN_COMPARAR;

        public boolean coincide() {
            return this == IGUAL || this == MISMO_NUMERO;
        }
    }

    /** Vacio = kyc no respondio (no es «no coincide»). Se mandan todos, sin recortar la lista. */
    Optional<Comparacion> comparar(UUID usuarioId, List<String> documentos);
}
