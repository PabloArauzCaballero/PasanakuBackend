package bo.aportaya.organizador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.organizador.aplicacion.CU92EvaluarDesempeno.EntradaEvaluacion;
import bo.aportaya.organizador.aplicacion.ConsultarHabilitacion;
import bo.aportaya.organizador.aplicacion.MonedaQueNoCoincide;
import bo.aportaya.organizador.dominio.PuntajeDeDesempeno;
import bo.aportaya.organizador.infraestructura.OrganizadorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-92 · la moneda del limite de monto del nivel (EJEC-7b, B-10, regla 91.1.2), contra la base real.
 *
 * <p>El limite de monto viajaba sin moneda. Ahora la evaluacion que lo trae con su moneda la guarda en
 * {@code organizador.moneda}, la habilitacion la devuelve, y una moneda que contradice la guardada se rechaza sin
 * escribir nada. Las monedas de cada prueba son distintas de BOB a proposito: que una moneda fija en el codigo falle.
 * Datos sinteticos.
 */
class CU92MonedaTest extends BaseDeOrganizador {

    private static final BigDecimal LIMITE_NUEVO = new BigDecimal("40000.00");

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Un organizador ESTANDAR habilitado (fixtura: limite 100000.00, moneda NULL) y su sesion. */
    private record Caso(UUID organizadorId, ContextoSesion ctx) {}

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        return new Caso(fixtura.organizadorHabilitado(usuario), contextoDe(usuario));
    }

    /** Metricas muy por debajo de su meta: puntaje bajo el umbral de descenso, el nivel baja y el limite se aplica. */
    private static List<PuntajeDeDesempeno.Metrica> metricasDeDescenso() {
        return List.of(
                new PuntajeDeDesempeno.Metrica(
                        "MOROSIDAD", new BigDecimal("40.00"), new BigDecimal("5.00"), new BigDecimal("0.400"), false),
                new PuntajeDeDesempeno.Metrica(
                        "FINALIZACION",
                        new BigDecimal("10.00"),
                        new BigDecimal("90.00"),
                        new BigDecimal("0.400"),
                        true),
                new PuntajeDeDesempeno.Metrica(
                        "SATISFACCION", new BigDecimal("1.00"), new BigDecimal("4.00"), new BigDecimal("0.200"), true));
    }

    private static EntradaEvaluacion descenso(Caso c, String periodo, String moneda) {
        return new EntradaEvaluacion(
                c.organizadorId(),
                periodo,
                metricasDeDescenso(),
                new BigDecimal("40.00"),
                new BigDecimal("10.00"),
                new BigDecimal("1.00"),
                new BigDecimal("48.00"),
                3,
                1,
                1,
                LIMITE_NUEVO,
                moneda);
    }

    private String monedaGuardada(UUID organizadorId) {
        return dsl.fetchOne("SELECT moneda FROM organizador.organizador WHERE id = ?", organizadorId)
                .get("moneda", String.class);
    }

    private BigDecimal limiteGuardado(UUID organizadorId) {
        return dsl.fetchOne("SELECT limite_monto_administrado FROM organizador.organizador WHERE id = ?", organizadorId)
                .get("limite_monto_administrado", BigDecimal.class);
    }

    @Test
    @DisplayName(
            "Dado un organizador sin moneda declarada · Cuando una evaluación lo baja de nivel con el límite de monto en USD · Entonces queda guardado el límite nuevo con su moneda USD y la habilitación devuelve USD")
    void guardaElLimiteConSuMoneda() {
        Caso c = caso();

        var salida = transaccion.execute(t -> desempenoCU.evaluar(descenso(c, "2027-04", "USD"), c.ctx()));

        assertThat(salida.nivelSugerido()).isEqualTo("APRENDIZ");
        assertThat(limiteGuardado(c.organizadorId())).isEqualByComparingTo(LIMITE_NUEVO);
        assertThat(monedaGuardada(c.organizadorId())).isEqualTo("USD");
        // La habilitacion que consulta `grupos` lee la misma fila: el limite viaja con SU moneda, no con una supuesta.
        var habilitacion = transaccion.execute(
                t -> new ConsultarHabilitacion(new Datos(dsl)).ejecutar(c.organizadorId(), c.ctx()));
        assertThat(habilitacion.limiteDeMonto()).isEqualByComparingTo(LIMITE_NUEVO);
        assertThat(habilitacion.moneda()).isEqualTo("USD");
    }

    @Test
    @DisplayName(
            "Dado un organizador con su límite en USD · Cuando una evaluación trae el límite del nivel sin indicar moneda · Entonces se rechaza la moneda faltante y no se escribe nada")
    void sinMonedaConMonedaGuardadaSeRechazaSinEscribir() {
        Caso c = caso();
        fixtura.conMoneda(c.organizadorId(), "USD");

        // Un limite sin moneda no hereda la guardada (regla 91.1.2): no se sabe en que moneda vino el numero.
        assertThatThrownBy(() -> transaccion.execute(t -> desempenoCU.evaluar(descenso(c, "2027-05", null), c.ctx())))
                .isInstanceOf(MonedaQueNoCoincide.class)
                .hasMessageContaining("USD")
                .extracting(e -> ((MonedaQueNoCoincide) e).campo())
                .isEqualTo("moneda");

        // Nada escrito: ni evaluacion, ni evento, ni cambio de nivel; limite y moneda guardados quedan como estaban.
        assertThat(contar(
                        "SELECT count(*)::int FROM organizador.evaluacion_desempeno WHERE organizador_id = ?",
                        c.organizadorId()))
                .isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM organizador.evento_dominio
                         WHERE tipo = 'organizador.desempeno_evaluado' AND payload->>'organizadorId' = ?
                        """,
                        c.organizadorId().toString()))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM organizador.organizador WHERE id = ? AND nivel = 'ESTANDAR' AND version = 0",
                        c.organizadorId()))
                .isEqualTo(1);
        assertThat(limiteGuardado(c.organizadorId())).isEqualByComparingTo(new BigDecimal("100000.00"));
        assertThat(monedaGuardada(c.organizadorId())).isEqualTo("USD");
    }

    @Test
    @DisplayName(
            "Dado un organizador con su límite en USD · Cuando se escribe un límite de nivel nuevo sin moneda directo en el repositorio · Entonces la escritura no ocurre y límite y moneda guardados no cambian")
    void laEscrituraSinMonedaNoHeredaLaGuardada() {
        Caso c = caso();
        fixtura.conMoneda(c.organizadorId(), "USD");

        // La precondicion vive en la escritura, no solo en el caso de uso: un llamador que se salte la validacion
        // tampoco deja un limite nuevo debajo de una moneda que no es la suya.
        boolean escribio = transaccion.execute(t -> new OrganizadorRepositorio()
                .cambiarNivel(dsl, c.organizadorId(), "APRENDIZ", 1, LIMITE_NUEVO, null, 0));

        assertThat(escribio).isFalse();
        assertThat(contar(
                        "SELECT count(*)::int FROM organizador.organizador WHERE id = ? AND nivel = 'ESTANDAR' AND version = 0",
                        c.organizadorId()))
                .isEqualTo(1);
        assertThat(limiteGuardado(c.organizadorId())).isEqualByComparingTo(new BigDecimal("100000.00"));
        assertThat(monedaGuardada(c.organizadorId())).isEqualTo("USD");
    }

    @Test
    @DisplayName(
            "Dado un organizador con su límite en USD · Cuando una evaluación trae el límite del nivel en BOB · Entonces se rechaza la moneda y no se escribe nada")
    void otraMonedaSeRechazaSinEscribir() {
        Caso c = caso();
        fixtura.conMoneda(c.organizadorId(), "USD");

        assertThatThrownBy(() -> transaccion.execute(t -> desempenoCU.evaluar(descenso(c, "2027-06", "BOB"), c.ctx())))
                .isInstanceOf(MonedaQueNoCoincide.class)
                .hasMessageContaining("BOB")
                .hasMessageContaining("USD");

        // Nada escrito: ni evaluacion, ni metricas, ni evento, ni cambio de nivel, limite o moneda.
        assertThat(contar(
                        "SELECT count(*)::int FROM organizador.evaluacion_desempeno WHERE organizador_id = ?",
                        c.organizadorId()))
                .isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM organizador.evento_dominio
                         WHERE tipo = 'organizador.desempeno_evaluado' AND payload->>'organizadorId' = ?
                        """,
                        c.organizadorId().toString()))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM organizador.organizador WHERE id = ? AND nivel = 'ESTANDAR' AND version = 0",
                        c.organizadorId()))
                .isEqualTo(1);
        assertThat(limiteGuardado(c.organizadorId())).isEqualByComparingTo(new BigDecimal("100000.00"));
        assertThat(monedaGuardada(c.organizadorId())).isEqualTo("USD");
    }
}
