package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.FilaDelCatalogo;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.Pagina;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
import bo.aportaya.publicidad.infraestructura.CategoriasDeLaTiendaRepositorio;
import bo.aportaya.publicidad.infraestructura.GuardadosRepositorio;
import bo.aportaya.publicidad.infraestructura.PerfilDeSocioRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-140 · los desempates que el veredicto R0 del PR #616 encontro sin proteccion: MEJOR_CALIFICADOS por cantidad de
 * resenas antes que por id, tambien a traves del corte de pagina (R0-3, contrato «promedio DESC, cantidad de resenas
 * DESC, id DESC»), y la categoria principal del socio por el orden del carrusel (R0-6). Los ids son aleatorios: la
 * prueba reparte las resenas segun el orden de los ids para que un desempate solo por id de un resultado DISTINTO.
 * Contra PostgreSQL real; datos SINTETICOS, sin depender de la semilla 27.
 */
class CU140DesempatesTest extends BaseDeLaTienda {

    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    private CU140ExplorarLaTienda tienda;
    private FixturaDeLaTienda tiendaFixtura;
    private UUID almacen;
    private UUID tecnologia;

    @BeforeEach
    void preparar() {
        tienda = new CU140ExplorarLaTienda(
                new Datos(dsl),
                new CatalogoDeAliadosRepositorio(),
                new CategoriasDeLaTiendaRepositorio(),
                new PerfilDeSocioRepositorio(),
                new GuardadosRepositorio(),
                Reloj.fijo(AHORA.toInstant()));
        tiendaFixtura = new FixturaDeLaTienda(dslFixtura, fixtura);
        almacen = tiendaFixtura.categoria("ALMACEN", "Almacén y abarrotes", 10, true);
        tecnologia = tiendaFixtura.categoria("TECNOLOGIA", "Tecnología", 20, true);
    }

    @AfterEach
    void limpiar() {
        tiendaFixtura.limpiar();
    }

    @Test
    @DisplayName("cuadre: con el mismo promedio, MEJOR_CALIFICADOS pone primero las de más reseñas y pagina de a 2"
            + " sin repetir ni perder aunque el corte caiga entre dos cantidades distintas")
    void mismoPromedioDistintaCantidad() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Aliado de prueba desempate");
        UUID pieza = tiendaFixtura.pieza(socio, "Oferta de desempate");
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < 6; i++) {
            ids.add(tiendaFixtura.publicacion(socio, pieza, almacen, "30.00", 2, AHORA.minusDays(1)));
        }
        // Orden de bytes del UUID, como lo compara PostgreSQL: las tres MENORES llevan 3 resenas de 5 y las tres
        // mayores 1 de 5. Desempatar solo por id DESC las daria al reves.
        ids.sort(Comparator.comparing(UUID::toString));
        for (int i = 0; i < 6; i++) {
            int resenas = i < 3 ? 3 : 1;
            for (int r = 0; r < resenas; r++) {
                tiendaFixtura.calificada(ids.get(i), 5, AHORA.minusHours(2 + r));
            }
        }
        var esperado = List.of(ids.get(2), ids.get(1), ids.get(0), ids.get(5), ids.get(4), ids.get(3));

        var vistas = new ArrayList<UUID>();
        var tamanos = new ArrayList<Integer>();
        var pedido = new FixturaDeLaTienda.Pedido()
                .socio(socio)
                .orden("MEJOR_CALIFICADOS")
                .limite(2);
        for (int vuelta = 0; vuelta < 6; vuelta++) {
            Pagina p = transaccion.execute(e -> tienda.pagina(pedido.armar(), contextoDe(UUID.randomUUID())));
            tamanos.add(p.items().size());
            p.items().stream().map(FilaDelCatalogo::publicacionId).forEach(vistas::add);
            if (p.proximoCursor().isEmpty()) {
                break;
            }
            pedido.cursor(p.proximoCursor().get());
        }
        assertThat(vistas).containsExactlyElementsOf(esperado);
        assertThat(tamanos).startsWith(2, 2, 2);
    }

    @Test
    @DisplayName("cuadre: si dos categorías empatan en publicaciones a la venta, la principal del socio es la de menor"
            + " orden del carrusel")
    void categoriaPrincipalEmpatada() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Aliado de prueba empate de categorias");
        UUID pieza = tiendaFixtura.pieza(socio, "Oferta de empate");
        tiendaFixtura.publicacion(socio, pieza, tecnologia, "20.00", 2, AHORA.minusDays(1));
        tiendaFixtura.publicacion(socio, pieza, almacen, "10.00", 2, AHORA.minusDays(2));

        var perfil = transaccion
                .execute(e -> tienda.perfil(socio, contextoDe(UUID.randomUUID())))
                .orElseThrow();
        assertThat(perfil.publicacionesActivas()).isEqualTo(2);
        // ALMACEN (orden 10) antes que TECNOLOGIA (orden 20), aunque TECNOLOGIA sea la mas nueva.
        assertThat(perfil.categoriaPrincipal().orElseThrow().codigo()).isEqualTo("ALMACEN");
    }
}
