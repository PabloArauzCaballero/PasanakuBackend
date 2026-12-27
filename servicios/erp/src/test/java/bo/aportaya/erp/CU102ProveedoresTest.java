package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU102AltaDeTercero.EntradaTercero;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp.Filtro;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp.Pagina;
import bo.aportaya.erp.aplicacion.FilasDeErp.Proveedor;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-102 · la lista de proveedores, con el rol real del servicio. Cada prueba busca por una marca que solo ella usa. */
class CU102ProveedoresTest extends BaseDeErp {

    private final String marca = UUID.randomUUID().toString().substring(0, 8);
    private ContextoSesion compras;

    @BeforeEach
    void escenario() {
        compras = contextoDe(fixtura.usuario());
    }

    private UUID alta(String tipo, String razonSocial, String documento) {
        var entrada = new EntradaTercero(tipo, razonSocial, documento, null, null);
        return transaccion.execute(t -> terceroCU.darDeAlta(entrada, compras).id());
    }

    private String enLaBase(String documento) {
        return rechazaLaBase(
                """
                INSERT INTO erp.tercero_comercial (tipo, razon_social, numero_documento, estado, creado_por)
                VALUES ('PROVEEDOR', 'Sin documento', ?, 'ACTIVO', ?)
                """,
                documento,
                compras.usuarioId());
    }

    private Pagina<Proveedor, OffsetDateTime> buscar(String texto, Pagina<Proveedor, OffsetDateTime> anterior) {
        var filtro = new Filtro<>(
                List.<String>of(),
                anterior == null ? Optional.<OffsetDateTime>empty() : anterior.proximoAntesDe(),
                anterior == null ? Optional.<UUID>empty() : anterior.proximoAntesDeId(),
                2);
        return transaccion.execute(t -> listadosCU.proveedores(Optional.of(texto), filtro, compras));
    }

    @Test
    @DisplayName("Dados dos proveedores, un cliente y un nombre con acentos · Cuando Compras busca sin acentos ni"
            + " mayusculas · Entonces encuentra solo al proveedor, con el final de su documento y nada mas de el")
    void encuentraSinAcentos() {
        UUID buscado = alta("PROVEEDOR", "Imprenta Ñandú " + marca, "77" + marca + "123");
        alta("PROVEEDOR", "Papelera " + marca, "78" + marca + "456");
        alta("CLIENTE", "Imprenta Ñandú cliente " + marca, "79" + marca + "789");

        var pagina = buscar("IMPRENTA nandu", null);

        assertThat(pagina.items())
                .filteredOn(p -> p.razonSocial().contains(marca))
                .hasSize(1);
        var fila = pagina.items().get(0);
        assertThat(fila.terceroId()).isEqualTo(buscado);
        assertThat(fila.documentoFinal()).contains("123");
        assertThat(fila.estado()).isEqualTo("ACTIVO");
        assertThat(fila.sinAutor()).isFalse();
    }

    @Test
    @DisplayName(
            "reintento de pagina: los proveedores van de a dos, sin repetir ni saltear, y" + " AMBOS tambien cuenta")
    void paginado() {
        UUID uno = alta("PROVEEDOR", marca + " uno", "1" + marca);
        UUID dos = alta("AMBOS", marca + " dos", "2" + marca);
        UUID tres = alta("PROVEEDOR", marca + " tres", "3" + marca);

        var primera = buscar(marca, null);
        var segunda = buscar(marca, primera);

        assertThat(primera.items()).extracting(Proveedor::terceroId).containsExactly(tres, dos);
        assertThat(segunda.items()).extracting(Proveedor::terceroId).containsExactly(uno);
        assertThat(segunda.proximoAntesDe()).isEmpty();
    }

    @Test
    @DisplayName("rechaza tomar un comodin de la busqueda como comodin, y no muestra un documento corto")
    void comodines() {
        alta("PROVEEDOR", "Cien_" + marca, "12" + marca.substring(0, 3));
        alta("PROVEEDOR", "CienX" + marca, "4" + marca);

        var pagina = buscar("cien_" + marca, null);

        assertThat(pagina.items()).extracting(Proveedor::razonSocial).containsExactly("Cien_" + marca);
        assertThat(pagina.items().get(0).documentoFinal()).isEmpty();
        assertThat(buscar("%" + marca, null).items()).isEmpty();
        assertThat(buscar("\\" + marca, null).items()).isEmpty();
    }

    @Test
    @DisplayName("rechaza por R-CTB-04 un documento sin letras ni numeros, en el servicio y en la base: AP-CU102-09")
    void documentoVacio() {
        for (String documento : List.of("---", "...", "000", "0-0")) {
            assertThatThrownBy(() -> alta("PROVEEDOR", "Sin documento " + marca, documento))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(e ->
                            assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU102-09"));
            assertThat(enLaBase(documento)).contains("lleva letras o números");
        }
        assertThat(alta("PROVEEDOR", "Con documento " + marca, "0-" + marca)).isNotNull();
    }

    @Test
    @DisplayName("rechaza un estado desconocido o el cursor a medias: AP-CU102-04")
    void rechazaFiltro() {
        for (var filtro : List.of(
                new Filtro<OffsetDateTime>(List.of("BORRADOR"), Optional.empty(), Optional.empty(), 2),
                new Filtro<OffsetDateTime>(List.of(), Optional.empty(), Optional.of(UUID.randomUUID()), 2))) {
            assertThatThrownBy(
                            () -> transaccion.execute(t -> listadosCU.proveedores(Optional.empty(), filtro, compras)))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(e ->
                            assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU102-04"));
        }
    }
}
