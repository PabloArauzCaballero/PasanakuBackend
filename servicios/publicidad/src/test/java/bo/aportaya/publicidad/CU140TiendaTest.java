package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.FilaDelCatalogo;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.Pagina;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Consulta;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Perfil;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
import bo.aportaya.publicidad.infraestructura.CategoriasDeLaTiendaRepositorio;
import bo.aportaya.publicidad.infraestructura.GuardadosRepositorio;
import bo.aportaya.publicidad.infraestructura.PerfilDeSocioRepositorio;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-140 contra PostgreSQL real (Testcontainers, sql/aplicar.sql): busqueda normalizada con la expresion del indice
 * (R-PUB-09), filtros, orden estable con desempate por id y precio en BOB (R-PUB-07), solo lo que esta a la venta con
 * su pieza aprobada (R-PUB-04), categorias y el perfil del socio con sus estadisticas. Datos SINTETICOS.
 *
 * <p>Los nombres de las pruebas de aceptacion son los escenarios gherkin de CU-140 (verificar_criterios.py los
 * compara); las demas empiezan con «cuadre»: lo que devuelve la consulta coincide, fila por fila, con lo insertado.
 * Los rechazos y lo que no se ve: CU140RechazosTest. La compatibilidad con 1.1.0: CU138CatalogoDeAliadosTest.
 */
class CU140TiendaTest extends BaseDeLaTienda {

    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    private CU140ExplorarLaTienda tienda;
    private FixturaDeLaTienda tiendaFixtura;
    private UUID almacen;
    private UUID tecnologia;

    @BeforeEach
    void preparar() {
        var repositorio = new CatalogoDeAliadosRepositorio();
        tienda = new CU140ExplorarLaTienda(
                new Datos(dsl),
                repositorio,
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
    @DisplayName("Dada una oferta publicada cuyo título es «Café de Caranavi»"
            + " · Cuando el participante busca «cafe»"
            + " · Entonces la oferta aparece en la página")
    void buscaSinAcentos() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Tostaduria de prueba");
        UUID cafe = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Café de Caranavi"), almacen, "45.00", 3, AHORA.minusMinutes(1));
        UUID te = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Té de coca"), almacen, "12.00", 3, AHORA.minusMinutes(2));

        // R-PUB-09: sin acentos ni mayusculas, para los dos lados de la comparacion.
        for (String q : List.of("cafe", "CAFÉ", "  Café  ", "caranavi")) {
            var ids = ids(pag(consulta(q).conSocio(socio), contexto()));
            assertThat(ids).as("q=%s", q).containsExactly(cafe);
        }
        assertThat(ids(pag(consulta("cafe"), contexto()))).contains(cafe).doesNotContain(te);
    }

    @Test
    @DisplayName("Dadas ofertas de las categorías ALMACEN y TECNOLOGIA"
            + " · Cuando el participante filtra por categoria=ALMACEN"
            + " · Entonces solo ve las de ALMACEN, ordenadas de la más nueva a la más vieja con desempate por id")
    void filtraPorCategoria() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Aliado de prueba categorias");
        UUID pieza = tiendaFixtura.pieza(socio, "Oferta de prueba");
        OffsetDateTime mismoMomento = AHORA.minusHours(1);
        UUID a1 = tiendaFixtura.publicacion(socio, pieza, almacen, "10.00", 2, mismoMomento);
        UUID a2 = tiendaFixtura.publicacion(socio, pieza, almacen, "11.00", 2, mismoMomento);
        UUID vieja = tiendaFixtura.publicacion(socio, pieza, almacen, "12.00", 2, AHORA.minusDays(3));
        UUID t1 = tiendaFixtura.publicacion(socio, pieza, tecnologia, "13.00", 2, AHORA.minusMinutes(5));

        var pagina = pag(
                new FixturaDeLaTienda.Pedido().categoria("ALMACEN").limite(50).armar(), contexto());
        assertThat(pagina.items())
                .allSatisfy(
                        f -> assertThat(f.categoria().orElseThrow().codigo()).isEqualTo("ALMACEN"));
        var nuestras = ids(pagina).stream()
                .filter(List.of(a1, a2, vieja, t1)::contains)
                .toList();
        // Mismo vigente_desde: desempata el id DESC (orden de bytes del UUID, como lo compara PostgreSQL).
        var empatadas = new ArrayList<>(List.of(a1, a2));
        empatadas.sort(Comparator.comparing(UUID::toString).reversed());
        assertThat(nuestras).containsExactly(empatadas.get(0), empatadas.get(1), vieja);
    }

    @Test
    @DisplayName("Dado un socio ACTIVO con dos compras entregadas y una reseña de 4 estrellas"
            + " · Cuando el participante abre su página"
            + " · Entonces ve ventasConfirmadas 2, promedio 4.0 con 1 reseña, y ningún dato de contacto ni documento")
    void perfilDelSocio() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Aliado de prueba perfil");
        UUID publicacion = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Canasta de prueba"), almacen, "85.00", 3, AHORA.minusDays(10));
        UUID pagada = tiendaFixtura.compra(publicacion, "PAGADA", AHORA.minusDays(5), Duration.ofDays(1));
        tiendaFixtura.compra(publicacion, "ENTREGA_CONFIRMADA", AHORA.minusDays(4), Duration.ofDays(2));
        tiendaFixtura.compra(publicacion, "RETENIDA", AHORA.minusDays(1), null);
        tiendaFixtura.resena(pagada, 5, 4, "PUBLICADA");

        Perfil perfil = perfilDe(socio, contexto()).orElseThrow();
        assertThat(perfil.ventasConfirmadas()).isEqualTo(2);
        assertThat(perfil.calificacion().promedio()).contains("4.0");
        assertThat(perfil.calificacion().cantidad()).isEqualTo(1);
        assertThat(perfil.calificacion().cuatro()).isEqualTo(1);
        assertThat(perfil.entregaPromedioDias()).contains("1.5");
        assertThat(perfil.publicacionesActivas()).isEqualTo(1);
        assertThat(perfil.categoriaPrincipal().orElseThrow().codigo()).isEqualTo("ALMACEN");
        assertThat(perfil.nombre()).isEqualTo("Aliado de prueba perfil");
        // Respuesta minima (regla 90.1.8): el perfil no tiene donde llevar documento, contacto ni compradores.
        assertThat(Arrays.stream(Perfil.class.getRecordComponents())
                        .map(c -> c.getName().toLowerCase()))
                .noneMatch(n -> n.contains("documento")
                        || n.contains("email")
                        || n.contains("telefono")
                        || n.contains("representante")
                        || n.contains("comprad"));
        assertThat(perfil.toString()).doesNotContain("NIT-TIENDA-", "@ejemplo.invalid", "+5917");
    }

    @Test
    @DisplayName("cuadre: 45 ofertas con el mismo precio y la misma fecha se recorren de a 20 en los cuatro órdenes"
            + " sin repetir ni perder ninguna (desempate por id)")
    void paginacionEstable() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Aliado de prueba paginas");
        UUID pieza = tiendaFixtura.pieza(socio, "Oferta repetida de prueba");
        var cinco = new ArrayList<UUID>();
        var cuatro = new ArrayList<UUID>();
        var todas = new ArrayList<UUID>();
        for (int i = 0; i < 45; i++) {
            UUID id = tiendaFixtura.publicacion(socio, pieza, almacen, "50.00", 2, AHORA.minusDays(1));
            todas.add(id);
            if (i < 5) {
                tiendaFixtura.calificada(id, 5, AHORA.minusHours(3));
                cinco.add(id);
            } else if (i < 10) {
                tiendaFixtura.calificada(id, 4, AHORA.minusHours(3));
                cuatro.add(id);
            }
        }
        Comparator<UUID> asc = Comparator.comparing(UUID::toString);
        var sinResenas = todas.stream()
                .filter(id -> !cinco.contains(id) && !cuatro.contains(id))
                .sorted(asc.reversed())
                .toList();
        var mejor = new ArrayList<UUID>();
        mejor.addAll(cinco.stream().sorted(asc.reversed()).toList());
        mejor.addAll(cuatro.stream().sorted(asc.reversed()).toList());
        mejor.addAll(sinResenas);

        assertThat(recorrer(socio, "RECIENTES"))
                .containsExactlyElementsOf(todas.stream().sorted(asc.reversed()).toList());
        assertThat(recorrer(socio, "PRECIO_ASC"))
                .containsExactlyElementsOf(todas.stream().sorted(asc).toList());
        assertThat(recorrer(socio, "PRECIO_DESC"))
                .containsExactlyElementsOf(todas.stream().sorted(asc.reversed()).toList());
        assertThat(recorrer(socio, "MEJOR_CALIFICADOS")).containsExactlyElementsOf(mejor);
    }

    @Test
    @DisplayName("cuadre: cada filtro (precio con bordes incluidos, entrega, calificación, categoría, socio) deja"
            + " exactamente las ofertas que lo cumplen")
    void cadaFiltro() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Aliado de prueba filtros");
        UUID otro = tiendaFixtura.socio("ACTIVO", "Otro aliado de prueba filtros");
        UUID a = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Arroz de prueba"), almacen, "10.00", 2, AHORA.minusDays(1));
        UUID b = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Radio de prueba"), tecnologia, "100.00", 10, AHORA.minusDays(2));
        UUID c = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Balde de prueba"), null, "55.50", 5, AHORA.minusDays(3));
        UUID deOtro = tiendaFixtura.publicacion(
                otro, tiendaFixtura.pieza(otro, "Arroz del otro"), almacen, "10.00", 2, AHORA.minusDays(1));
        tiendaFixtura.calificada(a, 5, AHORA.minusDays(1));
        tiendaFixtura.calificada(b, 3, AHORA.minusDays(1));
        tiendaFixtura.resena(tiendaFixtura.compra(c, "PAGADA", AHORA.minusDays(1), null), 5, 5, "EN_REVISION");

        assertThat(ids(conPrecio(socio, "50.00", null))).containsExactlyInAnyOrder(b, c);
        assertThat(ids(conPrecio(socio, null, "55.50"))).containsExactlyInAnyOrder(a, c);
        assertThat(ids(conPrecio(socio, "55.50", "55.50"))).containsExactly(c);
        assertThat(ids(pagina(socio, null, null, 5, null))).containsExactlyInAnyOrder(a, c);
        assertThat(ids(pagina(socio, null, null, null, 4))).containsExactly(a);
        assertThat(ids(pagina(socio, null, null, null, 3))).containsExactlyInAnyOrder(a, b);
        assertThat(ids(pagina(socio, "ALMACEN", null, null, null))).containsExactly(a);
        assertThat(ids(pagina(socio, null, null, null, null)))
                .containsExactlyInAnyOrder(a, b, c)
                .doesNotContain(deOtro);
        assertThat(ids(delSocio(socio, consulta(null), contexto()).orElseThrow()))
                .containsExactlyInAnyOrder(a, b, c);

        // La resena EN_REVISION no cuenta (CU-141): c sigue sin estrellas.
        var filas = pag(consulta(null).conSocio(socio), contexto()).items();
        assertThat(fila(filas, a).calificacion().promedio()).contains("5.0");
        assertThat(fila(filas, c).calificacion().cantidad()).isZero();
        assertThat(fila(filas, c).categoria()).isEmpty();
        assertThat(fila(filas, b).categoria().orElseThrow().nombre()).isEqualTo("Tecnología");
        assertThat(fila(filas, c).precio()).isEqualByComparingTo(new BigDecimal("55.50"));
    }

    // -------------------------------------------------------------------------------------------------------------

    private List<UUID> recorrer(UUID socio, String orden) {
        var vistas = new ArrayList<UUID>();
        var tamanos = new ArrayList<Integer>();
        var pedido = new FixturaDeLaTienda.Pedido().socio(socio).orden(orden);
        for (int vuelta = 0; vuelta < 10; vuelta++) {
            var p = pag(pedido.armar(), contexto());
            tamanos.add(p.items().size());
            vistas.addAll(ids(p));
            if (p.proximoCursor().isEmpty()) {
                break;
            }
            pedido.cursor(p.proximoCursor().get());
        }
        assertThat(tamanos).as("orden %s", orden).containsExactly(20, 20, 5);
        assertThat(vistas).doesNotHaveDuplicates();
        return vistas;
    }

    private Pagina conPrecio(UUID socio, String min, String max) {
        return pag(pedido(socio).orden("PRECIO_ASC").precios(min, max).armar(), contexto());
    }

    private Pagina pagina(UUID socio, String categoria, String q, Integer entrega, Integer calificacion) {
        return pag(
                pedido(socio)
                        .categoria(categoria)
                        .q(q)
                        .entrega(entrega)
                        .calificacion(calificacion)
                        .armar(),
                contexto());
    }

    private static FixturaDeLaTienda.Pedido pedido(UUID socio) {
        return new FixturaDeLaTienda.Pedido().socio(socio).limite(50);
    }

    static Consulta consulta(String q) {
        return new FixturaDeLaTienda.Pedido().q(q).limite(50).armar();
    }

    /** Fuera de Spring no hay @Transactional: la transaccion la abre la prueba, como en produccion el servicio. */
    private Pagina pag(Consulta c, bo.aportaya.plataforma.dominio.ContextoSesion ctx) {
        return transaccion.execute(e -> tienda.pagina(c, ctx));
    }

    private Optional<Perfil> perfilDe(UUID socio, bo.aportaya.plataforma.dominio.ContextoSesion ctx) {
        return transaccion.execute(e -> tienda.perfil(socio, ctx));
    }

    private Optional<Pagina> delSocio(UUID socio, Consulta c, bo.aportaya.plataforma.dominio.ContextoSesion ctx) {
        return transaccion.execute(e -> tienda.catalogoDelSocio(socio, c, ctx));
    }

    private bo.aportaya.plataforma.dominio.ContextoSesion contexto() {
        return contextoDe(UUID.randomUUID());
    }

    private static List<UUID> ids(Pagina p) {
        return p.items().stream().map(FilaDelCatalogo::publicacionId).toList();
    }

    private static FilaDelCatalogo fila(List<FilaDelCatalogo> filas, UUID id) {
        return filas.stream()
                .filter(f -> f.publicacionId().equals(id))
                .findFirst()
                .orElseThrow();
    }
}
