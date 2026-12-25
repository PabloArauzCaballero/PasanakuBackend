package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.EntradaResena;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.ResenaVista;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Matriz negativa (H1.S2.M3 del plan de correcciones): una prueba por operacion de reseñas y sugerencias que pide el
 * recurso con un actor AJENO y espera 404 (sin contar por que), contra PostgreSQL real. Datos SINTETICOS.
 */
class CU141CU142ActorAjenoTest extends FixturaDeResenas {

    @Test
    @DisplayName(
            "rechaza a un usuario del negocio sin el permiso (403), y un vínculo anterior a los roles conserva lo que ya podía")
    void sinElPermiso() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 5, 5, null);
        UUID soloAnalitica = miembro("A_MEDIDA");
        dslFixtura.execute(
                """
                INSERT INTO publicidad.permiso_usuario_socio (representante_socio_comercial_id, permiso, otorgado_por, otorgado_en)
                SELECT id, 'ANALITICA_VER', usuario_id, now() FROM publicidad.representante_socio_comercial WHERE usuario_id = ?
                """,
                soloAnalitica);
        for (org.assertj.core.api.ThrowableAssert.ThrowingCallable accion :
                java.util.List.<org.assertj.core.api.ThrowableAssert.ThrowingCallable>of(
                        () -> cu141.responder(r.resenaId(), clave(), "Gracias", contextoDe(soloAnalitica)),
                        () -> cu142.delSocio(socio, null, null, contextoDe(soloAnalitica)),
                        () -> cu142.marcarLeidas(
                                socio, java.util.List.of(UUID.randomUUID()), contextoDe(soloAnalitica)))) {
            assertThatThrownBy(accion)
                    .isInstanceOfSatisfying(
                            bo.aportaya.publicidad.socios.dominio.ErrorDeSocio.class,
                            e -> assertThat(e.estado()).isEqualTo(403));
        }
        UUID previo = miembro(null);
        assertThat(cu142.delSocio(socio, null, null, contextoDe(previo))).isNotNull();
        assertThat(cu141.responder(r.resenaId(), clave(), "Gracias", contextoDe(previo)))
                .isNotNull();
    }

    private UUID miembro(String rol) {
        UUID u = fixtura.usuario();
        dslFixtura.execute(
                "INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por) VALUES (?, ?, 'ACTIVO', ?, ?)",
                socio,
                u,
                rol,
                u);
        return u;
    }

    @Test
    @DisplayName(
            "rechaza calificarCompra: el ajeno que califica la compra de otra persona recibe 404 y no se crea reseña")
    void calificarCompraDeUnAjeno() {
        UUID compraDelOtro = compra(fixtura.usuario(), "PAGADA");
        assertThatThrownBy(() ->
                        cu141.calificar(compraDelOtro, clave(), new EntradaResena(5, 5, null), contextoDe(comprador)))
                .isInstanceOf(NoEncontrado.class);
        assertThat(resenasDeLaCompra(compraDelOtro)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza responderResena: el ajeno (no representante activo del socio) recibe 404 y la reseña queda sin respuesta")
    void responderResenaComoAjeno() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 4, 4, null);
        UUID ajeno = fixtura.usuario();
        assertThatThrownBy(() -> cu141.responder(r.resenaId(), clave(), "Gracias", contextoDe(ajeno)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
        assertThat(dslFixtura
                        .fetchOne("SELECT respuesta_socio FROM publicidad.resena_compra WHERE id = ?", r.resenaId())
                        .get(0))
                .isNull();
    }

    @Test
    @DisplayName(
            "rechaza denunciarResena: el ajeno que denuncia una reseña que ya no es visible recibe 404 y no se crea denuncia")
    void denunciarResenaNoVisibleComoAjeno() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 2, 2, null);
        moderar(r.resenaId(), "EN_REVISION");
        UUID ajeno = fixtura.usuario();
        assertThatThrownBy(() -> cu141.denunciar(r.resenaId(), clave(), "OFENSIVA", null, contextoDe(ajeno)))
                .isInstanceOf(NoEncontrado.class);
        assertThat(denunciasDe(r.resenaId())).isZero();
    }

    @Test
    @DisplayName(
            "rechaza listarResenasDePublicacion y listarResenasDeSocio: el ajeno que pide algo que no está a la venta o un socio suspendido recibe 404")
    void listarResenasDeUnSocioOPublicacionNoVisibleComoAjeno() {
        UUID suspendido = fixtura.socio("SUSPENDIDO");
        UUID ajeno = fixtura.usuario();
        assertThatThrownBy(() -> cu141.deLaPublicacion(UUID.randomUUID(), null, null, contextoDe(ajeno)))
                .isInstanceOf(NoEncontrado.class);
        assertThatThrownBy(() -> cu141.delSocio(suspendido, null, null, contextoDe(ajeno)))
                .isInstanceOf(NoEncontrado.class);
    }

    @Test
    @DisplayName(
            "rechaza sugerirAlSocio: el ajeno que sugiere a un socio suspendido o inexistente recibe 404 y no se crea sugerencia")
    void sugerirAlSocioNoActivoComoAjeno() {
        UUID suspendido = fixtura.socio("SUSPENDIDO");
        UUID ajeno = fixtura.usuario();
        assertThatThrownBy(() -> cu142.sugerir(suspendido, clave(), sugerencia("Hola"), contextoDe(ajeno)))
                .isInstanceOf(NoEncontrado.class);
        assertThat(sugerenciasDe(ajeno)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza responder reseñas y tocar sugerencias a quien representa al negocio sin ese permiso (403 AP-CU150-02), por la ruta vieja también")
    void sinElPermisoPorRutaVieja() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 4, 4, null);
        UUID soloProductos = fixtura.usuario();
        UUID vinculo = dslFixtura
                .fetchOne(
                        "INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por) VALUES (?, ?, 'ACTIVO', 'A_MEDIDA', ?) RETURNING id",
                        socio,
                        soloProductos,
                        soloProductos)
                .get(0, UUID.class);
        dslFixtura.execute(
                "INSERT INTO publicidad.permiso_usuario_socio (representante_socio_comercial_id, permiso, otorgado_por, otorgado_en) VALUES (?, 'PRODUCTOS_VER', ?, now())",
                vinculo,
                soloProductos);
        for (org.assertj.core.api.ThrowableAssert.ThrowingCallable accion :
                java.util.List.<org.assertj.core.api.ThrowableAssert.ThrowingCallable>of(
                        () -> cu141.responder(r.resenaId(), clave(), "Gracias", contextoDe(soloProductos)),
                        () -> cu142.delSocio(socio, null, null, contextoDe(soloProductos)),
                        () -> cu142.marcarLeidas(
                                socio, java.util.List.of(UUID.randomUUID()), contextoDe(soloProductos)))) {
            assertThatThrownBy(accion).isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
                assertThat(e.estado()).isEqualTo(403);
                assertThat(e.codigo()).isEqualTo("AP-CU150-02");
            });
        }
    }
}
