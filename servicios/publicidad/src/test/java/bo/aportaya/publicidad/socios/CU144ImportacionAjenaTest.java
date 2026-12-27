package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Recurso AJENO en CU-144 (importacion de catalogo) contra PostgreSQL real; matriz negativa, H2.S1.M4. Datos SINTETICOS. */
class CU144ImportacionAjenaTest extends BaseDeSocios {

    @Test
    @DisplayName("rechaza a un admin de OTRO socio: no ve, confirma ni descarta una importacion ajena (404)")
    void importacionesDeOtroSocio() {
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        var cargada = cu144.cargar(
                socio,
                ArchivoPorLeer.de(CU144CargarCatalogoTest.tresFilas()),
                null,
                UUID.randomUUID().toString(),
                portal(admin),
                false);
        UUID importacion = cargada.cabecera().id();
        UUID ajeno = vinculado(socioNuevo(), "ADMIN");

        assertThatThrownBy(() -> cu144.ver(socio, importacion, false, 10, null, portal(ajeno), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        assertThatThrownBy(() -> cu144.confirmar(socio, importacion, portal(ajeno), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        assertThatThrownBy(() -> cu144.descartar(socio, importacion, portal(ajeno), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));

        assertThat(uno("SELECT estado FROM publicidad.importacion_catalogo WHERE id = ?", importacion))
                .as("la importacion ajena no cambio de estado")
                .isNotIn("CONFIRMADA", "DESCARTADA");
    }
}
