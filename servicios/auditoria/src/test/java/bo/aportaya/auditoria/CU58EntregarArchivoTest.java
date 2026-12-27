package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.CU58EjecutarReporte;
import bo.aportaya.auditoria.aplicacion.CU58EntregarArchivo;
import bo.aportaya.auditoria.aplicacion.EscribirArchivo;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.infraestructura.ArchivoDeReporteRepositorio;
import bo.aportaya.auditoria.infraestructura.EjecutorDeConsulta;
import bo.aportaya.auditoria.infraestructura.ReporteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-58 · el archivo sale con lo que se ejecuto, a quien lo pidio, mientras no venza y con el permiso vigente. */
class CU58EntregarArchivoTest extends BaseDeAuditoria {

    private static final String PERMISO = "AUDITORIA_LEER";

    private CU58EntregarArchivo entregar() {
        return new CU58EntregarArchivo(
                new Datos(dsl),
                descargasCU,
                new ReporteRepositorio(),
                new ArchivoDeReporteRepositorio(),
                new EjecutorDeConsulta(1),
                tableroCU,
                new EscribirArchivo(10),
                Reloj.delSistema());
    }

    private UUID exportar(String consulta, boolean sensible) {
        UUID definicion =
                reportes.definicionDeReporte("Archivo " + UUID.randomUUID(), PERMISO, sensible, consulta, "[]");
        // Una columna declarada por cada valor de la consulta, como en las definiciones sembradas.
        String columnas = consulta.contains(" AS b") ? "[\"a\",\"b\"]" : "[\"a\"]";
        dslFixtura.execute(
                "UPDATE auditoria.definicion_reporte SET columnas = CAST(? AS jsonb) WHERE id = ?",
                columnas,
                definicion);
        var salida = transaccion.execute(t -> reportesCU.ejecutar(
                new CU58EjecutarReporte.EntradaReporte(
                        definicion,
                        Map.of(),
                        Optional.of("CSV"),
                        Optional.of("Pedido de prueba de la auditoria"),
                        Set.of(PERMISO)),
                contexto()));
        return reportes.exportacionDe(salida.ejecucionId()).get("id", UUID.class);
    }

    private CU58EntregarArchivo.Entrega entrega(UUID exportacion, Set<String> permisos) {
        return transaccion.execute(t -> entregar()
                .ejecutar(exportacion, new CU58EntregarArchivo.Quien(contexto(), permisos, Set.of(), Publico.AREAS)));
    }

    @Test
    @DisplayName(
            "Dada una ejecución exportada en CSV · Cuando se pide su archivo · Entonces trae las filas de la ejecución y la descarga se cuenta")
    void entregaLoEjecutado() {
        UUID exportacion = exportar("SELECT 'fila-uno' AS a, 12.50 AS b", false);

        var salida = entrega(exportacion, Set.of(PERMISO));

        assertThat(new String(salida.archivo(), StandardCharsets.UTF_8)).contains("fila-uno", "12,50");
        assertThat(dslFixtura
                        .fetchOne("SELECT descargas FROM auditoria.exportacion_reporte WHERE id = ?", exportacion)
                        .get(0, Integer.class))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza entregar una exportacion vencida")
    void vencidaNo() {
        UUID exportacion = exportar("SELECT 'x' AS a", false);
        reportes.vencerExportacion(exportacion);

        assertThatThrownBy(() -> entrega(exportacion, Set.of(PERMISO)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("vencio");
    }

    @Test
    @DisplayName("rechaza entregar sin el permiso de la definicion")
    void sinPermisoNo() {
        UUID exportacion = exportar("SELECT 'x' AS a", false);

        assertThatThrownBy(() -> entrega(exportacion, Set.of()))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().toString())
                .isEqualTo("AP-CU58-01");
    }

    @Test
    @DisplayName("rechaza entregar en claro un reporte sensible, que va cifrado")
    void sensibleNo() {
        UUID exportacion = exportar("SELECT 'x' AS a", true);

        assertThatThrownBy(() -> entrega(exportacion, Set.of(PERMISO)))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().toString())
                .isEqualTo("AP-CU58-08");
    }

    @Test
    @DisplayName("rechaza entregar otra cosa si los datos cambiaron desde la ejecucion")
    void cambiadoNo() {
        UUID exportacion = exportar("SELECT clock_timestamp() AS a", false);

        assertThatThrownBy(() -> entrega(exportacion, Set.of(PERMISO)))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().toString())
                .isEqualTo("AP-CU58-09");
    }
}
