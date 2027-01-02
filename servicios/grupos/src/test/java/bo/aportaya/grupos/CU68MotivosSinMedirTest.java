package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.CU68Postular.EntradaPostulacion;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-68 · sin medicion no se anota afinidad: ni zona, ni monto, ni grupos compartidos. El puntaje no cambia. */
class CU68MotivosSinMedirTest extends BaseDeCU68 {

    private static final BigDecimal NEUTRO = new BigDecimal("0.50");

    private EntradaPostulacion entrada(UUID grupo, BigDecimal historial, boolean sinHistorial, boolean sinMedir) {
        return new EntradaPostulacion(
                grupo,
                (short) 1,
                "quiero entrar",
                false,
                BigDecimal.ZERO,
                true,
                sinHistorial ? 0 : 90,
                0,
                NEUTRO,
                NEUTRO,
                NEUTRO,
                historial,
                sinHistorial,
                false,
                false,
                false,
                sinMedir);
    }

    private bo.aportaya.grupos.aplicacion.CU68Postular.SalidaPostulacion postular(
            BigDecimal historial, boolean sinHistorial, boolean sinMedir) {
        UUID grupo = grupoConCupoLibre();
        dslFixtura.execute("UPDATE grupos.grupo SET estado='ABIERTO_A_INSCRIPCION' WHERE id=?", grupo);
        return transaccion.execute(
                e -> postularCU.postular(entrada(grupo, historial, sinHistorial, sinMedir), contexto()));
    }

    @Test
    @DisplayName(
            "Dado una persona sin historial que pide entrar · Cuando el motor explica la recomendación · Entonces persona sin historial: solo se anota que faltan datos")
    void sinHistorial() {
        criterioVigente();

        var salida = postular(NEUTRO, true, true);

        assertThat(salida.motivos()).singleElement().asString().startsWith("SIN_DATOS_REPUTACION");
    }

    @Test
    @DisplayName(
            "Dado una afinidad que nadie midió · Cuando el motor explica la recomendación · Entonces persona con historial de reputacion: no se le inventa que compartio grupo, y el puntaje no cambia")
    void conHistorial() {
        criterioVigente();

        var antes = postular(BigDecimal.ONE, false, false);
        var salida = postular(BigDecimal.ONE, false, true);

        assertThat(antes.motivos()).contains("ya compartiste grupo con alguien de ahi");
        assertThat(salida.motivos()).isEmpty();
        assertThat(salida.puntaje()).isEqualByComparingTo(antes.puntaje());
    }

    @Test
    @DisplayName(
            "Dado un pedido con alertas de revisión · Cuando se responde a quien postula · Entonces no viajan los códigos y la evidencia los conserva y dice que las afinidades no se midieron")
    void quienPostulaNoVeCodigos() {
        criterioVigente();

        var salida = postular(NEUTRO, true, true);

        assertThat(salida.motivos()).anyMatch(m -> m.startsWith("SIN_DATOS_"));
        assertThat(salida.motivosParaQuienPostula()).isEmpty();
        String evidencia = String.valueOf(dsl.fetchValue(
                "SELECT payload::text FROM grupos.evento_dominio WHERE agregado_id=? AND tipo='grupos.ingreso_solicitado'",
                salida.solicitudId()));
        assertThat(evidencia)
                .contains("SIN_DATOS_REPUTACION")
                .contains("\"afinidadesSinMedir\": \"true\"")
                .contains("\"afinidadMonto\": \"0.50\"");
    }
}
