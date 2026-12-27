package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-144 · arreglos de la revision R0 de #641 sobre la confirmacion de una importacion, contra PostgreSQL real: el socio
 * que ya no es operable (R0-641 #3) y la categoria desactivada despues de cargar (R0-641 BAJA-3). En una clase aparte de
 * {@link CU144CargarCatalogoTest} por el tope de 300 lineas; usa sus planillas SINTETICAS.
 */
class CU144ConfirmarRevalidaTest extends BaseDeSocios {

    @Test
    @DisplayName(
            "rechaza confirmar la importación de un socio SUSPENDIDO (422 AP-CU144-04, sigue LISTA y no se crea nada, R0-641 #3)")
    void socioSuspendidoNoConfirma() {
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        UUID id = cu144.cargar(
                        socio,
                        ArchivoPorLeer.de(CU144CargarCatalogoTest.tresFilas()),
                        ArchivoPorLeer.de(CU144CargarCatalogoTest.tresImagenes()),
                        UUID.randomUUID().toString(),
                        portal(admin),
                        false)
                .cabecera()
                .id();
        fixtura.execute("UPDATE publicidad.socio_comercial SET estado = 'SUSPENDIDO' WHERE id = ?", socio);
        assertThatThrownBy(() -> cu144.confirmar(socio, id, portal(admin), false))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(422);
                    assertThat(x.codigo()).isEqualTo("AP-CU144-04");
                });
        assertThat(uno("SELECT estado FROM publicidad.importacion_catalogo WHERE id = ?", id))
                .isEqualTo("LISTA");
        assertThat(contar("SELECT count(*) FROM publicidad.publicacion_comercial WHERE socio_comercial_id = ?", socio))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza confirmar una importación cuya categoría se desactivó después de cargarla (409 AP-CU144-02, nada sin categoría, R0-641 BAJA-3)")
    void categoriaDesactivadaAlConfirmar() {
        String codigo =
                "TEMPORAL_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        fixtura.execute(
                """
                INSERT INTO publicidad.categoria_comercial (codigo, nombre, orden, icono_clave, activa)
                VALUES (?, 'Temporal sintetica', 99, 'temporal', true)
                """,
                codigo);
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        UUID id = cu144.cargar(
                        socio,
                        ArchivoPorLeer.de(csv("Taza temporal,,45.00,,3," + codigo + ",a.jpg,")),
                        ArchivoPorLeer.de(CU144CargarCatalogoTest.tresImagenes()),
                        UUID.randomUUID().toString(),
                        portal(admin),
                        false)
                .cabecera()
                .id();
        fixtura.execute("UPDATE publicidad.categoria_comercial SET activa = false WHERE codigo = ?", codigo);
        assertThatThrownBy(() -> cu144.confirmar(socio, id, portal(admin), false))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(409);
                    assertThat(x.codigo()).isEqualTo("AP-CU144-02");
                });
        assertThat(uno("SELECT estado FROM publicidad.importacion_catalogo WHERE id = ?", id))
                .isEqualTo("LISTA");
        assertThat(contar("SELECT count(*) FROM publicidad.publicacion_comercial WHERE socio_comercial_id = ?", socio))
                .isZero();
    }
}
