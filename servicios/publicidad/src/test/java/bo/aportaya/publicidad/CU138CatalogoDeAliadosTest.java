package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.FilaDelCatalogo;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
import bo.aportaya.publicidad.infraestructura.CategoriasDeLaTiendaRepositorio;
import bo.aportaya.publicidad.infraestructura.GuardadosRepositorio;
import bo.aportaya.publicidad.infraestructura.PerfilDeSocioRepositorio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CORR-C H4 · el catalogo de aliados contra PostgreSQL real (Testcontainers, sql/aplicar.sql).
 *
 * <p>CU-138 (R-PUB-07, R-PUB-04). Que se muestra (PUBLICADA, vigente, socio ACTIVO, pieza APROBADA del mismo socio), en que
 * orden y como pagina; y que la base rechaza lo que R-PUB-07 prohibe. Datos SINTETICOS.
 *
 * <p>MKT Ola 1 (contrato 1.3.0): el catalogo sin filtros sigue siendo el de 1.1.0, y ademas trae la misma fila que
 * CU-140 (categoria y calificacion) y un {@code proximoCursor} con el que se sigue paginando por CU-140.
 */
class CU138CatalogoDeAliadosTest extends BaseDeLaTienda {

    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 4, 12, 0, 0, 0, ZoneOffset.UTC);

    private final List<UUID> creadas = new ArrayList<>();
    private CU138ConsultarCatalogoDeAliados catalogo;
    private UUID socio;
    private UUID pieza;
    private CU140ExplorarLaTienda tienda;
    private FixturaDeLaTienda tiendaFixtura;

    @BeforeEach
    void preparar() {
        catalogo = new CU138ConsultarCatalogoDeAliados(
                new Datos(dsl),
                new CatalogoDeAliadosRepositorio(),
                new GuardadosRepositorio(),
                new bo.aportaya.publicidad.infraestructura.ImagenesDeLaTiendaRepositorio(),
                Reloj.fijo(AHORA.toInstant()));
        socio = fixtura.socio("ACTIVO");
        pieza = fixtura.piezaAprobada(anuncianteDe(socio, "ACTIVO"));
        tienda = new CU140ExplorarLaTienda(
                new Datos(dsl),
                new CatalogoDeAliadosRepositorio(),
                new CategoriasDeLaTiendaRepositorio(),
                new PerfilDeSocioRepositorio(),
                new GuardadosRepositorio(),
                Reloj.fijo(AHORA.toInstant()));
        tiendaFixtura = new FixturaDeLaTienda(dslFixtura, fixtura);
    }

    @AfterEach
    void limpiar() {
        for (UUID id : creadas) {
            dslFixtura.execute("DELETE FROM publicidad.publicacion_comercial WHERE id = ?", id);
        }
        tiendaFixtura.limpiar();
    }

    @Test
    @DisplayName("Dada una publicacion_comercial PUBLICADA y vigente de un socio ACTIVO con su pieza APROBADA"
            + " · Cuando un participante abre el catálogo"
            + " · Entonces la ve con su precio, su moneda y el nombre del socio")
    void seMuestra() {
        UUID id = publicacion(socio, pieza, "120.50", "PUBLICADA", AHORA.minusDays(1), null);

        var fila = una(id).orElseThrow();
        assertThat(fila.precio()).isEqualByComparingTo(new BigDecimal("120.50"));
        assertThat(fila.moneda()).isEqualTo("BOB");
        assertThat(fila.nombreDelSocio()).startsWith("Socio ");
        assertThat(fila.imagenUrl()).contains("https://cdn.aportaya.bo/pieza.png");
        assertThat(ids(pagina(50, Optional.empty(), Optional.empty()))).contains(id);
    }

    @Test
    @DisplayName("Dada una publicación que todavía no empezó o que ya venció"
            + " · Cuando un participante abre el catálogo"
            + " · Entonces no la ve")
    void bordesDeVigencia() {
        UUID futura = publicacion(socio, pieza, "10.00", "PUBLICADA", AHORA.plusSeconds(1), null);
        UUID vencida = publicacion(socio, pieza, "10.00", "PUBLICADA", AHORA.minusDays(2), AHORA);
        UUID justo = publicacion(socio, pieza, "10.00", "PUBLICADA", AHORA, AHORA.plusSeconds(1));

        var vistas = ids(pagina(50, Optional.empty(), Optional.empty()));
        assertThat(vistas).doesNotContain(futura, vencida).contains(justo);
    }

    @Test
    @DisplayName("Dadas varias publicaciones a la venta"
            + " · Cuando el participante pagina de a una"
            + " · Entonces las recorre de la más nueva a la más vieja sin repetir ni saltear")
    void pagina() {
        UUID vieja = publicacion(socio, pieza, "10.00", "PUBLICADA", AHORA.minusDays(3), null);
        UUID media = publicacion(socio, pieza, "20.00", "PUBLICADA", AHORA.minusDays(2), null);
        UUID nueva = publicacion(socio, pieza, "30.00", "PUBLICADA", AHORA.minusDays(1), null);

        var vistas = new ArrayList<UUID>();
        Optional<OffsetDateTime> fecha = Optional.empty();
        Optional<UUID> id = Optional.empty();
        for (int vuelta = 0; vuelta < 100; vuelta++) {
            var p = pagina(1, fecha, id);
            p.items().forEach(f -> vistas.add(f.publicacionId()));
            if (p.proximoId().isEmpty()) {
                break;
            }
            fecha = p.proximoFecha();
            id = p.proximoId();
        }
        var nuestras =
                vistas.stream().filter(List.of(vieja, media, nueva)::contains).toList();
        assertThat(nuestras).containsExactly(nueva, media, vieja);
        assertThat(vistas).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName(
            "Dada una publicación en borrador, pausada o retirada, de un socio no ACTIVO o con la pieza de otro socio"
                    + " · Cuando un participante abre el catálogo o su detalle"
                    + " · Entonces no la ve")
    void noSeMuestra() {
        UUID borrador = publicacion(socio, pieza, "10.00", "BORRADOR", AHORA.minusDays(1), null);
        UUID pausada = publicacion(socio, pieza, "10.00", "PAUSADA", AHORA.minusDays(1), null);
        UUID retirada = publicacion(socio, pieza, "10.00", "RETIRADA", AHORA.minusDays(1), null);
        UUID suspendido = fixtura.socio("SUSPENDIDO");
        UUID deSuspendido = publicacion(
                suspendido,
                fixtura.piezaAprobada(anuncianteDe(suspendido, "ACTIVO")),
                "10.00",
                "PUBLICADA",
                AHORA.minusDays(1),
                null);
        UUID otro = fixtura.socio("ACTIVO");
        UUID conPiezaAjena = publicacion(otro, pieza, "10.00", "PUBLICADA", AHORA.minusDays(1), null);

        var vistas = ids(pagina(50, Optional.empty(), Optional.empty()));
        assertThat(vistas).doesNotContain(borrador, pausada, retirada, deSuspendido, conPiezaAjena);
        assertThat(una(conPiezaAjena)).isEmpty();
        assertThat(una(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("Dada una publicación con precio cero, moneda distinta de BOB o vigencia al revés"
            + " · Cuando se intenta guardar"
            + " · Entonces la base la rechaza")
    void laBaseRechaza() {
        String insertar =
                """
                INSERT INTO publicidad.publicacion_comercial
                    (socio_comercial_id, pieza_creativa_id, precio, moneda, entrega_estimada_dias,
                     vigente_desde, vigente_hasta, estado)
                VALUES (?, ?, ?::numeric, ?, 3, ?::timestamptz, ?::timestamptz, 'PUBLICADA')
                """;
        assertThat(rechazaLaBase(insertar, socio, pieza, "0.00", "BOB", AHORA, null))
                .contains("ck_publicacion_comercial_precio");
        // R-PUB-07 · la moneda es la del contrato del catalogo (BOB): ni otra ISO valida ni basura.
        for (String moneda : new String[] {"USD", "EUR", "bob"}) {
            assertThat(rechazaLaBase(insertar, socio, pieza, "10.00", moneda, AHORA, null))
                    .contains("ck_publicacion_comercial_moneda");
        }
        assertThat(rechazaLaBase(insertar, socio, pieza, "10.00", "BOB", AHORA, AHORA.minusDays(1)))
                .contains("ck_publicacion_comercial_vigencia");
    }

    @Test
    @DisplayName("cuadre: la tarjeta de 1.1.0 es la misma fila que la de CU-140 y su calificación cuenta solo las"
            + " reseñas PUBLICADAS, con un decimal HALF_UP (4.25 → 4.3), igual que el filtro y el perfil del socio")
    void calificacionEnLaTarjeta() {
        UUID s = tiendaFixtura.socio("ACTIVO", "Aliado de prueba agregados");
        UUID p = tiendaFixtura.publicacion(
                s, tiendaFixtura.pieza(s, "Oferta agregada"), null, "30.00", 2, AHORA.minusDays(1));
        for (int estrellas : new int[] {5, 4, 4, 4}) {
            tiendaFixtura.calificada(p, estrellas, AHORA.minusDays(1));
        }
        tiendaFixtura.resena(tiendaFixtura.compra(p, "PAGADA", AHORA.minusDays(1), null), 1, 1, "OCULTA");
        tiendaFixtura.resena(tiendaFixtura.compra(p, "PAGADA", AHORA.minusDays(1), null), 1, 1, "EN_REVISION");

        var fila = una(p).orElseThrow();
        assertThat(fila.calificacion().cantidad()).isEqualTo(4);
        assertThat(fila.calificacion().suma()).isEqualTo(17);
        assertThat(fila.calificacion().promedio()).contains("4.3");
        assertThat(ids(deCu140(new FixturaDeLaTienda.Pedido().socio(s).calificacion(5))))
                .isEmpty();
        var deCu140 = deCu140(new FixturaDeLaTienda.Pedido().socio(s).calificacion(4));
        // Las fotos vienen solo en el detalle (contrato 3.0.0); todo lo demas es la misma fila.
        assertThat(deCu140.items())
                .usingRecursiveFieldByFieldElementComparatorIgnoringFields("fotos")
                .containsExactly(fila);
        assertThat(fila.fotos()).hasSize(1);

        var perfil = transaccion
                .execute(e -> tienda.perfil(s, contextoDe(UUID.randomUUID())))
                .orElseThrow();
        assertThat(perfil.calificacion().cinco()).isEqualTo(4);
        assertThat(perfil.calificacion().uno()).isZero();
        assertThat(perfil.ventasConfirmadas()).isEqualTo(6);
        assertThat(perfil.entregaPromedioDias()).contains("0.0");
    }

    @Test
    @DisplayName("cuadre: el proximoCursor de 1.1.0 sigue paginando por CU-140 (RECIENTES, sin filtros) y da la misma"
            + " página siguiente que despuesDeFecha/despuesDeId")
    void cursorDe110SigueEnCu140() {
        for (int i = 0; i < 3; i++) {
            publicacion(socio, pieza, "10.00", "PUBLICADA", AHORA.minusDays(4).plusMinutes(i), null);
        }
        var primera = pagina(1, Optional.empty(), Optional.empty());
        var porCursor = deCu140(new FixturaDeLaTienda.Pedido()
                .cursor(primera.proximoCursor().orElseThrow())
                .limite(1));
        var porFecha = pagina(1, primera.proximoFecha(), primera.proximoId());
        assertThat(ids(porCursor))
                .hasSize(1)
                .doesNotContainAnyElementsOf(ids(primera))
                .isEqualTo(ids(porFecha));
    }

    private CU138ConsultarCatalogoDeAliados.Pagina deCu140(FixturaDeLaTienda.Pedido pedido) {
        return transaccion.execute(e -> tienda.pagina(pedido.armar(), contextoDe(UUID.randomUUID())));
    }

    /** Fuera de Spring no hay @Transactional: la transaccion la abre la prueba, como en produccion el servicio. */
    private CU138ConsultarCatalogoDeAliados.Pagina pagina(int limite, Optional<OffsetDateTime> f, Optional<UUID> id) {
        return transaccion.execute(estado -> catalogo.pagina(f, id, limite, contextoDe(UUID.randomUUID())));
    }

    private Optional<FilaDelCatalogo> una(UUID publicacionId) {
        return transaccion.execute(estado -> catalogo.una(publicacionId, contextoDe(UUID.randomUUID())));
    }

    private static List<UUID> ids(CU138ConsultarCatalogoDeAliados.Pagina p) {
        return p.items().stream().map(FilaDelCatalogo::publicacionId).toList();
    }

    private UUID anuncianteDe(UUID socioId, String estado) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.anunciante
                    (id, tipo, socio_comercial_id, razon_social_facturacion, estado, creado_en)
                VALUES (?, 'SOCIO_COMERCIAL', ?, 'Aliado de prueba', ?, now())
                """,
                id,
                socioId,
                estado);
        return id;
    }

    private UUID publicacion(
            UUID socioId, UUID piezaId, String precio, String estado, OffsetDateTime desde, OffsetDateTime hasta) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.publicacion_comercial
                    (id, socio_comercial_id, pieza_creativa_id, precio, moneda, entrega_estimada_dias,
                     vigente_desde, vigente_hasta, estado)
                VALUES (?, ?, ?, ?::numeric, 'BOB', 3, ?::timestamptz, ?::timestamptz, ?)
                """,
                id,
                socioId,
                piezaId,
                precio,
                desde,
                hasta,
                estado);
        creadas.add(id);
        return id;
    }
}
