package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Hechos;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Relacion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * Recurso AJENO en CU-134 (matriz negativa, H2.S1.M4) contra PostgreSQL real: otra persona no presenta descargo, no
 * apela ni lee el expediente de medida de alguien mas, y el expediente no cambia. Datos SINTETICOS.
 */
class CU134ExpedienteAjenoTest extends EscenarioDeCU134 {

    private static int evidencias(UUID expediente) {
        return siembra.fetchCount(
                DSL.table("identidad.evidencia_medida_cuenta"),
                DSL.field("expediente_medida_cuenta_id").eq(expediente));
    }

    @Test
    @DisplayName("rechaza a otra persona que presenta descargo o apela en un expediente ajeno, y no cambia nada")
    void descargoYApelacionDeOtraPersona() {
        UUID analista = persona();
        UUID responsable = persona();
        UUID titular = persona();
        UUID ajena = persona();
        UUID expediente = proponer(analista, titular, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", true)
                .expediente()
                .id();
        avisar(expediente, analista);
        int antes = evidencias(expediente);

        assertThatThrownBy(() ->
                        transaccion.execute(e -> medidas.descargo(expediente, "Intento ajeno", List.of(), como(ajena))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(e.getMessage()).isEqualTo("No existe ese expediente."));
        assertThat(evidencias(expediente))
                .as("el descargo ajeno no deja evidencia")
                .isEqualTo(antes);

        // El titular SI presenta su descargo (limite), y recien entonces se decide.
        transaccion.execute(
                e -> medidas.descargo(expediente, "Mi descargo con mis comprobantes", List.of(), como(titular)));
        assertThat(evidencias(expediente)).isEqualTo(antes + 1);
        decidir(responsable, expediente, "CONFIRMADA");
        assertThatThrownBy(() -> transaccion.execute(e -> medidas.apelar(expediente, "Apelo por otra", como(ajena))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(e.getMessage()).isEqualTo("No existe ese expediente."));
        assertThat(siembra.fetchCount(
                        DSL.table("identidad.apelacion_medida_cuenta"),
                        DSL.field("expediente_medida_cuenta_id").eq(expediente)))
                .as("la apelacion ajena no existe")
                .isZero();

        // Limite: la persona afectada SI puede apelar (la negativa no es para todos).
        var apelada = transaccion.execute(e -> medidas.apelar(expediente, "Apelo mi medida", como(titular)));
        assertThat(apelada).isNotNull();
    }

    @Test
    @DisplayName("rechaza a otra persona que consulta el expediente de medida de alguien mas")
    void consultaDeOtraPersona() {
        UUID analista = persona();
        UUID titular = persona();
        UUID ajena = persona();
        UUID expediente = proponer(analista, titular, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", false)
                .expediente()
                .id();
        explicar(expediente, analista, new Hechos(Relacion.NINGUNA, HECHOS));
        transaccion.execute(e -> medidas.notificar(expediente, OffsetDateTime.now(), como(analista)));

        assertThatThrownBy(() -> transaccion.execute(e -> medidas.consultar(expediente, como(ajena), "10.0.0.8")))
                .isInstanceOf(AccessDeniedException.class);
        var propia = transaccion.execute(e -> medidas.consultar(expediente, como(titular), "10.0.0.8"));
        assertThat(propia.isPresent()).as("el titular si lo lee").isTrue();
    }
}
