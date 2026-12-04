package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.FilaDelCatalogo;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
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
 */
class CU138CatalogoDeAliadosTest extends BaseDePublicidad {

    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 4, 12, 0, 0, 0, ZoneOffset.UTC);

    private final List<UUID> creadas = new ArrayList<>();
    private CU138ConsultarCatalogoDeAliados catalogo;
    private UUID socio;
    private UUID pieza;

    @BeforeEach
    void preparar() {
        catalogo = new CU138ConsultarCatalogoDeAliados(
                new Datos(dsl), new CatalogoDeAliadosRepositorio(), Reloj.fijo(AHORA.toInstant()));
        socio = fixtura.socio("ACTIVO");
        pieza = fixtura.piezaAprobada(anuncianteDe(socio, "ACTIVO"));
    }

    @AfterEach
    void limpiar() {
        for (UUID id : creadas) {
            dslFixtura.execute("DELETE FROM publicidad.publicacion_comercial WHERE id = ?", id);
        }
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
