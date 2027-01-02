package bo.aportaya.plataforma.pruebas.seguridad;

import java.util.List;
import java.util.Set;

/**
 * El registro {@code rutas-por-rol.txt}, una mencion por linea con su motivo, y su techo: las menciones que habia cuando
 * el dueno decidio dejarlas (2027-01-01). El techo tiene que ser igual al registro y solo se achica: al sacar una
 * mencion, sacarla de los dos. La prueba no impide subir el techo en el mismo cambio que agrega la mencion:
 * eso lo frena la revision del diff.
 */
final class MencionesDeCargo {

    static final Set<String> TECHO = Set.of(
            "conversaciones ArmadoDeTickets a-mano SOPORTE 1",
            "identidad AvisarASuperusuarios a-mano ADMIN_PLATAFORMA 1",
            "identidad AvisarASuperusuarios a-mano SUPER_ADMIN 1",
            "identidad AvisarASuperusuarios a-mano SYSTEMS_ADMIN 1",
            "identidad AvisoDeAcceso a-mano ADMIN_PLATAFORMA 2",
            "identidad AvisoDeAcceso a-mano OFICIAL_CUMPLIMIENTO 1",
            "identidad AvisoDeAcceso a-mano RESPONSABLE_SEGURIDAD 2",
            "identidad AvisoDeAcceso a-mano SUPER_ADMIN 2",
            "identidad AvisoDeAcceso a-mano SYSTEMS_ADMIN 2",
            "identidad ConsultarNivelKyc a-mano ADMIN_PLATAFORMA 1",
            "identidad PerfilDeAcceso a-mano SOPORTE 1",
            "identidad UsuarioRepositorio a-mano SUPER_ADMIN 2",
            "notificaciones DespachoDeLaCola a-mano COMERCIAL 1",
            "notificaciones ParticionDeEnvio a-mano COMERCIAL 1",
            "notificaciones VigilarAlarmas a-mano ADMIN_PLATAFORMA 1",
            "notificaciones VigilarAlarmas a-mano SYSTEMS_ADMIN 1");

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
