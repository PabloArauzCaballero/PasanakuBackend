package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Recurso AJENO en el portal del socio (matriz negativa, H2.S1.M4) contra PostgreSQL real: quien administra OTRO socio
 * recibe 404 —la misma respuesta que ante un socio inexistente— en CU-144 (importaciones) y CU-147 (productos), y la
 * base no cambia. Datos SINTETICOS.
 */
class CU147ProductosAjenosTest extends BaseDeSocios {

    @Test
    @DisplayName(
            "rechaza a un admin de OTRO socio: no lista, crea, cambia el estado ni sube imagen de productos ajenos (404)")
    void productosDeOtroSocio() {
        UUID socio = socioActivoConProducto();
        UUID producto = productoSintetico(socio, "BORRADOR", "APROBADA");
        UUID ajeno = vinculado(socioNuevo(), "ADMIN");
        int antes = contar("SELECT count(*) FROM publicidad.publicacion_comercial");

        assertThatThrownBy(() -> cu147.listar(socio, null, 10, null, portal(ajeno), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        assertThatThrownBy(() -> cu147.crear(
                        socio,
                        CU147ProductosDelSocioTest.datos("Intruso"),
                        UUID.randomUUID().toString(),
                        portal(ajeno),
                        false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        assertThatThrownBy(() -> cu147.cambiarEstado(socio, producto, "PUBLICAR", portal(ajeno), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        assertThatThrownBy(() -> cu147.imagen(socio, producto, ArchivoPorLeer.de(new byte[] {1}), portal(ajeno), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));

        assertThat(contar("SELECT count(*) FROM publicidad.publicacion_comercial"))
                .isEqualTo(antes);
        assertThat(uno("SELECT estado FROM publicidad.publicacion_comercial WHERE id = ?", producto))
                .as("no se publico")
                .isEqualTo("BORRADOR");
        // Limite: el admin del propio socio SI lista (la negativa no es un 404 para todos).
        UUID propio = vinculado(socio, "ADMIN");
        assertThat(cu147.listar(socio, null, 10, null, portal(propio), false)).isNotNull();
    }
}
