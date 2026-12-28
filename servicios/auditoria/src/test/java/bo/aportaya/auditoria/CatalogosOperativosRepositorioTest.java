package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.ConsultarBitacora;
import bo.aportaya.auditoria.aplicacion.GestionarCatalogosOperativos;
import bo.aportaya.auditoria.web.generado.modelo.CatalogoOperativoResumen;
import bo.aportaya.auditoria.web.generado.modelo.ElementoCatalogoOperativo;
import bo.aportaya.auditoria.web.generado.modelo.EventoBitacora;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeBitacora;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H5.S2 / L12 · Catalogos operativos read from {@code auditoria.catalogo_operativo} (seeded by the real generated seed)
 * and the activation toggle persisted with its audit trail, against real PostgreSQL.
 */
class CatalogosOperativosRepositorioTest extends BaseDeAuditoria {

    private static final String SEMBRADO = "HECHOS_GENERADORES";

    private GestionarCatalogosOperativos catalogos;
    private ConsultarBitacora bitacora;
    private String prueba;

    @BeforeEach
    void preparar() {
        FixturaDeCatalogosOperativos.sembrar(dslFixtura);
        catalogos = FixturaDeCatalogosOperativos.casoDeUso(dsl);
        bitacora = FixturaDeCatalogosOperativos.bitacora(dsl);
        prueba = FixturaDeCatalogosOperativos.catalogoDePrueba(dslFixtura);
    }

    private List<ElementoCatalogoOperativo> elementos(String codigo, Boolean activo, String termino) {
        return transaccion
                .execute(s -> catalogos.listarElementos(codigo, activo, termino, contexto()))
                .orElseThrow();
    }

    @Test
    @DisplayName("semilla · los 8 catalogos sembrados se leen de la base con sus totales y su ficha")
    void listaYDetalleDesdeLaSemilla() {
        List<CatalogoOperativoResumen> lista = transaccion.execute(s -> catalogos.listarCatalogos(contexto()));

        assertThat(lista)
                .extracting(CatalogoOperativoResumen::getCodigo)
                .contains(
                        "HECHOS_GENERADORES",
                        "REPORTES_REGULATORIOS",
                        "UMBRALES_UIF",
                        "LIMITES_OPERATIVOS",
                        "CALENDARIO_HABIL",
                        "PROVEEDORES_EXTERNOS",
                        "EVENTOS_NOTIFICABLES",
                        "PLAN_CUENTAS");
        CatalogoOperativoResumen hechos = lista.stream()
                .filter(c -> c.getCodigo().equals(SEMBRADO))
                .findFirst()
                .orElseThrow();
        assertThat(hechos.getTotalElementos()).isEqualTo(4);
        assertThat(hechos.getEstado()).isEqualTo(CatalogoOperativoResumen.EstadoEnum.VIGENTE);

        var detalle = transaccion
                .execute(s -> catalogos.consultarCatalogo(SEMBRADO, contexto()))
                .orElseThrow();
        assertThat(detalle.getTablaFisica()).isEqualTo("tarifas.catalogo_hecho_generador");
        assertThat(opt(() -> catalogos.consultarCatalogo("NO_EXISTE", contexto())))
                .isEmpty();
    }

    @Test
    @DisplayName("semilla · los elementos sembrados conservan su id estable, orden y atributos")
    void elementosSembrados() {
        List<ElementoCatalogoOperativo> hechos = elementos(SEMBRADO, null, null);
        assertThat(hechos).extracting(ElementoCatalogoOperativo::getId).containsExactly("hg-1", "hg-2", "hg-3", "hg-4");
        assertThat(((Map<?, ?>) hechos.get(0).getAtributos()).get("modulo")).isEqualTo("11");
        assertThat(hechos.get(0).getActualizadoPor()).isEqualTo("SISTEMA");
    }

    @Test
    @DisplayName("semilla · correrla de nuevo no inserta nada (idempotente)")
    void semillaIdempotente() {
        Number antes = dslFixtura
                .fetchOne("SELECT count(*) FROM auditoria.elemento_catalogo_operativo")
                .get(0, Number.class);
        FixturaDeCatalogosOperativos.sembrar(dslFixtura);
        Number despues = dslFixtura
                .fetchOne("SELECT count(*) FROM auditoria.elemento_catalogo_operativo")
                .get(0, Number.class);
        assertThat(despues.longValue()).isEqualTo(antes.longValue());
    }

    @Test
    @DisplayName("filtros · por estado y por termino en codigo, nombre o descripcion, sin distinguir mayusculas")
    void filtrosDeElementos() {
        assertThat(elementos(prueba, null, "elem_2"))
                .extracting(ElementoCatalogoOperativo::getId)
                .containsExactly("a-2");
        assertThat(elementos(prueba, null, "  ")).hasSize(2);
        assertThat(elementos(prueba, null, "zzz-no-aparece")).isEmpty();
        assertThat(elementos(prueba, false, null)).isEmpty();
        assertThat(opt(() -> catalogos.listarElementos("NO_EXISTE", null, null, contexto())))
                .isEmpty();
    }

    @Test
    @DisplayName(
            "estado · desactivar persiste (otra instancia lo ve), sube la version y deja antes y despues en bitacora")
    void desactivarPersisteYDejaRastro() {
        OffsetDateTime desde = OffsetDateTime.now().minusMinutes(1);

        ElementoCatalogoOperativo e = transaccion
                .execute(s -> catalogos.actualizarEstado(prueba, "a-2", false, "Fuera de uso", contexto()))
                .orElseThrow();
        assertThat(e.getActivo()).isFalse();
        assertThat(e.getVersion()).isEqualTo(1);
        assertThat(e.getActualizadoPor()).isEqualTo(OPERADOR.toString());

        // A new instance (fresh process): the change comes from the database, not from memory.
        catalogos = FixturaDeCatalogosOperativos.casoDeUso(dsl);
        assertThat(elementos(prueba, false, null))
                .extracting(ElementoCatalogoOperativo::getId)
                .containsExactly("a-2");
        assertThat(opt(() -> catalogos.consultarCatalogo(prueba, contexto()))
                        .orElseThrow()
                        .getElementosActivos())
                .isEqualTo(1);

        EventoBitacora evento = evento(desde, "CAMBIO_ESTADO", "Fuera de uso");
        assertThat(evento.getActorRol()).isEqualTo("AUDITOR");
        assertThat(((Map<?, ?>) evento.getValorAnterior()).get("activo")).isEqualTo(true);
        assertThat(((Map<?, ?>) evento.getValorNuevo()).get("activo")).isEqualTo(false);
    }

    @Test
    @DisplayName("rechaza · catalogo o elemento inexistente no cambia nada")
    void inexistenteNoCambiaNada() {
        assertThat(opt(() -> catalogos.actualizarEstado("NO_EXISTE", "a-1", false, "xxxxx", contexto())))
                .isEmpty();
        assertThat(opt(() -> catalogos.actualizarEstado(prueba, "a-99", false, "xxxxx", contexto())))
                .isEmpty();
        assertThat(elementos(prueba, true, null)).hasSize(2);
    }

    /** The only audit row of {@code accion} with {@code motivo} written by the test operator since {@code desde}. */
    EventoBitacora evento(OffsetDateTime desde, String accion, String motivo) {
        PaginaDeBitacora pagina = transaccion.execute(s -> bitacora.listar(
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
        Optional<EventoBitacora> e = pagina.getItems().stream()
                .filter(x -> motivo.equals(x.getMotivo()))
                .findFirst();
        return e.orElseThrow();
    }

    private <T> Optional<T> opt(java.util.function.Supplier<Optional<T>> consulta) {
        return transaccion.execute(s -> consulta.get());
    }
}
