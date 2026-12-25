package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.CU07EjercerDerechos.EntradaDerechos;
import bo.aportaya.auditoria.infraestructura.AnonimizacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-SEG-06 con {@code svc_auditoria}: la base frena el borrado total de quien tiene retencion legal vigente. */
class CU07RetencionLegalRolRealTest extends BaseDeAuditoria {

    private static final LocalDate EN_DIEZ_ANOS = LocalDate.now().plusYears(10);

    @Test
    @DisplayName("rechaza por R-SEG-06: con retencion a diez anos la base no admite un borrado total")
    void laBaseRechazaElBorradoTotal() {
        UUID titular = conRetencionHasta(EN_DIEZ_ANOS);

        assertThatThrownBy(() -> planificar(titular, "BORRADO_TOTAL")).hasMessageContaining("R-SEG-06");
        assertThat(procesosDe(titular)).isZero();
    }

    @Test
    @DisplayName("rls: con retencion vigente se puede seudonimizar, y con la retencion vencida borrar todo")
    void loPermitido() {
        UUID retenido = conRetencionHasta(EN_DIEZ_ANOS);
        UUID vencido = conRetencionHasta(LocalDate.now().minusDays(1));

        planificar(retenido, "SEUDONIMIZACION");
        planificar(vencido, "BORRADO_TOTAL");

        assertThat(procesosDe(retenido)).isEqualTo(1);
        assertThat(procesosDe(vencido)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza por R-SEG-06: un borrado parcial ya planificado no se convierte en total")
    void noSeEsquivaCambiandoLaEstrategia() {
        UUID titular = conRetencionHasta(EN_DIEZ_ANOS);
        planificar(titular, "SEUDONIMIZACION");

        assertThat(rechazaLaBase(
                        "UPDATE auditoria.proceso_anonimizacion SET estrategia = 'BORRADO_TOTAL' WHERE usuario_id = '%s'"
                                .formatted(titular)))
                .contains("R-SEG-06");
    }

    @Test
    @DisplayName("rechaza con AP-CU07-03: el catalogo ya no retiene pero el expediente si, y no queda nada a medias")
    void elCasoDeUsoLoTraduce() {
        UUID titular = conRetencionHasta(EN_DIEZ_ANOS);
        var entrada = new EntradaDerechos(
                titular, "SUPRESION", "Pido la supresion", LocalDate.now().minusYears(30));

        assertThatThrownBy(() -> transaccion.execute(t -> derechosCU.ejecutar(entrada, contexto())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU07-03"));
        assertThat(procesosDe(titular)).isZero();
    }

    private static UUID conRetencionHasta(LocalDate hasta) {
        UUID titular = fixtura.usuario();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.expediente_cliente
                    (usuario_id, completitud_porcentaje, documentos, retencion_hasta, estado, ultima_actualizacion)
                VALUES (?, 100, '[]'::jsonb, ?::date, 'COMPLETO', ?::date - interval '1 year')
                """,
                titular,
                hasta,
                hasta);
        return titular;
    }

    private static void planificar(UUID titular, String estrategia) {
        transaccion.execute(t -> new Datos(dsl).conContexto(contexto(), d -> new AnonimizacionRepositorio()
                .planificar(d, titular, null, estrategia, List.of(), List.of())));
    }

    private static int procesosDe(UUID titular) {
        return ((Number) dslFixtura
                        .fetchOne("SELECT count(*) FROM auditoria.proceso_anonimizacion WHERE usuario_id = ?", titular)
                        .get(0))
                .intValue();
    }
}
