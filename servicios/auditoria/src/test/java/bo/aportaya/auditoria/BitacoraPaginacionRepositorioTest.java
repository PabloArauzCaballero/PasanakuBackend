package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.ConsultarBitacora;
import bo.aportaya.auditoria.aplicacion.GestionarCatalogosOperativos;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.web.generado.modelo.EventoBitacora;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeBitacora;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Bitacora pagination (moved unchanged from {@code CatalogosOperativosRepositorioTest} in L12; it now produces its
 * events on a synthetic catalog instead of the in-memory one, which no longer exists).
 */
class BitacoraPaginacionRepositorioTest extends BaseDeAuditoria {

    private final BitacoraRepositorio bitacoraRepo = new BitacoraRepositorio();
    private GestionarCatalogosOperativos catalogos;
    private ConsultarBitacora bitacora;
    private String prueba;

    @BeforeEach
    void preparar() {
        catalogos = FixturaDeCatalogosOperativos.casoDeUso(dsl);
        bitacora = FixturaDeCatalogosOperativos.bitacora(dsl);
        prueba = FixturaDeCatalogosOperativos.catalogoDePrueba(dslFixtura);
    }

    @Test
    @DisplayName("bitacora · el limite se acota a 1..100 y la pagina llena trae el cursor de la siguiente")
    void paginaConCursor() {
        OffsetDateTime desde = OffsetDateTime.now().minusMinutes(1);
        transaccion.execute(s -> catalogos.actualizarEstado(prueba, "a-1", false, "uno", contexto()));
        transaccion.execute(s -> catalogos.actualizarEstado(prueba, "a-1", true, "dos", contexto()));
        // Un cambio de configuracion no tiene «antes»: la bitacora lo devuelve sin valor anterior.
        transaccion.execute(s -> {
            bitacoraRepo.registrarCambioDeConfiguracion(
                    dsl,
                    "configuracion",
                    UUID.randomUUID(),
                    OPERADOR,
                    "AUDITOR",
                    UUID.randomUUID(),
                    null,
                    "{\"clave\":\"valor\"}",
                    OffsetDateTime.now());
            return null;
        });

        PaginaDeBitacora una = transaccion.execute(
                s -> bitacora.listar(null, null, OPERADOR, desde, null, 0, null, null, contexto(), "10.0.0.8", false));
        assertThat(una.getItems()).hasSize(1);
        assertThat(una.getProximoAntesDe()).isNotNull();
        assertThat(una.getProximoAntesDeId()).isNotNull();

        PaginaDeBitacora siguiente = transaccion.execute(s -> bitacora.listar(
                null,
                null,
                OPERADOR,
                desde,
                OffsetDateTime.now().plusMinutes(1),
                500,
                una.getProximoAntesDe(),
                una.getProximoAntesDeId(),
                contexto(),
                "10.0.0.8",
                false));
        assertThat(siguiente.getItems())
                .extracting(EventoBitacora::getId)
                .doesNotContain(una.getItems().get(0).getId());
        assertThat(siguiente.getProximoAntesDe()).isNull();

        PaginaDeBitacora config = transaccion.execute(s -> bitacora.listar(
                "configuracion",
                "CAMBIO_CONFIGURACION",
                OPERADOR,
                desde,
                null,
                null,
                null,
                null,
                contexto(),
                "10.0.0.8",
                false));
        assertThat(config.getItems()).isNotEmpty();
        assertThat(config.getItems().get(0).getValorAnterior()).isNull();
    }
}
