package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.CoincidenciasRepositorio;
import java.util.List;
import java.util.UUID;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-PUB-35 (condicion 190) · dejar de representar a un negocio no alcanza para decidir sobre el. */
class CU143RepresentanteReemplazadoTest extends BaseDeSocios {

    @Test
    @DisplayName(
            "rechaza que decida quien fue representante legal, aunque lo hayan reemplazado antes del primer control; tampoco se borra")
    void representanteReemplazadoSinControl() {
        UUID operador = usuario();
        UUID socio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        UUID anterior = usuario();
        UUID actual = usuario();
        identidad.niveles.put(anterior, "INTERMEDIO");
        identidad.niveles.put(actual, "INTERMEDIO");
        designar(socio, anterior, sesionDe(operador));
        designar(socio, anterior, sesionDe(operador));
        designar(socio, actual, sesionDe(operador));

        var coincidencias = new CoincidenciasDeSocio(
                tx, new CoincidenciasRepositorio(), partes, frenoRepo, enCumplimiento, metricas);
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.representante_legal_anterior WHERE socio_comercial_id = ?",
                        socio))
                .as("designar dos veces al mismo no es un reemplazo")
                .isEqualTo(1);
        assertThat(coincidencias.intervino(socio, anterior, sesionDe(operador))).isTrue();
        assertThat(coincidencias.intervino(socio, usuario(), sesionDe(operador)))
                .isFalse();
        for (String cambio : List.of(
                "UPDATE publicidad.representante_legal_anterior SET reemplazado_en = now() WHERE socio_comercial_id = ?",
                "DELETE FROM publicidad.representante_legal_anterior WHERE socio_comercial_id = ?")) {
            assertThatThrownBy(() -> fixtura.execute(cambio, socio)).as(cambio).isInstanceOf(DataAccessException.class);
        }
    }
}
