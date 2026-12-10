package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.CU58EjecutarReporte;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-58 · recurso AJENO (BOLA) contra la base real: la exportación es de quien pidió el reporte. Otro auditor con el
 * mismo permiso que conoce el identificador recibe exactamente la respuesta de una exportación que no existe
 * (AP-CU58-05) y el contador de descargas no se mueve. Datos SINTETICOS.
 */
class CU58DescargaAjenaTest extends BaseDeAuditoria {

    private static final String PERMISO = "REPORTE_HISTORICO_PAGOS";

    @Test
    @DisplayName("un auditor ajeno no descarga la exportación de otro: AP-CU58-05 y no se cuenta la descarga")
    void descargaAjenaRechazada() {
        UUID definicion = reportes.definicionDeReporte(
                "ajena " + UUID.randomUUID(), PERMISO, false, "SELECT 1 AS columna", "[]");
        var salida = transaccion.execute(estado -> reportesCU.ejecutar(
                new CU58EjecutarReporte.EntradaReporte(
                        definicion, Map.of(), Optional.of("CSV"), Optional.empty(), Set.of(PERMISO)),
                contexto()));
        UUID exportacion = reportes.exportacionDe(salida.ejecucionId()).get("id", UUID.class);
        long antes = descargasDe(exportacion);

        UUID otroAuditor = fixtura.usuarioConId(UUID.randomUUID());
        ContextoSesion ajeno = ContextoSesion.de(otroAuditor, "AUDITOR", new Traza(UUID.randomUUID().toString()));

        assertThatThrownBy(() -> transaccion.execute(estado -> {
                    descargasCU.ejecutar(exportacion, ajeno);
                    return null;
                }))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().toString())
                .isEqualTo("AP-CU58-05");

        assertThat(descargasDe(exportacion)).isEqualTo(antes);
    }

    private long descargasDe(UUID exportacion) {
        return ((Number) dslFixtura
                        .fetchOne("SELECT descargas FROM auditoria.exportacion_reporte WHERE id = ?", exportacion)
                        .get(0))
                .longValue();
    }
}
