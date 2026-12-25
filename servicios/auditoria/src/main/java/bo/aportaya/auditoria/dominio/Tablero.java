package bo.aportaya.auditoria.dominio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** El armado de un tablero (CU-240): nunca lleva valores. */
public record Tablero(
        UUID id, UUID duenoId, Armado armado, Set<AreaDeTablero> areas, int version, OffsetDateTime actualizadoEn) {

    /** Lo que entra en la columna. */
    private static final int LARGO_DEL_NOMBRE = 60;

    /** Lo que la persona elige. */
    public record Armado(String nombre, String granularidad, List<Tarjeta> tarjetas) {
        public Armado {
            tarjetas = List.copyOf(tarjetas);
        }

        /** El mismo, sin las tarjetas de otras areas, con un nombre que entra en la columna. */
        public Armado copia(Set<String> puedeVer) {
            String copia = "Copia de " + nombre;
            return new Armado(
                    copia.length() > LARGO_DEL_NOMBRE
                            ? copia.substring(0, LARGO_DEL_NOMBRE).strip()
                            : copia,
                    granularidad,
                    tarjetas.stream().filter(t -> puedeVer.contains(t.codigo())).toList());
        }
    }

    public record Tarjeta(String codigo, String forma) {}
}
