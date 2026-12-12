package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.dominio.TipoDeAcuerdo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TipoDeAcuerdoTest {

    @Test
    @DisplayName(
            "Los valores del contrato se traducen a los tipos del modelo, y el traspaso se vota como admision/reemplazo")
    void traduceElContrato() {
        assertThat(TipoDeAcuerdo.deContrato("TRASPASO_CUPO")).isEqualTo(TipoDeAcuerdo.ADMISION_REEMPLAZO);
        assertThat(TipoDeAcuerdo.deContrato("DISOLUCION")).isEqualTo(TipoDeAcuerdo.DISOLUCION_ANTICIPADA);
    }

    @Test
    @DisplayName("Un valor que coincide con el modelo pasa tal cual")
    void aceptaLosDelModelo() {
        assertThat(TipoDeAcuerdo.deContrato("DISOLUCION_ANTICIPADA")).isEqualTo(TipoDeAcuerdo.DISOLUCION_ANTICIPADA);
    }

    @Test
    @DisplayName("H3.S4.M5/M6 · el grupo solo vota reemplazo y disolucion: los demas tipos ya no existen")
    void soloDosTipos() {
        assertThat(TipoDeAcuerdo.values())
                .containsExactly(TipoDeAcuerdo.ADMISION_REEMPLAZO, TipoDeAcuerdo.DISOLUCION_ANTICIPADA);
        for (String retirado : new String[] {
            "CONDONACION",
            "CONDONACION_MORA",
            "EXPULSION",
            "EXPULSION_PARTICIPANTE",
            "CAMBIO_FECHA_COBRO",
            "CAMBIO_MONTO",
            "CAMBIO_REGLAMENTO"
        }) {
            assertThatThrownBy(() -> TipoDeAcuerdo.deContrato(retirado)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("REPETIR_SORTEO no existe en el modelo: no se inventa un tipo para aceptarlo")
    void repetirSorteoNoExiste() {
        assertThatThrownBy(() -> TipoDeAcuerdo.deContrato("REPETIR_SORTEO"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("R11H9-05 · la permuta de turnos se retiró del modelo único: ni el nombre del contrato ni el del "
            + "modelo se traducen a un tipo")
    void permutaYaNoExiste() {
        assertThatThrownBy(() -> TipoDeAcuerdo.deContrato("PERMUTA")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TipoDeAcuerdo.deContrato("PERMUTA_TURNOS"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
