package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ConflictoDeEstadoTest {

    @Test
    @DisplayName("sale como 409 con su codigo AP-CU y su detalle; un error de negocio comun sigue saliendo como 422")
    void conflictoEs409YElRestoSigueEn422() {
        var conflicto = new ConflictoDeEstado(CodigoError.de(1, 8), "Ya hay decision.", Map.of("estado", "APROBADA"));
        var sinDetalle = new ConflictoDeEstado(CodigoError.de(1, 8), "Ya hay decision.");
        var regla = new ErrorDeNegocio(CodigoError.de(1, 8), "Regla incumplida.");

        assertThat(conflicto.estadoHttp()).isEqualTo(409);
        assertThat(conflicto.codigo().valor()).isEqualTo("AP-CU01-08");
        assertThat(conflicto.detalle()).containsEntry("estado", "APROBADA");
        assertThat(conflicto).isInstanceOf(ErrorDeNegocio.class);
        assertThat(sinDetalle.estadoHttp()).isEqualTo(409);
        assertThat(regla.estadoHttp()).isEqualTo(422);
    }
}
