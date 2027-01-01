package bo.aportaya.plataforma.pruebas.seguridad;

import java.util.List;
import java.util.Set;

/**
 * El registro {@code rutas-por-rol.txt}, una mencion por linea con su motivo, y su techo: las menciones que habia cuando
 * el dueno decidio dejarlas (2027-01-01). El techo tiene que ser igual al registro y solo se achica: al sacar una
 * mencion, sacarla de los dos, y asi no puede volver.
 */
final class MencionesDeCargo {

    static final Set<String> TECHO = Set.of(
            "conversaciones ArmadoDeTickets a-mano SOPORTE",
            "identidad AvisarASuperusuarios a-mano ADMIN_PLATAFORMA",
            "identidad AvisarASuperusuarios a-mano SUPER_ADMIN",
            "identidad AvisarASuperusuarios a-mano SYSTEMS_ADMIN",
            "identidad AvisoDeAcceso a-mano ADMIN_PLATAFORMA",
            "identidad AvisoDeAcceso a-mano OFICIAL_CUMPLIMIENTO",
            "identidad AvisoDeAcceso a-mano RESPONSABLE_SEGURIDAD",
            "identidad AvisoDeAcceso a-mano SUPER_ADMIN",
            "identidad AvisoDeAcceso a-mano SYSTEMS_ADMIN",
            "identidad ConsultarNivelKyc a-mano ADMIN_PLATAFORMA",
            "identidad PerfilDeAcceso a-mano SOPORTE",
            "identidad UsuarioRepositorio a-mano SUPER_ADMIN",
            "notificaciones DespachoDeLaCola a-mano COMERCIAL",
            "notificaciones ParticionDeEnvio a-mano COMERCIAL",
            "notificaciones VigilarAlarmas a-mano ADMIN_PLATAFORMA",
            "notificaciones VigilarAlarmas a-mano SYSTEMS_ADMIN");

    private static final String SEPARADOR = " | ";

    private final List<String> lineas;

    MencionesDeCargo(String registro) {
        lineas =
                registro.lines().filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
    }

    /** {@code servicio Clase a-mano ROL}, sin el motivo. */
    List<String> declaradas() {
        return lineas.stream().map(l -> l.split("\\|", 2)[0].strip()).toList();
    }

    List<String> sinMotivo() {
        return lineas.stream()
                .filter(l -> !l.contains(SEPARADOR)
                        || l.substring(l.indexOf(SEPARADOR) + SEPARADOR.length())
                                .isBlank())
                .toList();
    }
}
