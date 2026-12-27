package bo.aportaya.conversaciones.dominio.soporte;

import java.util.List;

/** Lo que se le pide a la bandeja de soporte; un opcional nulo o una lista vacia no filtran. */
public record FiltroDeBandeja(
        List<String> estados, String prioridad, String categoria, String asignacion, boolean soloVencidos) {

    public FiltroDeBandeja {
        estados = estados == null ? List.of() : List.copyOf(estados);
    }
}
