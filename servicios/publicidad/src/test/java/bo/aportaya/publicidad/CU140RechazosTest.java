package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.FilaDelCatalogo;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.Pagina;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Consulta;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.FiltroInvalido;
import bo.aportaya.publicidad.dominio.CursorDelCatalogo;
import bo.aportaya.publicidad.dominio.OrdenDelCatalogo;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
import bo.aportaya.publicidad.infraestructura.CategoriasDeLaTiendaRepositorio;
import bo.aportaya.publicidad.infraestructura.GuardadosRepositorio;
import bo.aportaya.publicidad.infraestructura.PerfilDeSocioRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.jooq.DSLContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-140 · los rechazos AP-CU140-01..05 contra PostgreSQL real, y que lo que no esta a la venta no aparece ni
 * buscando (R-PUB-04, R-PUB-07, R-PUB-09). El repositorio del catalogo esta VIGILADO: cuenta las consultas, para
 * probar que un filtro invalido se rechaza antes de abrir la consulta. Datos SINTETICOS.
 */
class CU140RechazosTest extends BaseDeLaTienda {

    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    private final AtomicInteger consultas = new AtomicInteger();
    private CU140ExplorarLaTienda tienda;
    private FixturaDeLaTienda tiendaFixtura;
    private UUID tecnologia;

    @BeforeEach
    void preparar() {
        var vigilado = new CatalogoDeAliadosRepositorio() {
            @Override
            public List<Publicacion> buscar(
                    DSLContext dsl,
                    OffsetDateTime ahora,
                    Filtros filtros,
                    OrdenDelCatalogo orden,
                    Optional<List<Object>> posicion,
                    int limite) {
                consultas.incrementAndGet();
                return super.buscar(dsl, ahora, filtros, orden, posicion, limite);
            }
        };
        tienda = new CU140ExplorarLaTienda(
                new Datos(dsl),
                vigilado,
                new CategoriasDeLaTiendaRepositorio(),
                new PerfilDeSocioRepositorio(),
                new GuardadosRepositorio(),
                Reloj.fijo(AHORA.toInstant()));
        tiendaFixtura = new FixturaDeLaTienda(dslFixtura, fixtura);
        tiendaFixtura.categoria("ALMACEN", "Almacén y abarrotes", 10, true);
        tecnologia = tiendaFixtura.categoria("TECNOLOGIA", "Tecnología", 20, true);
    }

    @AfterEach
    void limpiar() {
        tiendaFixtura.limpiar();
    }

    @Test
    @DisplayName("Dado un pedido con orden=PRECIO"
            + " · Cuando llega al catálogo"
            + " · Entonces responde 400 AP-CU140-01 y no consulta la base")
    void ordenNoAdmitido() {
        for (String orden : List.of("PRECIO", "precio_asc", "vigente_desde; DROP TABLE x", "RECIENTES ")) {
            var rechazo = rechazoDe(() -> pagina(consulta().orden(orden).armar()));
            assertThat(rechazo.codigo().valor()).as(orden).isEqualTo("AP-CU140-01");
        }
        assertThat(consultas).hasValue(0);
    }

    @Test
    @DisplayName("rechaza AP-CU140-02: precioMin mayor que precioMax, o un precio sin dos decimales, sin consultar")
    void precioInvalido() {
        assertThat(rechazoDe(() -> pagina(consulta().precios("10.00", "5.00").armar()))
                        .codigo()
                        .valor())
                .isEqualTo("AP-CU140-02");
        for (String malo : List.of("10.5", "10", "-1.00", "1e3", "10.000", "1234567890123.00")) {
            assertThat(rechazoDe(() -> pagina(consulta().precios(malo, null).armar()))
                            .codigo()
                            .valor())
                    .as(malo)
                    .isEqualTo("AP-CU140-02");
        }
        assertThat(consultas).hasValue(0);
        // Borde: minimo igual al maximo es valido.
        pagina(consulta().precios("5.00", "5.00").armar());
        assertThat(consultas).hasValue(1);
    }

    @Test
    @DisplayName("rechaza AP-CU140-03 (R-PUB-09): una categoría que no existe o está inactiva")
    void categoriaDesconocida() {
        tiendaFixtura.categoria("PRUEBA_APAGADA", "Apagada de prueba", 99, false);
        for (String categoria : List.of("NO_EXISTE", "PRUEBA_APAGADA")) {
            var rechazo = rechazoDe(() -> pagina(consulta().categoria(categoria).armar()));
            assertThat(rechazo.codigo().valor()).as(categoria).isEqualTo("AP-CU140-03");
        }
        assertThat(consultas).hasValue(0);
    }

    @Test
    @DisplayName(
            "rechaza AP-CU140-04: q con menos de 2 o más de 80 caracteres después de normalizar, o con el carácter nulo")
    void busquedaFueraDeRango() {
        for (String q : List.of("a", "  á  ", " ", "x".repeat(81), "é".repeat(81), "pan\0")) {
            var rechazo = rechazoDe(() -> pagina(consulta().q(q).armar()));
            assertThat(rechazo.codigo().valor()).as("q=[%s]", q).isEqualTo("AP-CU140-04");
        }
        assertThat(consultas).hasValue(0);
        // Bordes validos: 2 y 80 despues de normalizar ("é" + combinante cuenta 1).
        pagina(consulta().q("ab").armar());
        pagina(consulta().q("é".repeat(80)).armar());
        assertThat(consultas).hasValue(2);
    }

    @Test
    @DisplayName("rechaza AP-CU140-05: cursor de otro orden, de otros filtros, ilegible o junto con despuesDeFecha")
    void cursorInvalido() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Aliado de prueba rechazos");
        UUID pieza = tiendaFixtura.pieza(socio, "Oferta de rechazos");
        for (int i = 0; i < 3; i++) {
            tiendaFixtura.publicacion(socio, pieza, null, "10.0" + i, 2, AHORA.minusDays(1));
        }
        String cursor = pagina(
                        consulta().socio(socio).orden("PRECIO_ASC").limite(1).armar())
                .proximoCursor()
                .orElseThrow();
        consultas.set(0);

        var casos = List.of(
                consulta().socio(socio).orden("PRECIO_DESC").cursor(cursor),
                consulta()
                        .socio(socio)
                        .orden("PRECIO_ASC")
                        .precios("1.00", null)
                        .cursor(cursor),
                consulta().orden("PRECIO_ASC").cursor(cursor),
                // R0-2: cada filtro de la huella, uno por vez (q, categoria, precioMax, entrega y calificacion).
                consulta().socio(socio).orden("PRECIO_ASC").q("oferta").cursor(cursor),
                consulta().socio(socio).orden("PRECIO_ASC").categoria("ALMACEN").cursor(cursor),
                consulta()
                        .socio(socio)
                        .orden("PRECIO_ASC")
                        .precios(null, "99.00")
                        .cursor(cursor),
                consulta().socio(socio).orden("PRECIO_ASC").entrega(5).cursor(cursor),
                consulta().socio(socio).orden("PRECIO_ASC").calificacion(3).cursor(cursor),
                consulta().socio(socio).orden("PRECIO_ASC").cursor("no-es-un-cursor"),
                consulta().socio(socio).orden("PRECIO_ASC").cursor(cursor).despues(AHORA, UUID.randomUUID()),
                consulta().socio(socio).orden("PRECIO_ASC").despues(AHORA, UUID.randomUUID()));
        for (var caso : casos) {
            assertThat(rechazoDe(() -> pagina(caso.armar())).codigo().valor()).isEqualTo("AP-CU140-05");
        }
        assertThat(consultas).hasValue(0);
        // El mismo cursor con el mismo orden y filtros sigue: la segunda fila, distinta de la primera.
        var segunda = pagina(consulta()
                .socio(socio)
                .orden("PRECIO_ASC")
                .limite(1)
                .cursor(cursor)
                .armar());
        assertThat(segunda.items()).hasSize(1);
        assertThat(segunda.items().get(0).precio()).isEqualByComparingTo("10.01");
        assertThat(CursorDelCatalogo.INVALIDO.valor()).isEqualTo("AP-CU140-05");
    }

    @Test
    @DisplayName("rechaza R-PUB-04 y R-PUB-07: lo que no está a la venta no aparece ni buscándolo por su título"
            + " (pieza sin aprobar, socio suspendido, vencida, futura)")
    void noSeVeLoQueNoEstaALaVenta() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Aliado de prueba vidriera");
        UUID suspendido = tiendaFixtura.socio("SUSPENDIDO", "Aliado suspendido vidriera");
        String titulo = "Zapallo vidriera de prueba";
        UUID ok = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, titulo), null, "10.00", 2, AHORA.minusDays(1));
        UUID sinAprobar = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, titulo, null, "PENDIENTE"), null, "10.00", 2, AHORA.minusDays(1));
        UUID deSuspendido = tiendaFixtura.publicacion(
                suspendido, tiendaFixtura.pieza(suspendido, titulo), null, "10.00", 2, AHORA.minusDays(1));
        UUID vencida = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, titulo), null, "10.00", 2, AHORA.minusDays(3), AHORA);
        UUID futura = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, titulo), null, "10.00", 2, AHORA.plusSeconds(1));

        var vistas = pagina(consulta().q("zapallo vidriera").armar()).items().stream()
                .map(FilaDelCatalogo::publicacionId)
                .toList();
        assertThat(vistas).contains(ok).doesNotContain(sinAprobar, deSuspendido, vencida, futura);
        // R-PUB-07: el precio sale en BOB.
        assertThat(pagina(consulta().q("zapallo vidriera").armar()).items())
                .allSatisfy(f -> assertThat(f.moneda()).isEqualTo("BOB"));
    }

    @Test
    @DisplayName("Dado un socio SUSPENDIDO"
            + " · Cuando alguien pide su perfil"
            + " · Entonces recibe 404 igual que para un socio que no existe")
    void socioSuspendido() {
        UUID suspendido = tiendaFixtura.socio("SUSPENDIDO", "Aliado suspendido de prueba");
        tiendaFixtura.publicacion(
                suspendido, tiendaFixtura.pieza(suspendido, "Oferta de suspendido"), null, "9.00", 1, AHORA);
        UUID postulado = tiendaFixtura.socio("POSTULADO", "Aliado postulado de prueba");

        for (UUID socio : List.of(suspendido, postulado, UUID.randomUUID())) {
            Optional<?> perfil = transaccion.execute(e -> tienda.perfil(socio, contextoDe(UUID.randomUUID())));
            Optional<?> catalogo = transaccion.execute(
                    e -> tienda.catalogoDelSocio(socio, consulta().armar(), contextoDe(UUID.randomUUID())));
            assertThat(perfil).isEmpty();
            assertThat(catalogo).isEmpty();
        }
    }

    @Test
    @DisplayName("rechaza los comodines de LIKE: «50%» y «a_b» buscan el texto literal; y la búsqueda también"
            + " encuentra por razón social y por nombre de categoría (R-PUB-09)")
    void busquedaEnTodosLosCampos() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Ñandú Importaciones de prueba");
        UUID porSocio = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Mochila"), tecnologia, "70.00", 2, AHORA.minusDays(1));
        UUID porciento = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Descuento 50% total"), null, "20.00", 2, AHORA.minusDays(1));
        UUID quinientos = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Descuento 500 total"), null, "20.00", 2, AHORA.minusDays(1));
        UUID guion = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Codigo a_b", "texto", "APROBADA"), null, "20.00", 2, AHORA);
        UUID sinGuion =
                tiendaFixtura.publicacion(socio, tiendaFixtura.pieza(socio, "Codigo axb"), null, "20.00", 2, AHORA);

        assertThat(ids(pagina(consulta().q("nandu").socio(socio).armar()))).contains(porSocio, porciento, quinientos);
        assertThat(ids(pagina(consulta().q("TECNOLOGÍA").socio(socio).armar()))).containsExactly(porSocio);
        assertThat(ids(pagina(consulta().q("50%").socio(socio).armar()))).containsExactly(porciento);
        assertThat(ids(pagina(consulta().q("a_b").socio(socio).armar()))).containsExactly(guion);
        assertThat(ids(pagina(consulta().q("axb").socio(socio).armar()))).containsExactly(sinGuion);
    }

    @Test
    @DisplayName("rechaza R-PUB-09: una categoría inactiva no sale en el carrusel; las activas salen en su orden")
    void categorias() {
        tiendaFixtura.categoria("PRUEBA_INACTIVA", "Inactiva de prueba", 15, false);
        var codigos = transaccion.execute(e -> tienda.categorias(contextoDe(UUID.randomUUID()))).stream()
                .map(CU140ExplorarLaTienda.Categoria::codigo)
                .toList();
        assertThat(codigos).contains("ALMACEN", "TECNOLOGIA").doesNotContain("PRUEBA_INACTIVA");
        assertThat(codigos.indexOf("ALMACEN")).isLessThan(codigos.indexOf("TECNOLOGIA"));
    }

    /** El rechazo de CU-140 (400 en la web, por {@code RutasDeLaTienda}); falla si no rechazo. */
    static FiltroInvalido rechazoDe(Supplier<?> pedido) {
        var rechazo = catchThrowableOfType(FiltroInvalido.class, pedido::get);
        assertThat(rechazo).as("se esperaba un AP-CU140-0x").isNotNull();
        return rechazo;
    }

    private Pagina pagina(Consulta c) {
        ContextoSesion ctx = contextoDe(UUID.randomUUID());
        return transaccion.execute(e -> tienda.pagina(c, ctx));
    }

    private static List<UUID> ids(Pagina p) {
        return p.items().stream().map(FilaDelCatalogo::publicacionId).toList();
    }

    private static Pedido consulta() {
        return new Pedido();
    }
}
