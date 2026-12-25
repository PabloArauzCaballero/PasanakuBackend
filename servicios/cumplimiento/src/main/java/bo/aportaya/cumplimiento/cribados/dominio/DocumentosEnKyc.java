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

    /** @param posicion la del documento en la lista que se pregunto */
    record Coincidencia(int posicion, UUID usuarioId, DocumentoNormalizado.Comparacion comparacion) {}

    /** {@code false}: en este ambiente no hay con que preguntarle a kyc. */
    default boolean configurado() {
        return true;
    }

    List<Coincidencia> coincidencias(List<DocumentoNormalizado> deLasListas);

    /** De esas personas, las que no tienen un documento que se pueda comparar. */
    Set<UUID> sinComparar(Collection<UUID> usuarioIds);
}
