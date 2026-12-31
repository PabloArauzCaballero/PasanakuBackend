package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-99 · R-TAR-34: la firma es de quien tiene la sesión. SQL directo con el rol {@code svc_aportes}. */
class CU99FirmaTest extends BaseDeAportes {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "insert into aportes.proveedor_pago (codigo, nombre, tipo, activo, prioridad, url_base, referencia_credenciales, comision_fija, comision_porcentual, creado_por, motivo, creado_en) values ('firma-b', 'x', 'PASARELA', false, 9, 'https://x.test', 'vault://x', 0, 0, '%3$s', 'x', now())",
                "update aportes.proveedor_pago set activo = true, activado_por = '%3$s', activado_en = now() where id = '%1$s'",
                "update aportes.proveedor_pago set rechazado_por = '%3$s', rechazado_en = now(), motivo_rechazo = 'no' where id = '%1$s'"
            })
    @DisplayName("rechaza por R-TAR-34 firmar a nombre de otra persona, directo en la base")
    void firmaAjena(String sql) {
        var quien = contextoDe(fixtura.usuario());
        var otra = contextoDe(fixtura.usuario());
        UUID tercero = fixtura.usuario();
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                "insert into aportes.proveedor_pago (id, codigo, nombre, tipo, activo, prioridad, url_base, referencia_credenciales, comision_fija, comision_porcentual, creado_por, motivo, creado_en) values (?, 'firma-a', 'x', 'PASARELA', false, 9, 'https://x.test', 'vault://x', 0, 0, ?, 'x', now())",
                id,
                quien.usuarioId());
        var datos = new Datos(dsl);

        assertThatThrownBy(() -> transaccion.execute(
                        t -> datos.conContexto(otra, d -> d.execute(sql.formatted(id, quien.usuarioId(), tercero)))))
                .hasStackTraceContaining("la firma la pone quien tiene la sesión");

        assertThat(
                        contar(
                                "SELECT count(*)::int FROM aportes.proveedor_pago WHERE codigo LIKE 'firma-%' AND (activo OR rechazado_por IS NOT NULL OR codigo = 'firma-b')"))
                .isZero();
    }
}
