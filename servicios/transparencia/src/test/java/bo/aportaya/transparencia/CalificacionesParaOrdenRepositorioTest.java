package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.transparencia.aplicacion.ConsultarCalificacionesParaOrden;
import bo.aportaya.transparencia.infraestructura.ReputacionRepositorio;
import jakarta.validation.ConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-137 · ADR-059 · La calificacion de otras personas para ordenar el cobro, como la pide grupos, contra PostgreSQL
 * real con el rol de produccion ({@code svc_transparencia}) y la sesion de servicio {@code SERVICIO_GRUPOS}. Correcto
 * (puntaje con sus componentes), limite (sin historial, repetidos, 60) e invalido (ninguna, mas de 60). Datos
 * sinteticos.
 */
class CalificacionesParaOrdenRepositorioTest extends BaseDeEtapas {

    private ConsultarCalificacionesParaOrden calificaciones;

    @BeforeEach
    void preparar() {
        fixtura.catalogoDeReputacion();
        calificaciones =
                new ConsultarCalificacionesParaOrden(new Datos(dsl), new ReputacionRepositorio(), MAXIMO_DE_PERSONAS);
    }

    private List<ConsultarCalificacionesParaOrden.Calificacion> comoServicio(List<UUID> usuarios) {
        return transaccion.execute(s -> {
            dsl.execute("SET LOCAL ROLE svc_transparencia");
            return calificaciones.ejecutar(
                    usuarios,
                    ContextoSesion.de(
                            UUID.randomUUID(),
                            "SERVICIO_GRUPOS",
                            new Traza(UUID.randomUUID().toString())));
        });
    }

    @Test
    @DisplayName("correcto · el puntaje vigente de otra persona con sus componentes, leido con el rol real")
    void conHistorial() {
        UUID ana = fixtura.usuario();
        puntaje(ana, "420.00", fixtura.modeloVigente(), "v1");

        var r = comoServicio(List.of(ana)).get(0);

        assertThat(r.usuarioId()).isEqualTo(ana);
        assertThat(r.tieneHistorial()).isTrue();
        assertThat(r.puntaje()).isEqualByComparingTo("420.00");
        assertThat(r.modeloVersion()).isNotBlank();
        assertThat(r.calculadoEn()).isNotNull();
        assertThat(r.factores()).isNotEmpty();
        // R-REP-03: el puntaje cuadra con sus componentes; los factores que se entregan son los del puntaje.
        assertThat(r.factores().stream()
                        .map(ConsultarCalificacionesParaOrden.Factor::contribucion)
                        .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add))
                .isEqualByComparingTo("420.00");
    }

    @Test
    @DisplayName("correcto · tras un recalculo (CU-71 cierra la vigencia, no borra) se entrega el puntaje vigente con "
            + "SUS componentes, y el anterior queda como historia")
    void trasRecalculoElVigenteConSusComponentes() {
        UUID ana = fixtura.usuario();
        UUID modelo = fixtura.modeloVigente();
        puntaje(ana, "300.00", modelo, "v1");
        // El cierre con el reloj de la base, como CU-71: posterior al vigente_desde del puntaje y anterior al
        // siguiente.
        int cerrados = transaccionDelDueno.execute(s -> new ReputacionRepositorio()
                .cerrarVigencia(
                        dslFixtura,
                        ana,
                        dslFixtura.fetchOne("SELECT clock_timestamp()").get(0, java.time.OffsetDateTime.class)));
        puntaje(ana, "640.00", modelo, "v1");

        var r = comoServicio(List.of(ana)).get(0);

        assertThat(cerrados).isEqualTo(1);
        assertThat(r.puntaje()).isEqualByComparingTo("640.00");
        assertThat(r.factores().stream()
                        .map(ConsultarCalificacionesParaOrden.Factor::contribucion)
                        .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add))
                .isEqualByComparingTo("640.00");
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE usuario_id = ?", ana)
                        .get(0, Integer.class))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("limite · sin historial no es cero; repetidos una vez y en el orden pedido; 60 personas")
    void limites() {
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        puntaje(beto, "610.00", fixtura.modeloVigente(), "v1");

        var r = comoServicio(List.of(ana, beto, ana));

        assertThat(r)
                .extracting(ConsultarCalificacionesParaOrden.Calificacion::usuarioId)
                .containsExactly(ana, beto);
        assertThat(r.get(0).tieneHistorial()).isFalse();
        assertThat(r.get(0).puntaje()).isNull();
        assertThat(r.get(0).factores()).isEmpty();
        List<UUID> sesenta = new ArrayList<>();
        for (int i = 0; i < MAXIMO_DE_PERSONAS; i++) sesenta.add(UUID.randomUUID());
        assertThat(comoServicio(sesenta)).hasSize(MAXIMO_DE_PERSONAS);
    }

    @Test
    @DisplayName("invalido · ninguna persona o mas de 60 se rechaza (400), sin leer nada")
    void invalidos() {
        List<UUID> demasiadas = new ArrayList<>();
        for (int i = 0; i <= MAXIMO_DE_PERSONAS; i++) demasiadas.add(UUID.randomUUID());
        assertThatThrownBy(() -> comoServicio(List.of())).isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> comoServicio(demasiadas)).isInstanceOf(ConstraintViolationException.class);
    }
}
