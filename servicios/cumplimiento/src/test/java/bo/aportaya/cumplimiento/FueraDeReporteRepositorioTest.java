package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU43RemitirReportes.EntradaReporte;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.FueraDeReporte;
import bo.aportaya.cumplimiento.infraestructura.FormulariosDeOperacionesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-UIF-24 · un registro que nace despues del reporte de su mes no queda afuera sin que nadie lo sepa. Base y rol reales. */
class FueraDeReporteRepositorioTest extends BaseDeCU43 {

    private List<FueraDeReporte> fuera(String rol) {
        var ctx = bo.aportaya.plataforma.dominio.ContextoSesion.de(generador.usuarioId(), rol, generador.traza());
        return transaccion
                .execute(t -> new Datos(dsl)
                        .conContexto(ctx, d -> new FormulariosDeOperacionesRepositorio().fueraDeReporte(d, 500)))
                .stream()
                .filter(f -> f.periodo().equals(periodo))
                .toList();
    }

    private UUID generar(String catalogo, String formulario) {
        return transaccion
                .execute(t -> reporteCU.generar(new EntradaReporte(periodo, catalogo, formulario), generador))
                .reporteId();
    }

    @Test
    @DisplayName("nace despues del reporte: se cuenta y se lista con su mes; el reporte generado no cambia")
    void posterior() {
        formularios(2);
        assertThat(fuera("BACKOFFICE")).as("sin reporte todavia no falta nada").isEmpty();
        UUID reporte = generar(codigo, "PCC-01");
        assertThat(fuera("BACKOFFICE")).isEmpty();

        formularios(1);
        assertThat(fuera("BACKOFFICE")).singleElement().satisfies(f -> {
            assertThat(f.formulario()).isEqualTo("PCC-01");
            assertThat(f.registradaEn()).isAfter(f.reporteGeneradoEn());
        });
        assertThat(generar(codigo, "PCC-01")).isEqualTo(reporte);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT cantidad_registros FROM cumplimiento.reporte_regulatorio WHERE id = ?", reporte)
                        .get(0, Integer.class))
                .isEqualTo(2);
        assertThat(fuera("BACKOFFICE")).as("volver a generar no lo tapa").hasSize(1);
        assertThat(fuera("PARTICIPANTE")).isEmpty();
    }

    @Test
    @DisplayName(
            "limite: un mes informado en cero tambien; el reporte de otro formulario no cuenta; al entrar en otro, se resuelve")
    void enCero() {
        generar(codigo, "PCC-01");
        formularios(1);
        UUID suyo = fuera("BACKOFFICE").getFirst().registroId();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.registro_en_reporte (reporte_regulatorio_id, registro_operacion_id, incluido_en)
                SELECT id, ?, now() FROM cumplimiento.reporte_regulatorio WHERE periodo = ? LIMIT 1
                """,
                suyo,
                periodo);
        assertThat(fuera("BACKOFFICE")).isEmpty();
    }

    @Test
    @DisplayName("limite: el reporte de otro formulario del mismo mes no hace faltar nada")
    void otroFormulario() {
        generar(codigo, "ROG-01");
        formularios(1);
        assertThat(fuera("BACKOFFICE")).isEmpty();
    }

    @Test
    @DisplayName("un reporte de antes de este control: lo anterior a el se da por incluido, lo posterior no")
    void deAntes() {
        uif.catalogoDeReporte("PCC-01", "UIF", 15);
        formularios(1);
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.reporte_regulatorio
                    (catalogo_reporte_id, periodo, fecha_corte, estado, cantidad_registros, reporte_en_cero, monto_total,
                     fecha_limite, generado_en)
                SELECT id, ?, current_date, 'GENERADO', 1, false, 1500, current_date, now()
                  FROM cumplimiento.catalogo_reporte_regulatorio WHERE codigo = 'PCC-01'
                """,
                periodo);
        assertThat(fuera("BACKOFFICE")).isEmpty();
        formularios(1);
        assertThat(fuera("BACKOFFICE")).hasSize(1);
    }
}
