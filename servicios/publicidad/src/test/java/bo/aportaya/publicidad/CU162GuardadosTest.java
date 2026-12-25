package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU162Guardados;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
import bo.aportaya.publicidad.infraestructura.GuardadosRepositorio;
import bo.aportaya.publicidad.infraestructura.ImagenesDeLaTiendaRepositorio;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-162 contra PostgreSQL real con el rol del servicio: cada persona ve solo lo suyo (politica de fila). */
class CU162GuardadosTest extends BaseDeCompras {

    private static final int POR_PERSONA = 8;

    private CU162Guardados cu162;
    private CU138ConsultarCatalogoDeAliados cu138;

    @BeforeEach
    void prepararCaso() {
        var guardados = new GuardadosRepositorio();
        var catalogo = new CatalogoDeAliadosRepositorio();
        cu162 = new CU162Guardados(
                new Datos(dsl),
                guardados,
                catalogo,
                transaccion.getTransactionManager(),
                Reloj.delSistema(),
                POR_PERSONA);
        cu138 = new CU138ConsultarCatalogoDeAliados(
                new Datos(dsl), catalogo, guardados, new ImagenesDeLaTiendaRepositorio(), Reloj.delSistema());
    }

    private UUID otraOferta() {
        return publicacion(socio, fixtura.piezaAprobada(anuncianteDe(socio)), "10.00", 1, null);
    }

    private List<UUID> deQuien(UUID persona) {
        return cu162.listar(50, null, contextoDe(persona)).items().stream()
                .map(f -> f.publicacion().publicacionId())
                .toList();
    }

    private boolean marcada(UUID persona) {
        return transaccion.execute(
                t -> cu138.una(oferta, contextoDe(persona)).orElseThrow().guardada());
    }

    @Test
    @DisplayName(
            "Dada una oferta a la venta · Cuando la persona la guarda dos veces · Entonces queda guardada una sola vez y el catálogo la marca como guardada")
    void dosVeces() {
        assertThat(marcada(comprador)).isFalse();
        cu162.guardar(oferta, contextoDe(comprador));
        cu162.guardar(oferta, contextoDe(comprador));
        assertThat(deQuien(comprador)).containsExactly(oferta);
        assertThat(marcada(comprador)).isTrue();
        cu162.quitar(oferta, contextoDe(comprador));
        cu162.quitar(oferta, contextoDe(comprador));
        assertThat(deQuien(comprador)).isEmpty();
    }

    @Test
    @DisplayName(
            "Dadas dos personas con guardados distintos · Cuando cada una lista los suyos con el rol real de la base · Entonces ninguna ve lo que guardó la otra")
    void cadaUnaLoSuyo() {
        UUID otra = fixtura.usuario();
        UUID segunda = otraOferta();
        cu162.guardar(oferta, contextoDe(comprador));
        cu162.guardar(segunda, contextoDe(otra));
        assertThat(deQuien(comprador)).containsExactly(oferta);
        assertThat(deQuien(otra)).containsExactly(segunda);
        assertThat(marcada(otra)).isFalse();
        // La base lo sostiene aunque el codigo olvide el filtro por persona.
        Integer visibles = transaccion.execute(t -> new Datos(dsl).conContexto(contextoDe(otra), d -> d.fetchOne(
                        "SELECT count(*) FROM publicidad.publicacion_guardada WHERE usuario_id = ?", comprador)
                .get(0, Integer.class)));
        assertThat(visibles).isZero();
    }

    @Test
    @DisplayName(
            "Dada una oferta guardada que el negocio pausó · Cuando la persona abre sus guardados · Entonces la ve como no disponible")
    void pausada() {
        cu162.guardar(oferta, contextoDe(comprador));
        dslFixtura.execute("UPDATE publicidad.publicacion_comercial SET estado = 'PAUSADA' WHERE id = ?", oferta);
        assertThat(cu162.listar(20, null, contextoDe(comprador)).items())
                .singleElement()
                .satisfies(f -> assertThat(f.disponible()).isFalse());
        UUID nueva = fixtura.usuario();
        assertThatThrownBy(() -> cu162.guardar(oferta, contextoDe(nueva))).isInstanceOf(NoEncontrado.class);
    }

    @Test
    @DisplayName(
            "Dada una persona con más guardados que los de una página · Cuando recorre todas las páginas · Entonces ve cada uno una sola vez, del último al primero")
    void paginas() {
        List<UUID> todas = new ArrayList<>(List.of(oferta, otraOferta(), otraOferta(), otraOferta(), otraOferta()));
        todas.forEach(p -> cu162.guardar(p, contextoDe(comprador)));
        List<UUID> vistas = new ArrayList<>();
        String cursor = null;
        do {
            var pagina = cu162.listar(2, cursor, contextoDe(comprador));
            pagina.items().forEach(f -> vistas.add(f.publicacion().publicacionId()));
            cursor = pagina.proximoCursor().orElse(null);
        } while (cursor != null);
        assertThat(vistas).doesNotHaveDuplicates().containsExactlyElementsOf(todas.reversed());
    }

    @Test
    @DisplayName("rechaza guardar pasado el tope (AP-CU162-01), y volver a guardar lo que ya estaba no cuenta")
    void tope() {
        cu162.guardar(oferta, contextoDe(comprador));
        UUID pieza = fixtura.piezaAprobada(anuncianteDe(socio));
        dslFixtura.execute(
                """
                WITH p AS (
                    INSERT INTO publicidad.publicacion_comercial (id, socio_comercial_id, pieza_creativa_id, precio, moneda, entrega_estimada_dias, vigente_desde, estado)
                    SELECT gen_random_uuid(), ?, ?, 1, 'BOB', 1, now(), 'PUBLICADA' FROM generate_series(2, ?) RETURNING id)
                INSERT INTO publicidad.publicacion_guardada (usuario_id, publicacion_comercial_id, guardada_en)
                SELECT ?, id, now() FROM p
                """,
                socio,
                pieza,
                POR_PERSONA,
                comprador);
        UUID una = otraOferta();
        assertThatThrownBy(() -> cu162.guardar(una, contextoDe(comprador)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU162-01"));
        cu162.guardar(oferta, contextoDe(comprador));
    }

    @Test
    @DisplayName("rechaza la base un segundo guardado de la misma persona (R-PUB-19)")
    void laBaseLoExige() {
        cu162.guardar(oferta, contextoDe(comprador));
        assertThat(rechazaLaBase(
                        "INSERT INTO publicidad.publicacion_guardada (usuario_id, publicacion_comercial_id, guardada_en) VALUES (?, ?, now())",
                        comprador,
                        oferta))
                .contains("uq_publicacion_guardada_persona");
    }
}
