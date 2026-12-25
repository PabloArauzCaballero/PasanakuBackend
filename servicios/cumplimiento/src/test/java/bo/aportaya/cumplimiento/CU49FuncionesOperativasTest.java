package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.dominio.FuncionesOperativas;
import bo.aportaya.plataforma.pruebas.web.SesionDeCargo;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-49 · contra la siembra real: quien ejecuta queda alcanzado por lo que puede hacer, no por el nombre del cargo. */
class CU49FuncionesOperativasTest {

    private static Set<String> choca(String cargo) {
        Set<String> suyos = new HashSet<>(SesionDeCargo.permisosDe(cargo));
        suyos.retainAll(FuncionesOperativas.QUE_NO_EJERCE_EL_OFICIAL);
        return suyos;
    }

    @Test
    @DisplayName(
            "rechaza como oficial a quien mueve fondos, fija precios u opera grupos, se llame como se llame su cargo")
    void quienEjecutaNoControla() {
        for (String cargo : List.of(
                "TESORERIA",
                "FINANCE_MANAGER",
                "CONTABILIDAD",
                "COMERCIAL",
                "OPERATIONS_MANAGER",
                "OPERATIONS_ANALYST")) {
            assertThat(choca(cargo)).as(cargo).isNotEmpty();
        }
    }

    @Test
    @DisplayName("rechaza solo a quien ejecuta: el cargo de oficial y los de su area no chocan")
    void quienControlaSi() {
        for (String cargo : List.of("OFICIAL_CUMPLIMIENTO", "COMPLIANCE_MANAGER", "ANALISTA_CUMPLIMIENTO")) {
            assertThat(choca(cargo)).as(cargo).isEmpty();
        }
    }

    @Test
    @DisplayName(
            "rechaza una lista muda: cada funcion de la lista existe y la tiene algun cargo, asi un cambio de nombre no la deja muda")
    void ningunaFuncionMuda() {
        Set<String> alcanzadas = new HashSet<>();
        for (String cargo : List.of(
                "TESORERIA",
                "CONTABILIDAD",
                "RISK_MANAGER",
                "COMERCIAL",
                "OPERATIONS_MANAGER",
                "ADMIN_PLATAFORMA",
                "OPERADOR_PUBLICIDAD",
                "APROBADOR_PUBLICIDAD")) {
            alcanzadas.addAll(choca(cargo));
        }
        assertThat(alcanzadas).isEqualTo(FuncionesOperativas.QUE_NO_EJERCE_EL_OFICIAL);
    }
}
