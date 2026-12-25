package bo.aportaya.auditoria.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.dominio.ParametrosDeReporte.Esperado;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * L13 · How a report definition becomes bound SQL. Cases from the seeded definitions that failed
 * against a real PostgreSQL: a cast mistaken for a parameter, untyped binds and optional
 * parameters.
 */
class EjecutorDeConsultaTest {

    private static final Esperado GRUPO = new Esperado("grupo_id", "UUID", true);
    private static final Esperado GRUPO_OPCIONAL = new Esperado("grupo_id", "UUID", false);
    private static final Esperado FECHA = new Esperado("fecha", "FECHA", true);
    private static final String UN_GRUPO = "00000000-0000-4000-8000-000000000001";

    @Test
    void unCastDePostgresNoEsUnParametro() {
        var ligada = EjecutorDeConsulta.ligar(
                "SELECT 1 FROM t WHERE t.fecha_saldo::date = :fecha", List.of(FECHA), Map.of("fecha", "2026-12-01"));

        assertThat(ligada.sql()).isEqualTo("SELECT 1 FROM t WHERE t.fecha_saldo::date = CAST(? AS date)");
        assertThat(ligada.valores()).containsExactly("2026-12-01");
    }

    @Test
    void cadaValorSeLigaConElTipoDeclaradoYNuncaSeConcatena() {
        var ligada = EjecutorDeConsulta.ligar(
                "SELECT 1 FROM t WHERE t.grupo_id = :grupo_id", List.of(GRUPO), Map.of("grupo_id", "x' OR '1'='1"));

        assertThat(ligada.sql()).isEqualTo("SELECT 1 FROM t WHERE t.grupo_id = CAST(? AS uuid)");
        assertThat(ligada.sql()).doesNotContain("OR '1'='1");
        assertThat(ligada.valores()).containsExactly("x' OR '1'='1");
    }

    @Test
    void elMismoParametroDosVecesApilaDosLigaduras() {
        var ligada = EjecutorDeConsulta.ligar(
                "SELECT 1 FROM t WHERE (:grupo_id IS NULL OR t.grupo_id = :grupo_id)",
                List.of(GRUPO_OPCIONAL),
                Map.of("grupo_id", UN_GRUPO));

        assertThat(ligada.sql())
                .isEqualTo("SELECT 1 FROM t WHERE (CAST(? AS uuid) IS NULL OR t.grupo_id = CAST(? AS uuid))");
        assertThat(ligada.valores()).containsExactly(UN_GRUPO, UN_GRUPO);
    }

    @Test
    void unOpcionalAusenteOVacioLigaUnNuloTipado() {
        Map<String, String> vacio = new HashMap<>();
        vacio.put("grupo_id", " ");

        var ausente = EjecutorDeConsulta.ligar("SELECT :grupo_id", List.of(GRUPO_OPCIONAL), Map.of());
        var enBlanco = EjecutorDeConsulta.ligar("SELECT :grupo_id", List.of(GRUPO_OPCIONAL), vacio);

        assertThat(ausente.sql()).isEqualTo("SELECT CAST(? AS uuid)");
        assertThat(ausente.valores()).containsExactly((String) null);
        assertThat(enBlanco.valores()).containsExactly((String) null);
    }

    @Test
    void unObligatorioAusenteFalla() {
        assertThatThrownBy(() -> EjecutorDeConsulta.ligar("SELECT :grupo_id", List.of(GRUPO), Map.of()))
                .isInstanceOf(EjecutorDeConsulta.ParametroSinValor.class)
                .hasMessageContaining("grupo_id");
    }

    @Test
    void unMarcadorQueLaDefinicionNoDeclaraFalla() {
        assertThatThrownBy(() -> EjecutorDeConsulta.ligar("SELECT :otro", List.of(GRUPO), Map.of("otro", "1")))
                .isInstanceOf(EjecutorDeConsulta.ParametroSinValor.class);
    }

    @Test
    void losTiposCerradosSeTraducenYElDesconocidoQuedaComoTexto() {
        var esperados = List.of(
                new Esperado("a", "ENTERO", true),
                new Esperado("b", "DECIMAL", true),
                new Esperado("c", "BOOLEANO", true),
                new Esperado("d", "TEXTO", true));
        var ligada = EjecutorDeConsulta.ligar(
                "SELECT :a, :b, :c, :d", esperados, Map.of("a", "1", "b", "1.50", "c", "true", "d", "2026-11"));

        assertThat(ligada.sql())
                .isEqualTo("SELECT CAST(? AS bigint), CAST(? AS numeric), CAST(? AS boolean), CAST(? AS text)");
    }
}
