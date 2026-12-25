package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.FilaDelCatalogo;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.FiltroInvalido;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
import bo.aportaya.publicidad.infraestructura.CategoriasDeLaTiendaRepositorio;
import bo.aportaya.publicidad.infraestructura.GuardadosRepositorio;
import bo.aportaya.publicidad.infraestructura.PerfilDeSocioRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-140 · ubicacion y distancia contra PostgreSQL real. Coordenadas de plazas publicas; negocios SINTETICOS. */
class CU140CercaniaTest extends BaseDeLaTienda {

    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);
    private static final String CATEGORIA = "CERCANIA_PRUEBA";

    private CU140ExplorarLaTienda tienda;
    private FixturaDeLaTienda f;
    private UUID categoria;
    private UUID cerca;
    private UUID lejos;
    private UUID sinSucursal;

    @BeforeEach
    void preparar() {
        tienda = new CU140ExplorarLaTienda(
                new Datos(dsl),
                new CatalogoDeAliadosRepositorio(),
                new CategoriasDeLaTiendaRepositorio(),
                new PerfilDeSocioRepositorio(),
                new GuardadosRepositorio(),
                Reloj.fijo(AHORA.toInstant()));
        f = new FixturaDeLaTienda(dslFixtura, fixtura);
        categoria = f.categoria(CATEGORIA, "Cercania de prueba", 90, true);
        UUID paz = f.socio("ACTIVO", "Negocio de La Paz");
        sucursal(paz, "Centro", "-16.4955", "-68.1336", "ACTIVA");
        sucursal(paz, "Tambien en Santa Cruz", "-17.7833", "-63.1821", "ACTIVA");
        sucursal(paz, "Cerrada al lado", "-16.5000", "-68.1300", "INACTIVA");
        UUID cruz = f.socio("ACTIVO", "Negocio de Santa Cruz");
        sucursal(cruz, "Centro", "-17.7833", "-63.1821", "ACTIVA");
        UUID sin = f.socio("ACTIVO", "Negocio sin local");
        lejos = oferta(cruz, 1);
        sinSucursal = oferta(sin, 2);
        cerca = oferta(paz, 3);
    }

    @AfterEach
    void limpiar() {
        dslFixtura.execute(
                "DELETE FROM publicidad.sucursal_socio WHERE socio_comercial_id IN (SELECT socio_comercial_id FROM publicidad.publicacion_comercial WHERE id IN (?, ?))",
                cerca,
                lejos);
        f.limpiar();
    }

    private UUID oferta(UUID socio, int minutos) {
        return f.publicacion(
                socio, f.pieza(socio, "Oferta " + minutos), categoria, "10.00", 1, AHORA.minusMinutes(minutos));
    }

    private static void sucursal(UUID socio, String nombre, String lat, String lon, String estado) {
        dslFixtura.execute(
                """
                INSERT INTO publicidad.sucursal_socio (socio_comercial_id, nombre, direccion, ciudad, latitud, longitud, horario, estado, clave_idempotencia, actualizada_en)
                VALUES (?, ?, 'Calle de prueba', 'Prueba', ?::numeric, ?::numeric, '[]', ?, gen_random_uuid()::text, now())
                """,
                socio,
                nombre,
                lat,
                lon,
                estado);
    }

    private List<FilaDelCatalogo> recorrer(int limite) {
        List<FilaDelCatalogo> todas = new ArrayList<>();
        String cursor = null;
        do {
            var pagina = pedir(new FixturaDeLaTienda.Pedido()
                    .categoria(CATEGORIA)
                    .orden("CERCANIA")
                    .desde("-16.50", "-68.13", null)
                    .cursor(cursor)
                    .limite(limite));
            todas.addAll(pagina.items());
            cursor = pagina.proximoCursor().orElse(null);
        } while (cursor != null && todas.size() < 50);
        return todas;
    }

    private bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.Pagina pedir(
            FixturaDeLaTienda.Pedido pedido) {
        return transaccion.execute(t -> tienda.pagina(pedido.armar(), contextoDe(UUID.randomUUID())));
    }

    @Test
    @DisplayName(
            "Dadas ofertas de negocios con sucursales a distintas distancias · Cuando el participante ordena por CERCANIA y recorre todas las páginas · Entonces ve cada oferta una sola vez, de la más cercana a la más lejana, y al final las que no tienen sucursal")
    void deCercaALejos() {
        for (int limite : new int[] {1, 2, 20}) {
            assertThat(recorrer(limite))
                    .extracting(FilaDelCatalogo::publicacionId)
                    .containsExactly(cerca, lejos, sinSucursal);
        }
        var filas = recorrer(20);
        assertThat(filas.get(0).cercana().orElseThrow()).satisfies(c -> {
            assertThat(c.nombre()).as("la mas cercana ACTIVA").isEqualTo("Centro");
            assertThat(c.metros()).isBetween(1, 1000);
        });
        assertThat(filas.get(1).cercana().orElseThrow().metros()).isBetween(540_000, 550_000);
        assertThat(filas.get(2).cercana()).isEmpty();
    }

    @Test
    @DisplayName(
            "Dadas ofertas con sucursal cerca y lejos de donde está la persona · Cuando filtra por un radio de 5 km con cualquier orden · Entonces solo ve las que tienen una sucursal activa adentro")
    void radio() {
        for (String orden : List.of("RECIENTES", "CERCANIA", "PRECIO_ASC")) {
            assertThat(pedir(new FixturaDeLaTienda.Pedido()
                                    .categoria(CATEGORIA)
                                    .orden(orden)
                                    .desde("-16.50", "-68.13", 5))
                            .items())
                    .extracting(FilaDelCatalogo::publicacionId)
                    .containsExactly(cerca);
        }
    }

    @Test
    @DisplayName("rechaza CERCANIA o radio sin ubicación, y una coordenada sola, sin consultar la base")
    void sinUbicacion() {
        for (var p : List.of(
                new FixturaDeLaTienda.Pedido().orden("CERCANIA"),
                new FixturaDeLaTienda.Pedido().desde(null, null, 5),
                new FixturaDeLaTienda.Pedido().desde("-16.50", null, null))) {
            assertThatThrownBy(() -> pedir(p)).isInstanceOf(FiltroInvalido.class);
        }
    }
}
