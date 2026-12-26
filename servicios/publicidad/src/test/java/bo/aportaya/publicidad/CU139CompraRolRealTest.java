package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras;
import bo.aportaya.publicidad.infraestructura.MisComprasRepositorio;
import bo.aportaya.publicidad.infraestructura.SucursalesRepositorio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.ProductosDelSocioRepositorio;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** ADR-093 · comprar a un aliado con {@code svc_publicidad} y la sesion de la persona: lo propio funciona, lo ajeno no. */
class CU139CompraRolRealTest extends BaseDeCompras {

    private Datos datosDelServicio;
    private TransactionTemplate enElServicio;
    private ConsultarMisCompras misCompras;

    @BeforeEach
    void conElRolReal() {
        var fuente = ComoElServicio.conRol("svc_publicidad");
        var gestor = new DataSourceTransactionManager(fuente);
        datosDelServicio = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        enElServicio = new TransactionTemplate(gestor);
        // `cu139` ya entra con el rol real: lo arma BaseDeCompras sobre ComoElServicio.conRol.
        misCompras = new ConsultarMisCompras(
                datosDelServicio, new MisComprasRepositorio(), new SucursalesRepositorio(), gestor);
    }

    @Test
    @DisplayName("rls: quien compra registra su compra, la ve en su lista y repetir la clave no compra dos veces")
    void compraYLaVe() {
        String clave = UUID.randomUUID().toString();
        var compra = comprar(clave, oferta, "120.00");

        assertThat(compra.estado()).isEqualTo("RETENIDA");
        assertThat(comprar(clave, oferta, "120.00").compraId()).isEqualTo(compra.compraId());
        assertThat(misCompras.listar(null, null, contextoDe(comprador)).items())
                .singleElement()
                .satisfies(c -> {
                    assertThat(c.compraId()).isEqualTo(compra.compraId());
                    assertThat(c.categoriaCodigo())
                            .as("el producto no tiene categoria")
                            .isEmpty();
                });
        dslFixtura.execute(
                "UPDATE publicidad.publicacion_comercial SET categoria_id = ?::uuid WHERE id = ?::uuid",
                new FixturaDeLaTienda(dslFixtura, fixtura).categoria("ALMACEN", "Almacén", 10, true),
                oferta);
        assertThat(misCompras.listar(null, null, contextoDe(comprador)).items())
                .singleElement()
                .satisfies(c -> assertThat(c.categoriaCodigo()).contains("ALMACEN"));
    }

    @Test
    @DisplayName(
            "rls: el negocio corrige dos veces y quien compro sigue viendo lo que compro, tambien en compras de antes")
    void seVeLoQueSeCompro() throws IOException {
        String titulo = tituloDe(oferta);
        var deAntes = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        sinPieza(deAntes.compraId());
        // Como el dueño del esquema, que es quien corre aplicar.sql.
        String correccion = correccion();
        dslFixtura.transaction(t -> t.dsl().execute(correccion));
        var deAhora = comprar(UUID.randomUUID().toString(), oferta, "120.00");

        for (String nuevo : new String[] {"Segundo titulo", "Tercer titulo"}) {
            assertThat(corregir(nuevo)).isEqualTo(1);
            dslFixtura.execute(
                    """
                    UPDATE publicidad.pieza_creativa SET estado_moderacion = 'APROBADA'
                     WHERE id = (SELECT pieza_creativa_id FROM publicidad.publicacion_comercial WHERE id = ?)
                    """,
                    oferta);
            dslFixtura.execute("UPDATE publicidad.publicacion_comercial SET estado = 'PUBLICADA' WHERE id = ?", oferta);
        }
        var corregida = comprar(UUID.randomUUID().toString(), oferta, "120.00");

        assertThat(tituloDe(oferta)).isEqualTo("Tercer titulo");
        assertThat(misCompras.listar(null, null, contextoDe(comprador)).items())
                .extracting(
                        c -> c.compraId(), c -> c.titulo(), c -> c.imagenUrl().orElseThrow())
                .containsExactlyInAnyOrder(
                        tuple(deAntes.compraId(), titulo, "https://cdn.aportaya.bo/pieza.png"),
                        tuple(deAhora.compraId(), titulo, "https://cdn.aportaya.bo/pieza.png"),
                        tuple(corregida.compraId(), "Tercer titulo", "https://cdn.aportaya.bo/otra.png"));
    }

    @Test
    @DisplayName("concurrencia: corregir el producto no espera a una compra que se esta cancelando, ni a una de antes")
    void corregirNoTomaLasCompras() {
        UUID compra = comprar(UUID.randomUUID().toString(), oferta, "120.00").compraId();
        sinPieza(compra);

        // Cancelar toma la compra y despues el producto. Si corregir tomara el producto y despues la compra, se
        // trabarian.
        transaccion.executeWithoutResult(t -> {
            dsl.execute("SELECT 1 FROM publicidad.compra_a_aliado WHERE id = ? FOR UPDATE", compra);
            assertThat(corregir("Corregido mientras se cancela")).isEqualTo(1);
        });
        assertThat(tituloDe(oferta)).isEqualTo("Corregido mientras se cancela");
    }

    private int corregir(String titulo) {
        return enElServicio.execute(t -> datosDelServicio.conContexto(contextoDe(representante), d -> {
            d.execute("SET LOCAL lock_timeout = '2s'");
            return new ProductosDelSocioRepositorio()
                    .editarContenido(d, socio, oferta, titulo, null, "https://cdn.aportaya.bo/otra.png");
        }));
    }

    /** Como quedaron las compras de antes de que se guardara la pieza. */
    private void sinPieza(UUID compraId) {
        dslFixtura.execute("UPDATE publicidad.compra_a_aliado SET pieza_creativa_id = NULL WHERE id = ?", compraId);
    }

    /** La que corre {@code aplicar.sql}. */
    private static String correccion() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(p.resolve("sql/15_infra"))) {
            p = p.getParent();
        }
        return Files.readString(p.resolve("sql/15_infra/correccion_126_pieza_de_la_compra.sql"));
    }

    private String tituloDe(UUID publicacionId) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT c.titulo FROM publicidad.publicacion_comercial p
                          JOIN publicidad.pieza_creativa c ON c.id = p.pieza_creativa_id WHERE p.id = ?
                        """,
                        publicacionId)
                .get(0, String.class);
    }

    @Test
    @DisplayName("rls: el aliado confirma y la compra se paga; quien compro cancela la suya")
    void confirmarYCancelar() {
        var entregada = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        assertThat(confirmar(entregada, UUID.randomUUID().toString(), representante)
                        .estado())
                .isEqualTo("PAGADA");

        var otra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        assertThat(cu139.cancelar(otra.compraId(), UUID.randomUUID().toString(), contextoDe(comprador))
                        .estado())
                .isEqualTo("LIBERADA");
    }

    @Test
    @DisplayName("rechaza a otra persona, a otro negocio y a un vinculo revocado, sin cambiar la compra")
    void rechazaAjenos() {
        String clave = UUID.randomUUID().toString();
        var compra = comprar(clave, oferta, "120.00");
        UUID extrana = fixtura.usuario();
        UUID deOtroNegocio = vinculo(fixtura.socio("ACTIVO"), "ACTIVO");
        UUID revocado = vinculo(socio, "REVOCADO");

        assertThat(misCompras.listar(null, null, contextoDe(extrana)).items()).isEmpty();
        for (UUID ajeno : new UUID[] {extrana, deOtroNegocio, revocado, comprador}) {
            assertThatThrownBy(() -> confirmar(compra, UUID.randomUUID().toString(), ajeno))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
        }
        for (UUID ajeno : new UUID[] {extrana, representante}) {
            assertThatThrownBy(() ->
                            cu139.cancelar(compra.compraId(), UUID.randomUUID().toString(), contextoDe(ajeno)))
                    .isInstanceOf(CU139ComprarAAliado.CompraNoEncontrada.class);
        }
        // La clave ajena no devuelve la compra de otra persona aunque el servicio escriba como sistema.
        comprador = extrana;
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-08"));
        assertThat(estado(compra.compraId())).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName(
            "rechaza la base: la persona lee solo lo suyo y no cambia ni crea una compra o un vinculo por su cuenta")
    void laBaseSoloDejaLeerLoPropio() {
        UUID compra = comprar(UUID.randomUUID().toString(), oferta, "120.00").compraId();
        ContextoSesion quienCompro = contextoDe(comprador);

        assertThat(filas(quienCompro, "compra_a_aliado", compra)).isEqualTo(1);
        assertThat(filas(contextoDe(fixtura.usuario()), "compra_a_aliado", compra))
                .isZero();
        assertThat(filas(contextoDe(representante), "compra_a_aliado", compra)).isZero();
        assertThat(enElServicio.<Integer>execute(t -> datosDelServicio.conContexto(
                        quienCompro,
                        d -> d.execute(
                                "UPDATE publicidad.compra_a_aliado SET estado = 'PAGADA' WHERE id = ?::uuid", compra))))
                .isZero();
        assertThat(rechazo(
                        quienCompro,
                        d -> d.execute(
                                """
                                INSERT INTO publicidad.representante_socio_comercial
                                    (socio_comercial_id, usuario_id, estado, rol, registrado_por)
                                VALUES (?, ?, 'ACTIVO', 'ADMIN', ?)
                                """,
                                socio,
                                comprador,
                                comprador)))
                .contains("row-level security");
        assertThat(estado(compra)).isEqualTo("RETENIDA");
    }

    private UUID vinculo(UUID socioId, String estado) {
        UUID usuario = fixtura.usuario();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por)
                VALUES (?, ?, ?, 'ADMIN', ?)
                """,
                socioId,
                usuario,
                estado,
                usuario);
        return usuario;
    }

    private int filas(ContextoSesion quien, String tabla, UUID id) {
        return enElServicio.<Integer>execute(t -> datosDelServicio.conContexto(
                quien,
                d -> d.fetchCount(
                        DSL.table(DSL.name("publicidad", tabla)),
                        DSL.field("id", UUID.class).eq(id))));
    }

    private String rechazo(ContextoSesion quien, Function<DSLContext, Integer> cambio) {
        try {
            enElServicio.execute(t -> datosDelServicio.conContexto(quien, cambio));
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }
}
