package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ServicioNoDisponibleTest {

    @Test
    @DisplayName("Correcto · lleva su codigo, su mensaje y cuanto esperar, y es un error del dominio")
    void codigoMensajeYEspera() {
        var e = new ServicioNoDisponible(CodigoError.de(64, 9), "Probá en unos minutos.", 60);

        assertThat(e.codigo().valor()).isEqualTo("AP-CU64-09");
        assertThat(e.reintentarEnSegundos()).isEqualTo(60);
        assertThat(e).hasMessage("Probá en unos minutos.").isInstanceOf(ErrorDeDominio.class);
    }

    @Test
    @DisplayName("Límite · un segundo de espera es el minimo valido")
    void unSegundo() {
        assertThat(new ServicioNoDisponible(CodigoError.de(64, 9), "x", 1).reintentarEnSegundos())
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Inválido · sin codigo o con espera menor a un segundo no se construye")
    void invalido() {
        assertThatThrownBy(() -> new ServicioNoDisponible(null, "x", 1)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ServicioNoDisponible(CodigoError.de(64, 9), "x", 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
