package bo.aportaya.garantia.web;

import bo.aportaya.garantia.dominio.GestionYaIniciada;
import bo.aportaya.garantia.web.generado.modelo.GestionIniciada;
import bo.aportaya.garantia.web.generado.modelo.ReemplazoYDisolucion;
import bo.aportaya.garantia.web.generado.modelo.SalidaCancelacion;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Lo ya iniciado de CU-66 y CU-67, al contrato. Sin personas ni importes: alcanza para saber que hay y cancelarlo. */
final class MapeoDeLoIniciado {

    /** Los estados previos a ejecutarse, los mismos que admite la cancelacion en cada repositorio. */
    private static final Set<String> CANCELABLES = Set.of("BUSCANDO", "PROPUESTO", "APROBADO", "INICIADA", "CALCULADA");

    private MapeoDeLoIniciado() {}

    static SalidaCancelacion cancelacion(UUID id, String estado) {
        var salida = new SalidaCancelacion();
        salida.setId(id);
        salida.setEstado(SalidaCancelacion.EstadoEnum.fromValue(estado));
        return salida;
    }

    static ReemplazoYDisolucion salida(
            boolean habilitado, List<GestionYaIniciada> reemplazos, Optional<GestionYaIniciada> disolucion) {
        var iniciados = new ArrayList<GestionIniciada>();
        disolucion.ifPresent(
                d -> iniciados.add(gestion(d.id(), GestionIniciada.TipoEnum.DISOLUCION, d.estado(), d.fecha())));
        reemplazos.forEach(
                r -> iniciados.add(gestion(r.id(), GestionIniciada.TipoEnum.REEMPLAZO, r.estado(), r.fecha())));
        var salida = new ReemplazoYDisolucion();
        salida.setHabilitado(habilitado);
        salida.setIniciados(iniciados);
        return salida;
    }

    private static GestionIniciada gestion(
            UUID id, GestionIniciada.TipoEnum tipo, String estado, OffsetDateTime fecha) {
        var gestion = new GestionIniciada();
        gestion.setId(id);
        gestion.setTipo(tipo);
        gestion.setEstado(estado);
        gestion.setIniciadoEn(fecha);
        gestion.setSePuedeCancelar(CANCELABLES.contains(estado));
        return gestion;
    }
}
