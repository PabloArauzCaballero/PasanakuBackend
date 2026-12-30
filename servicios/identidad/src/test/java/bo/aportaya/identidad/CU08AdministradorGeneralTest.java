package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Decision 4 del dueno, con D-1 y D-2 aplicadas sobre la siembra real: que conserva el administrador general. */
class CU08AdministradorGeneralTest extends BaseDeGuardas {

    private static final Set<String> VEDADOS = Set.of(
            "SEGURIDAD_ACCESO_RESTABLECER",
            "SEGURIDAD_FACTOR_REINSCRIBIR",
            "FONDO_ADMINISTRAR",
            "INVERSION_OPERAR",
            "INVERSIONES_PROCESAR",
            "OBLIGACIONES_GENERAR",
            "PROVEEDOR_PAGO_REGISTRAR",
            "PAGO_SIMULAR",
            "TARIFARIO_PUBLICAR",
            "TARIFARIO_PROPONER",
            "TARIFARIO_ADMINISTRAR",
            "TARIFARIO_PARAMETRO_DECIDIR",
            "DATOS_SENSIBLES_LEER",
            "DOCUMENTO_IDENTIDAD_VER",
            "TESORERIA_OPERAR",
            "CONTABILIDAD_ERP_PAGAR");

    @Test
    @DisplayName(
            "Dado D-1 y D-2 aplicadas · Cuando se mira al administrador general · Entonces da accesos y no mueve plata, publica tarifas, ve datos ocultos ni reinicia claves")
    void verYDarAccesosSinLoDemas() {
        enTransaccionQueSeDeshace(() -> {
            comoHoy(Set.of("FONDO_ADMINISTRAR", "TARIFARIO_PUBLICAR"));
            persona("RESPONSABLE_SEGURIDAD");
            persona("RESPONSABLE_SEGURIDAD");
            persona("TESORERIA");
            persona("FINANCE_MANAGER");
            persona("CONTABILIDAD");
            persona("CONTABILIDAD");

            semilla.execute(bloque("D-1"));
            semilla.execute(bloque("D-2"));
            var concesiones = concesiones();

            for (String rol : ADMINISTRADORES) {
                assertThat(concesiones).contains(rol + " ACCESOS_ADMINISTRAR");
                VEDADOS.forEach(p -> assertThat(concesiones).doesNotContain(rol + " " + p));
            }
        });
    }
}
