package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-143 · la marca de que un control se hizo contra listas inventadas, y el nombre que hace de fuente caida. */
class CU143MarcaDeListasSimuladasTest extends BaseDeCribados {

    @Test
    @DisplayName(
            "Dado un control contra listas simuladas · Entonces la fila lo dice, no se puede borrar la marca, y una fila sin marca se lee como simulada")
    void marcaDeSimulada() {
        FichaDeCribado ficha = cribarCon(UUID.randomUUID(), UUID.randomUUID(), "Panaderia Sintetica SRL", "1234567");
        assertThat(ficha.listasSimuladas()).isTrue();
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT listas_simuladas FROM cumplimiento.cribado_contraparte WHERE id = ?",
                                ficha.cribadoId())
                        .get(0, Boolean.class))
                .isTrue();
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE cumplimiento.cribado_contraparte SET listas_simuladas = FALSE WHERE id = ?",
                        ficha.cribadoId()))
                .hasMessageContaining("R-UIF-14");
        UUID anterior = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.cribado_contraparte
                    (id, tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas, solicitado_por,
                     clave_idempotencia, creado_en)
                VALUES (?, 'PERSONA_JURIDICA', ?, 'SIN_COINCIDENCIA', 0, 'DOBLE-PRUEBA', 'SERVICIO_PUBLICIDAD', ?, now())
                """,
                anterior,
                UUID.randomUUID(),
                "CRIBADO:" + anterior);
        assertThat(new CribadosRepositorio()
                        .porId(dslFixtura, anterior)
                        .orElseThrow()
                        .listasSimuladas())
                .isTrue();
    }

    @Test
    @DisplayName(
            "Dado el nombre inventado que hace de fuente caida · Entonces falla cerrado sin fila, y otro nombre se controla")
    void fuenteCaidaPorNombre() {
        UUID clave = UUID.randomUUID();
        assertThatThrownBy(() -> cribarCon(clave, UUID.randomUUID(), "Empresa SINTÉTICA sin Fuente S.R.L.", "1234567"))
                .isInstanceOf(FuenteDeListas.ListasNoDisponibles.class);
        assertThat(new CribadosRepositorio().porClave(dslFixtura, "CRIBADO:" + clave))
                .isEmpty();
        assertThat(cribarCon(clave, UUID.randomUUID(), "Otra Empresa Sintetica SA", "1234567")
                        .resultado())
                .isEqualTo("SIN_COINCIDENCIA");
    }
}
