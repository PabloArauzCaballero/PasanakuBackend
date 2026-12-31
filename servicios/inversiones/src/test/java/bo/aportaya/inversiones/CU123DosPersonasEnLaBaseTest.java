package bo.aportaya.inversiones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-123 · R-INV-11 en la base: SQL directo con el rol {@code svc_inversiones}. */
class CU123DosPersonasEnLaBaseTest extends BaseDeDosPersonas {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "update inversiones.corrida_trabajo set estado = 'EN_CURSO' where id = '%1$s'",
                "update inversiones.corrida_trabajo set estado = 'EN_CURSO', aprobada_por = pedida_por where id = '%1$s'",
                "update inversiones.corrida_trabajo set estado = 'OK', terminada_en = now() where id = '%1$s'",
                "update inversiones.corrida_trabajo set pedida_por = '%2$s' where id = '%1$s'",
                "update inversiones.corrida_trabajo set pedida_por = null where id = '%1$s'",
                "update inversiones.corrida_trabajo set parametro = '2030-01-01' where id = '%1$s'",
                "insert into inversiones.corrida_trabajo (operacion, clave_idempotencia, hash_solicitud, origen, estado, iniciada_en) values ('DEVENGAR', '%1$s', repeat('a', 64), 'API', 'EN_CURSO', now())"
            })
    @DisplayName("rechaza por R-INV-11 tambien directo en la base, con el rol del servicio")
    void laBaseTampoco(String sql) {
        var corrida = pedida();

        assertThatThrownBy(() -> tx.en(() -> datos.conContexto(otra, d -> {
                    return d.execute(sql.formatted(corrida.id(), otra.usuarioId()));
                })))
                .hasStackTraceContaining("R-INV-11");

        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("PEDIDA");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "update inversiones.corrida_trabajo set estado = 'EN_CURSO', aprobada_por = '%2$s' where id = '%1$s'",
                "update inversiones.corrida_trabajo set estado = 'RECHAZADA', rechazada_por = '%2$s', motivo_rechazo = 'no', terminada_en = now() where id = '%1$s'",
                "insert into inversiones.corrida_trabajo (operacion, clave_idempotencia, hash_solicitud, origen, estado, iniciada_en, pedida_por) values ('DEVENGAR', '%1$s', repeat('a', 64), 'API', 'PEDIDA', now(), '%2$s')"
            })
    @DisplayName("rechaza por R-INV-11 firmar a nombre de otra persona, directo en la base")
    void firmaAjena(String sql) {
        var corrida = pedida();
        UUID tercero = persona();

        assertThatThrownBy(() -> tx.en(() -> datos.conContexto(otra, d -> {
                    return d.execute(sql.formatted(corrida.id(), tercero));
                })))
                .hasStackTraceContaining("la firma la pone quien tiene la sesión");

        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("PEDIDA");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "update inversiones.corrida_trabajo set estado = 'RECHAZADA', terminada_en = now(), rechazada_por = '%2$s' where id = '%1$s'",
                "update inversiones.corrida_trabajo set rechazada_por = '%2$s', motivo_rechazo = 'x' where id = '%1$s'",
                "update inversiones.corrida_trabajo set motivo = 'otro' where id = '%1$s'"
            })
    @DisplayName("rechaza por R-INV-11 un rechazo mal hecho directo en la base, con el rol del servicio")
    void laBaseCuidaElRechazo(String sql) {
        var corrida = pedida();
        assertThatThrownBy(() -> tx.en(() -> datos.conContexto(otra, d -> {
                    return d.execute(sql.formatted(corrida.id(), otra.usuarioId()));
                })))
                .hasStackTraceContaining("R-INV-11");
        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("PEDIDA");
    }

    @Test
    @DisplayName("rechaza por R-INV-11 volver a poner en marcha una corrida rechazada")
    void laRechazadaNoVuelve() {
        var corrida = pedida();
        aMano.rechazar(corrida.id(), "No corresponde ese día", otra);
        assertThatThrownBy(() -> tx.en(() -> datos.conContexto(otra, d -> {
                    return d.execute(
                            "update inversiones.corrida_trabajo set estado = 'EN_CURSO', terminada_en = null, aprobada_por = ? where id = ?",
                            otra.usuarioId(),
                            corrida.id());
                })))
                .hasStackTraceContaining("R-INV-11");
    }
}
