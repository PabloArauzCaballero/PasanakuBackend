package bo.aportaya.cumplimiento.cribados.dominio;

import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Puerto: {@code kyc} compara los documentos de las listas contra los que tiene. El de una persona nunca sale de alli: vuelve
 * quien coincide y cuanto. Si kyc no contesta lanza {@link FuentesDelCribado.NoDisponible}.
 */
public interface DocumentosEnKyc {

    /** kyc contesto que en ese ambiente no tiene la clave con que se comparan los documentos: no se arregla reintentando. */
    final class SinClave extends FuentesDelCribado.NoDisponible {
        private static final long serialVersionUID = 1L;

        public SinClave() {
            super("kyc: sin la clave para comparar documentos");
        }
    }

    /** @param posicion la del documento en la lista que se pregunto */
    record Coincidencia(int posicion, UUID usuarioId, DocumentoNormalizado.Comparacion comparacion) {}

    /** {@code false}: en este ambiente no hay con que preguntarle a kyc. */
    default boolean configurado() {
        return true;
    }

    /**
     * Si kyc dice cuando fue la primera aprobacion de cada persona. Sin ese dato una renovacion se confunde con un alta y se
     * frenaria a quien ya opera, asi que el control no se puede encender: por omision, no.
     */
    default boolean informaLaPrimeraAprobacion() {
        return false;
    }

    /** {@code false} solo si kyc dice que le falta la clave. Si no contesta no se sabe, y no es motivo para no arrancar. */
    boolean puedeComparar();

    List<Coincidencia> coincidencias(List<DocumentoNormalizado> deLasListas);

    /** De esas personas, las que no tienen un documento que se pueda comparar. */
    Set<UUID> sinComparar(Collection<UUID> usuarioIds);
}
