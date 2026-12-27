package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** H2.S6.M4 (D4): la bandera de retiros del socio en tres niveles. Sin base ni Spring. */
class BanderaDeRetirosDeSocioTest {

    @Test
    @DisplayName("correcto: encendida deja pasar y lo informa")
    void encendida() {
        var bandera = new BanderaDeRetirosDeSocio(true);
        assertThat(bandera.habilitados()).isTrue();
        assertThatCode(bandera::exigir).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("limite: el valor por omision del componente (sin propiedad) es APAGADA, como produccion hasta L-11")
    void porOmision() throws Exception {
        var valor = BanderaDeRetirosDeSocio.class
                .getConstructor(boolean.class, String.class)
                .getParameters()[0]
                .getAnnotation(org.springframework.beans.factory.annotation.Value.class)
                .value();
        assertThat(valor).isEqualTo("${aportaya.socios.retiros.habilitados:false}");
    }

    @Test
    @DisplayName("invalido: apagada → 409 AP-CU149-01")
    void apagada() {
        var bandera = new BanderaDeRetirosDeSocio(false);
        assertThat(bandera.habilitados()).isFalse();
        assertThatThrownBy(bandera::exigir).isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
            assertThat(e.estado()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(e.codigo().valor()).isEqualTo("AP-CU149-01");
        });
    }
}
