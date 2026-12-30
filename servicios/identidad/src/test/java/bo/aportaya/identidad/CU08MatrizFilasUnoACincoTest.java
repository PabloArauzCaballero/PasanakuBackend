package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** E13, matriz §4, filas 1 a 5: con D-1 y D-2 aplicadas sobre la siembra real, ningun cargo junta las dos puntas. */
class CU08MatrizFilasUnoACincoTest extends BaseDeGuardas {

    private static final Set<String> ACCESOS =
            Set.of("ACCESOS_ADMINISTRAR", "USUARIOS_INTERNOS_GESTIONAR", "ROLES_INTERNOS_GESTIONAR");
    private static final Set<String> CREDENCIALES =
            Set.of("SEGURIDAD_ACCESO_RESTABLECER", "SEGURIDAD_FACTOR_REINSCRIBIR");
    private static final Set<String> DINERO = Set.of(
            "ENTREGA_AUTORIZAR",
            "ENTREGA_EJECUTAR",
            "REVERSO_AUTORIZAR",
            "PAGO_REEMBOLSAR",
            "CONTABILIDAD_ERP_PAGAR",
            "TESORERIA_OPERAR",
            "FONDO_ADMINISTRAR",
            "INVERSION_OPERAR");
    private static final Set<String> TECNICOS =
            Set.of("AUTOMATIZACION_ADMINISTRAR", "CATALOGO_EDITAR", "CATALOGO_DATOS_EDITAR", "CADENA_SELLAR");

    private record Fila(int numero, Set<String> una, Set<String> otra) {}

    private static final List<Fila> FILAS = List.of(
            new Fila(1, ACCESOS, DINERO),
            new Fila(2, CREDENCIALES, DINERO),
            new Fila(3, ACCESOS, CREDENCIALES),
            new Fila(4, TECNICOS, DINERO),
            new Fila(5, Set.of("TARIFARIO_ADMINISTRAR", "TARIFARIO_PROPONER"), Set.of("TARIFARIO_PUBLICAR")));

    @Test
    @DisplayName(
            "Dado D-1 y D-2 aplicadas · Cuando se cruzan las filas 1 a 5 con cada cargo · Entonces ninguno junta las dos puntas")
    void ningunCargoJuntaUnPar() {
        enTransaccionQueSeDeshace(() -> {
            comoHoy(Set.of("FONDO_ADMINISTRAR", "TARIFARIO_PUBLICAR", "SEGURIDAD_ACCESO_RESTABLECER"));
            persona("RESPONSABLE_SEGURIDAD");
            persona("RESPONSABLE_SEGURIDAD");
            persona("TESORERIA");
            persona("FINANCE_MANAGER");
            persona("CONTABILIDAD");
            persona("CONTABILIDAD");
            assertThat(cargosQueJuntan(concesiones()))
                    .as("sin las decisiones el detector encuentra a los dos administradores")
                    .anyMatch(j -> j.startsWith("SUPER_ADMIN"))
                    .anyMatch(j -> j.startsWith("ADMIN_PLATAFORMA"));

            semilla.execute(bloque("D-1"));
            semilla.execute(bloque("D-2"));

            var concesiones = concesiones();
            assertThat(concesiones).as("la base esta sembrada").hasSizeGreaterThan(100);
            assertThat(cargosQueJuntan(concesiones)).isEmpty();
        });
    }

    private static List<String> cargosQueJuntan(Set<String> concesiones) {
        var cargos = concesiones.stream()
                .map(c -> c.substring(0, c.indexOf(' ')))
                .distinct()
                .toList();
        var juntan = new ArrayList<String>();
        for (String cargo : cargos) {
            for (Fila fila : FILAS) {
                if (tiene(concesiones, cargo, fila.una()) && tiene(concesiones, cargo, fila.otra())) {
                    juntan.add(cargo + " fila " + fila.numero());
                }
            }
        }
        return juntan;
    }

    private static boolean tiene(Set<String> concesiones, String cargo, Set<String> permisos) {
        return permisos.stream().anyMatch(p -> concesiones.contains(cargo + " " + p));
    }
}
