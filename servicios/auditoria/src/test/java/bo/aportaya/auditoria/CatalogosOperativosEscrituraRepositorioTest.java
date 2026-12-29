package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.ConsultarBitacora;
import bo.aportaya.auditoria.aplicacion.GestionarCatalogosOperativos;
import bo.aportaya.auditoria.dominio.CamposDeElementoCatalogo;
import bo.aportaya.auditoria.web.generado.modelo.ElementoCatalogoOperativo;
import bo.aportaya.auditoria.web.generado.modelo.EventoBitacora;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeBitacora;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** L12 · Create, edit and logical delete of operational catalog elements, persisted and audited, on real PostgreSQL. */
class CatalogosOperativosEscrituraRepositorioTest extends BaseDeAuditoria {

    private GestionarCatalogosOperativos catalogos;
    private ConsultarBitacora bitacora;
    private String prueba;
    private OffsetDateTime desde;

    @BeforeEach
    void preparar() {
        catalogos = FixturaDeCatalogosOperativos.casoDeUso(dsl);
        bitacora = FixturaDeCatalogosOperativos.bitacora(dsl);
        prueba = FixturaDeCatalogosOperativos.catalogoDePrueba(dslFixtura);
        desde = OffsetDateTime.now().minusMinutes(1);
    }

    private static CamposDeElementoCatalogo campos(String codigo, String nombre, int orden) {
        return new CamposDeElementoCatalogo(codigo, nombre, "Descripcion sintetica", orden, true);
    }

    private ElementoCatalogoOperativo crear(String codigo) {
        return transaccion
                .execute(s -> catalogos.crear(prueba, campos(codigo, "Nuevo", 3), "Alta de prueba", contexto()))
                .orElseThrow();
    }

    private List<ElementoCatalogoOperativo> vivos() {
        // A fresh instance each time: what is listed comes from the database.
        var nuevo = FixturaDeCatalogosOperativos.casoDeUso(dsl);
        return transaccion
                .execute(s -> nuevo.listarElementos(prueba, null, null, contexto()))
                .orElseThrow();
    }

    private List<EventoBitacora> eventos(String accion) {
        PaginaDeBitacora p = transaccion.execute(s -> bitacora.listar(
                "elemento_catalogo_operativo",
                accion,
                OPERADOR,
                desde,
                null,
                100,
                null,
                null,
                contexto(),
                "10.0.0.8",
                false));
        return p.getItems();
    }

    @Test
    @DisplayName("crear · persiste con id nuevo, version 0, sobrevive a un reinicio y deja CREACION sin valor anterior")
    void crearPersisteYAudita() {
        ElementoCatalogoOperativo e = crear("NUEVO_1");

        assertThat(e.getId()).hasSize(36);
        assertThat(e.getVersion()).isZero();
        assertThat(e.getActivo()).isTrue();
        assertThat(vivos())
                .extracting(ElementoCatalogoOperativo::getCodigo)
                .containsExactly("ELEM_1", "ELEM_2", "NUEVO_1");
        EventoBitacora ev = eventos("CREACION").stream()
                .filter(x -> "Alta de prueba".equals(x.getMotivo()))
                .filter(x -> "NUEVO_1".equals(((Map<?, ?>) x.getValorNuevo()).get("codigo")))
                .findFirst()
                .orElseThrow();
        assertThat(ev.getValorAnterior()).isNull();
    }

    @Test
    @DisplayName("crear · repetir el mismo codigo (reintento) es 409 AP-CU130-11 y no duplica la fila")
    void crearRepetidoNoDuplica() {
        crear("NUEVO_2");
        assertThatThrownBy(() -> crear("NUEVO_2"))
                .isInstanceOf(ConflictoDeEstado.class)
                .hasFieldOrPropertyWithValue("codigo", GestionarCatalogosOperativos.CODIGO_REPETIDO);
        assertThat(vivos()).filteredOn(x -> x.getCodigo().equals("NUEVO_2")).hasSize(1);
        assertThat(opt(() -> catalogos.crear("NO_EXISTE", campos("X1", "x", 1), "Alta de prueba", contexto())))
                .isEmpty();
    }

    @Test
    @DisplayName("editar · con la version leida cambia nombre y orden, sube la version y audita antes y despues")
    void editarConVersion() {
        ElementoCatalogoOperativo e = transaccion
                .execute(s -> catalogos.editar(
                        prueba, "a-1", campos(null, "Renombrado", 9), 0, "Correccion de nombre", contexto()))
                .orElseThrow();

        assertThat(e.getNombre()).isEqualTo("Renombrado");
        assertThat(e.getOrden()).isEqualTo(9);
        assertThat(e.getCodigo()).isEqualTo("ELEM_1");
        assertThat(e.getVersion()).isEqualTo(1);
        EventoBitacora ev = eventos("ACTUALIZACION").stream()
                .filter(x -> "Correccion de nombre".equals(x.getMotivo()))
                .findFirst()
                .orElseThrow();
        assertThat(((Map<?, ?>) ev.getValorAnterior()).get("nombre")).isEqualTo("Elemento 1");
        assertThat(((Map<?, ?>) ev.getValorNuevo()).get("nombre")).isEqualTo("Renombrado");
    }

    @Test
    @DisplayName("editar · con una version vieja es 409 AP-CU130-12 y no cambia nada")
    void editarVersionVieja() {
        transaccion.execute(
                s -> catalogos.editar(prueba, "a-1", campos(null, "Primero", 1), 0, "Primer cambio", contexto()));

        assertThatThrownBy(() -> transaccion.execute(s ->
                        catalogos.editar(prueba, "a-1", campos(null, "Segundo", 1), 0, "Cambio pisado", contexto())))
                .isInstanceOf(ConflictoDeEstado.class)
                .hasFieldOrPropertyWithValue("codigo", GestionarCatalogosOperativos.VERSION_VIEJA);
        assertThat(vivos())
                .filteredOn(x -> x.getId().equals("a-1"))
                .extracting(ElementoCatalogoOperativo::getNombre)
                .containsExactly("Primero");
        assertThat(eventos("ACTUALIZACION")).noneMatch(x -> "Cambio pisado".equals(x.getMotivo()));
    }

    @Test
    @DisplayName("baja · sale del listado y del conteo, audita ELIMINACION_LOGICA y la fila sigue en la base")
    void bajaLogica() {
        transaccion
                .execute(s -> catalogos.darDeBaja(prueba, "a-2", "Ya no se usa", contexto()))
                .orElseThrow();

        assertThat(vivos()).extracting(ElementoCatalogoOperativo::getId).containsExactly("a-1");
        assertThat(opt(() -> catalogos.consultarCatalogo(prueba, contexto()))
                        .orElseThrow()
                        .getTotalElementos())
                .isEqualTo(1);
        assertThat(eventos("ELIMINACION_LOGICA")).anyMatch(x -> "Ya no se usa".equals(x.getMotivo()));
        Number filas = dslFixtura
                .fetchOne(
                        """
                SELECT count(*) FROM auditoria.elemento_catalogo_operativo e JOIN auditoria.catalogo_operativo c
                ON c.id = e.catalogo_operativo_id WHERE c.codigo = ? AND e.dado_de_baja_en IS NOT NULL
                """,
                        prueba)
                .get(0, Number.class);
        assertThat(filas.intValue()).isEqualTo(1);
    }

    @Test
    @DisplayName("baja · lo dado de baja no se edita, no se activa, no se da de baja dos veces ni se recrea su codigo")
    void dadoDeBajaQuedaCerrado() {
        transaccion.execute(s -> catalogos.darDeBaja(prueba, "a-2", "Ya no se usa", contexto()));

        for (Runnable intento : List.<Runnable>of(
                () -> transaccion.execute(s -> catalogos.darDeBaja(prueba, "a-2", "Otra vez", contexto())),
                () -> transaccion.execute(
                        s -> catalogos.actualizarEstado(prueba, "a-2", true, "Reactivar", contexto())),
                () -> transaccion.execute(s ->
                        catalogos.editar(prueba, "a-2", campos(null, "Zombi", 1), 1, "Editar baja", contexto())))) {
            assertThatThrownBy(intento::run)
                    .isInstanceOf(ConflictoDeEstado.class)
                    .hasFieldOrPropertyWithValue("codigo", GestionarCatalogosOperativos.DADO_DE_BAJA);
        }
        assertThatThrownBy(() -> crear("ELEM_2"))
                .hasFieldOrPropertyWithValue("codigo", GestionarCatalogosOperativos.CODIGO_REPETIDO);
        assertThat(eventos("ELIMINACION_LOGICA"))
                .filteredOn(x -> "Otra vez".equals(x.getMotivo()))
                .isEmpty();
    }

    private <T> Optional<T> opt(java.util.function.Supplier<Optional<T>> consulta) {
        return transaccion.execute(s -> consulta.get());
    }
}
