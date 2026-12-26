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
            return new Armado(
                    queEntra("Copia de " + nombre),
                    granularidad,
                    tarjetas.stream().filter(t -> puedeVer.contains(t.codigo())).toList());
        }

        /** Un emoji ocupa dos lugares: si el corte cae en el medio, queda afuera entero. */
        private static String queEntra(String nombre) {
            if (nombre.length() <= LARGO_DEL_NOMBRE) {
                return nombre;
            }
            int hasta = LARGO_DEL_NOMBRE - (Character.isHighSurrogate(nombre.charAt(LARGO_DEL_NOMBRE - 1)) ? 1 : 0);
            return nombre.substring(0, hasta).strip();
        }
    }

    public record Tarjeta(String codigo, String forma) {}
}
