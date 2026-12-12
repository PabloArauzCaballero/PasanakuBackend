package bo.aportaya.identidad.dominio;

import java.util.List;
import java.util.Objects;

/**
 * Quien esta entrando, a los efectos de decidir cuantos factores se le exigen.
 *
 * <p>Atomo puro: recibe los ambitos de sus roles vigentes y no consulta nada. Que la
 * decision sea pura es lo que permite probar las siete combinaciones en milisegundos
 * en vez de montar siete usuarios en la base.
 */
public record PerfilDeAcceso(List<String> ambitosDeRolesVigentes, List<String> departamentosDeRolesGlobales) {

    /** Un rol de este ambito convierte al usuario en operador. */
    public static final String AMBITO_OPERADOR = "GLOBAL";

    /**
     * F1.L4.M09 (supuesto a confirmar con Pablo): los departamentos cuyos roles GLOBAL justifican ver datos de OTRAS
     * personas bajo las politicas de fila. Los demas (hoy COMERCIAL y EJECUTIVO) operan su area —publicidad, tableros—
     * pero no leen KYC, billeteras ni reputacion ajenos: denegar por omision. Un departamento nuevo NO entra solo.
     */
    public static final java.util.Set<String> DEPARTAMENTOS_CON_ACCESO_A_DATOS =
            java.util.Set.of("SISTEMAS", "CUMPLIMIENTO", "AUDITORIA", "SOPORTE", "RIESGOS", "OPERACIONES", "FINANZAS");

    /** El rol de sesion de un operador sin acceso a datos ajenos: no lo reconoce `fn_seg_rol_privilegiado()`. */
    public static final String ROL_DE_OPERADOR_SIN_DATOS = "OPERADOR";

    public PerfilDeAcceso {
        ambitosDeRolesVigentes = List.copyOf(Objects.requireNonNull(ambitosDeRolesVigentes, "ambitos"));
        departamentosDeRolesGlobales =
                List.copyOf(Objects.requireNonNull(departamentosDeRolesGlobales, "departamentos"));
    }

    /** Sin departamentos conocidos: cualquier operador cae en el rol SIN acceso a datos ajenos. */
    public PerfilDeAcceso(List<String> ambitosDeRolesVigentes) {
        this(ambitosDeRolesVigentes, List.of());
    }

    /** Verdadero si algun rol GLOBAL vigente es de un departamento con acceso justificado a datos de terceros. */
    public boolean tieneAccesoADatosAjenos() {
        return departamentosDeRolesGlobales.stream().anyMatch(DEPARTAMENTOS_CON_ACCESO_A_DATOS::contains);
    }

    public static PerfilDeAcceso participante() {
        return new PerfilDeAcceso(List.of());
    }

    /**
     * Verdadero si alguno de sus roles vigentes es de ambito {@code GLOBAL}.
     *
     * <p>Lo que para el participante es una comodidad razonable —arriesga lo suyo—
     * para el operador convierte el robo del equipo en el robo del rol.
     */
    public boolean esOperador() {
        return ambitosDeRolesVigentes.contains(AMBITO_OPERADOR);
    }
}
