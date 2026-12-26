package bo.aportaya.publicidad.socios;

import static bo.aportaya.publicidad.socios.CU150AnaliticaDelSocioTest.resena;
import static bo.aportaya.publicidad.socios.CU150AnaliticaDelSocioTest.sugerencia;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.Analitica;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-150 · los numeros de la analitica son los de las sucursales de quien mira, contra PostgreSQL real con el rol del
 * servicio. Un negocio con dos sucursales y una compra sin sucursal. Datos SINTETICOS.
 */
class CU150AnaliticaPorSucursalTest extends BaseDeSocios {

    private UUID socio;
    private UUID centro;
    private UUID norte;

    @BeforeEach
    void negocioConDosSucursales() {
        socio = socioActivoConProducto();
        centro = sucursalDe(socio);
        norte = sucursalDe(socio);
        UUID pub = productoSintetico(socio, "PUBLICADA", "APROBADA");
        resena(socio, pub, 5, "excelente", "PUBLICADA", centro);
        resena(socio, pub, 1, "tarde", "PUBLICADA", norte);
        resena(socio, pub, 3, null, "PUBLICADA", null);
        sugerencia(socio, pub, centro);
        sugerencia(socio, pub, norte);
        sugerencia(socio, pub, norte);
    }

    private static UUID limitado(UUID negocio, String rol, UUID... sucursales) {
        UUID u = vinculado(negocio, rol);
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET alcance_sucursales = 'ELEGIDAS' WHERE usuario_id = ?",
                u);
        for (UUID s : sucursales) {
            fixtura.execute(
                    """
                    INSERT INTO publicidad.sucursal_usuario_socio (representante_socio_comercial_id, sucursal_id, otorgado_por, otorgado_en)
                    SELECT id, ?, ?, now() FROM publicidad.representante_socio_comercial WHERE usuario_id = ?
                    """,
                    s,
                    u,
                    u);
        }
        return u;
    }

    private Analitica ve(UUID quien) {
        return cu150.ver(socio, null, null, portal(quien));
    }

    private void noExiste(UUID negocio, UUID quien) {
        assertThatThrownBy(() -> cu150.ver(negocio, null, null, portal(quien)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
    }

    @Test
    @DisplayName("Dado un usuario de una sola sucursal · Cuando ve la analítica · "
            + "Entonces cuenta solo las reseñas, las sugerencias y las ventas de esa sucursal")
    void soloLaSuya() {
        Analitica a = ve(limitado(socio, "VENTAS", centro));
        assertThat(a.socio().promedio()).contains("5.0");
        assertThat(a.socio().cantidad()).isEqualTo(1);
        assertThat(a.productos().cantidad()).isEqualTo(1);
        assertThat(a.positivas()).isEqualTo(1);
        assertThat(a.negativas()).isZero();
        assertThat(a.terminos()).extracting(t -> t.termino()).containsExactly("excelente");
        assertThat(a.tendencia()).singleElement().satisfies(t -> assertThat(t.negativas())
                .isZero());
        assertThat(a.sugerenciasRecibidas()).isEqualTo(1);
        assertThat(a.sugerenciasSinLeer()).isEqualTo(1);
        assertThat(a.estrellasDeSugerencias().cantidad()).isEqualTo(1);
        assertThat(a.ventasConfirmadas()).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "cuadre: con las dos sucursales suma las dos, sin la compra que no dice sucursal; con todas, suma todo")
    void lasDosYTodas() {
        Analitica dos = ve(limitado(socio, "ATENCION", centro, norte));
        assertThat(dos.socio().cantidad()).isEqualTo(2);
        assertThat(dos.sugerenciasRecibidas()).isEqualTo(3);
        assertThat(dos.ventasConfirmadas()).isEqualTo(5);
        Analitica todas = ve(vinculado(socio, "ADMIN"));
        assertThat(todas.socio().cantidad()).isEqualTo(3);
        assertThat(todas.sugerenciasRecibidas()).isEqualTo(3);
        assertThat(todas.ventasConfirmadas()).isEqualTo(6);
    }

    @Test
    @DisplayName("rechaza contar la sucursal recién quitada: en el pedido siguiente, con la misma sesión, ya no suma")
    void sucursalRecienQuitada() {
        UUID u = limitado(socio, "VENTAS", centro, norte);
        assertThat(ve(u).ventasConfirmadas()).isEqualTo(5);
        quitar(u, norte);
        assertThat(ve(u).ventasConfirmadas()).isEqualTo(2);
        quitar(u, centro);
        Analitica nada = ve(u);
        assertThat(nada.ventasConfirmadas()).as("sin sucursales no es «todas»").isZero();
        assertThat(nada.socio().cantidad()).isZero();
        assertThat(nada.sugerenciasRecibidas()).isZero();
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET estado = 'REVOCADO' WHERE usuario_id = ?", u);
        noExiste(socio, u);
    }

    private static void quitar(UUID usuario, UUID sucursal) {
        fixtura.execute(
                """
                UPDATE publicidad.sucursal_usuario_socio SET revocado_en = now(), revocado_por = ?
                 WHERE sucursal_id = ? AND revocado_en IS NULL AND representante_socio_comercial_id IN
                       (SELECT id FROM publicidad.representante_socio_comercial WHERE usuario_id = ?)
                """,
                usuario,
                sucursal,
                usuario);
    }

    @Test
    @DisplayName("rechaza a quien es de otro negocio (404) y a quien no tiene el permiso de analítica (403)")
    void otroNegocioYSinPermiso() {
        UUID otro = socioActivoConProducto();
        noExiste(socio, limitado(otro, "VENTAS", sucursalDe(otro)));
        noExiste(otro, limitado(socio, "VENTAS", centro));
        assertThatThrownBy(() -> ve(limitado(socio, "A_MEDIDA", centro)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(403);
                    assertThat(x.codigo()).isEqualTo("AP-CU150-02");
                });
    }
}
