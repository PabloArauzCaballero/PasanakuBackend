package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Cursor;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Situacion;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Tipo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-UIF-24 · que vence y cuando. */
class PlazosDeCumplimientoRepositorioTest extends EscenarioDePlazos {

    @Test
    @DisplayName("limite: el dia del plazo termina a la medianoche de Bolivia, no a la de Greenwich")
    void diaDeBolivia() {
        casos.revision("2030-06-15", 6);
        assertThat(de(Tipo.REVISION_CONOCIMIENTO, Instant.parse("2030-06-16T03:59:59Z")))
                .extracting(PlazoDeCumplimiento::situacion)
                .containsExactly(Situacion.POR_VENCER);
        assertThat(de(Tipo.REVISION_CONOCIMIENTO, Instant.parse("2030-06-16T04:00:00Z")))
                .extracting(PlazoDeCumplimiento::situacion, p -> p.venceEl().orElseThrow())
                .containsExactly(tuple(Situacion.VENCIDO, LocalDate.of(2030, 6, 15)));
    }

    @Test
    @DisplayName("una revision ya hecha corre la fecha, aunque la calificacion siga siendo la misma")
    void revisionHecha() {
        UUID persona = casos.revision("2030-06-10", 6);
        assertThat(de(Tipo.REVISION_CONOCIMIENTO, HOY)).hasSize(1);
        casos.revisada(persona, "2030-06-12");
        assertThat(de(Tipo.REVISION_CONOCIMIENTO, HOY)).isEmpty();
        assertThat(de(Tipo.REVISION_CONOCIMIENTO, Instant.parse("2030-12-13T16:00:00Z")))
                .extracting(PlazoDeCumplimiento::situacion)
                .containsExactly(Situacion.VENCIDO);
    }

    @Test
    @DisplayName("un reporte que nadie genero aparece solo, desde que rige el control; el de antes no se reclama")
    void reporteQueNadieGenero() {
        UUID mensual = casos.reporteObligatorio("MENSUAL", 10);
        casos.reporteObligatorio("TRIMESTRAL", 20);
        // Rige desde el 15 de junio. El 6 de julio: junio cerro, el mensual vence el 10 y el trimestral el 20.
        assertThat(de(Tipo.REPORTE, Instant.parse("2030-07-06T16:00:00Z")))
                .extracting(PlazoDeCumplimiento::situacion, p -> p.venceEl().orElseThrow())
                .containsExactly(tuple(Situacion.POR_VENCER, LocalDate.of(2030, 7, 10)));
        assertThat(de(Tipo.REPORTE, Instant.parse("2030-08-06T16:00:00Z")))
                .extracting(PlazoDeCumplimiento::situacion, p -> p.venceEl().orElseThrow())
                .containsExactly(
                        tuple(Situacion.VENCIDO, LocalDate.of(2030, 7, 10)),
                        tuple(Situacion.VENCIDO, LocalDate.of(2030, 7, 20)),
                        tuple(Situacion.POR_VENCER, LocalDate.of(2030, 8, 10)));

        // Generado y sin enviar es el mismo pendiente, no otro. Enviado, sale.
        UUID reporte = casos.generado(mensual, "2030-06", "2030-06-30", "2030-07-10");
        assertThat(de(Tipo.REPORTE, Instant.parse("2030-07-12T16:00:00Z")))
                .extracting(PlazoDeCumplimiento::referenciaId)
                .containsOnlyOnce(reporte);
        casos.enviado(reporte);
        assertThat(de(Tipo.REPORTE, Instant.parse("2030-07-12T16:00:00Z")))
                .extracting(p -> p.venceEl().orElseThrow())
                .doesNotContain(LocalDate.of(2030, 7, 10));
    }

    @Test
    @DisplayName("un reporte obligatorio con una periodicidad que no se sabe contar aparece sin plazo, no desaparece")
    void otraPeriodicidad() {
        UUID semanal = casos.reporteObligatorio("SEMANAL", 3);
        assertThat(de(Tipo.REPORTE, HOY))
                .extracting(PlazoDeCumplimiento::referenciaId, PlazoDeCumplimiento::situacion)
                .containsExactly(tuple(semanal, Situacion.SIN_PLAZO));
    }

    @Test
    @DisplayName("una alerta sin analista y sin plazo definido se muestra sin fecha, y no la cuenta ninguna alarma")
    void sinPlazo() {
        numeros(Optional.empty());
        casos.alerta("2030-06-01T12:00:00Z");
        assertThat(de(Tipo.ALERTA_SIN_ANALISTA, HOY))
                .extracting(PlazoDeCumplimiento::situacion, PlazoDeCumplimiento::venceEn)
                .containsExactly(tuple(Situacion.SIN_PLAZO, Optional.empty()));
        assertThat(alarma("VENCIDO")).isZero();
    }

    @Test
    @DisplayName("de a paginas, sin repetir ni saltear, lo mas vencido primero y lo sin plazo al final")
    void paginas() {
        numeros(Optional.empty());
        casos.unoDeCada("2030-06-14");
        casos.alerta("2030-06-01T12:00:00Z");
        casos.revision("2030-06-13", 6);
        var vistos = new ArrayList<PlazoDeCumplimiento>();
        Optional<Cursor> desde = Optional.empty();
        do {
            var p = pagina(HOY, desde, 2);
            vistos.addAll(p.items());
            desde = p.proximo();
        } while (desde.isPresent());
        assertThat(vistos).hasSize(8).doesNotHaveDuplicates();
        assertThat(vistos.getFirst().venceEl()).contains(LocalDate.of(2030, 6, 13));
        assertThat(vistos.subList(6, 8)).allMatch(p -> p.situacion() == Situacion.SIN_PLAZO);
    }

    @Test
    @DisplayName("vencer no cambia nada solo: ni una fila, ni un aviso que pida limitar una cuenta")
    void nadaCambiaSolo() {
        casos.unoDeCada("2030-06-01");
        String antes = casos.foto();
        assertThat(pagina(HOY, Optional.empty(), 100).totales()).containsEntry(Situacion.VENCIDO, 6);
        assertThat(casos.foto()).isEqualTo(antes);
    }

    @Test
    @DisplayName("la alarma cuenta por tipo, sin los oficios, y ningun servicio puede llamarla")
    void soloCuenta() {
        // La alarma usa la hora de la base: los casos vencen en el pasado.
        casos.unoDeCada("2020-06-01");
        assertThat(alarma("VENCIDO")).isEqualTo(5);
        assertThat(alarma("POR_VENCER")).isZero();
        assertThat(
                        contar(
                                """
                        SELECT count(*)::int FROM pg_roles
                         WHERE rolname LIKE 'svc\\_%'
                           AND has_function_privilege(oid, 'aportes.fn_ops_plazos_de_cumplimiento()', 'EXECUTE')
                        """))
                .isZero();
    }
}
