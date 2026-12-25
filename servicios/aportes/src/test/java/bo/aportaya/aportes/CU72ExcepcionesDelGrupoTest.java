package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.ConsultarExcepcionesDelGrupo;
import bo.aportaya.aportes.infraestructura.RecaudoDiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F4.L5.M52 (R-BIL-12) · cuantas excepciones de conciliacion siguen abiertas en un grupo, contra PostgreSQL real, con
 * la identidad {@code SERVICIO_TRANSPARENCIA}. Datos sinteticos. Correcto (cuenta las abiertas del grupo); limite (el
 * borde superior es del periodo siguiente, una excepcion RESUELTA no cuenta, un pago de otro grupo no cuenta, un pago no
 * acreditado no cuenta, cero es cero); invalido (otra identidad de servicio y un periodo invertido o de mas de 366 dias).
 */
class CU72ExcepcionesDelGrupoTest extends BaseDeAportes {

    private static final OffsetDateTime DESDE = OffsetDateTime.of(2026, 12, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime HASTA = DESDE.plusDays(30);

    @AfterEach
    void limpiar() {
        dslFixtura.execute("DELETE FROM aportes.excepcion_conciliacion");
        dslFixtura.execute("DELETE FROM aportes.conciliacion");
        fixtura.limpiar();
    }

    private static ConsultarExcepcionesDelGrupo consulta() {
        return new ConsultarExcepcionesDelGrupo(new Datos(dsl), new RecaudoDiarioRepositorio());
    }

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    /** Un pago de la obligacion de un grupo; devuelve el grupo y la conciliacion (para colgarle excepciones). */
    private record ConPago(UUID grupoId, UUID conciliacionId) {}

    private ConPago pago(String estado, OffsetDateTime cuando) {
        var o = fixtura.obligacion(fixtura.usuario(), "100.00", 5);
        UUID pago = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.pago
                    (id, obligacion_id, monto, moneda, monto_comision_proveedor, monto_neto_acreditado,
                     canal, estado, fecha_hora_pago, fecha_hora_acreditacion, referencia_proveedor,
                     clave_idempotencia)
                VALUES (?, ?, 100.00, 'BOB', 0, 100.00, 'QR_INTEROPERABLE', ?, ?::timestamptz, ?::timestamptz, ?, ?)
                """,
                pago,
                o.id(),
                estado,
                cuando.toString(),
                cuando.toString(),
                "REF-" + pago,
                "ex-" + pago);
        UUID conciliacion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.conciliacion (id, pago_id, estado, metodo, diferencia_monto, fecha_conciliacion)
                VALUES (?, ?, 'EN_EXCEPCION', 'REFERENCIA_EXACTA', 0, now())
                """,
                conciliacion,
                pago);
        return new ConPago(o.grupoId(), conciliacion);
    }

    private void excepcion(UUID conciliacion, String estado) {
        dslFixtura.execute(
                """
                INSERT INTO aportes.excepcion_conciliacion
                    (id, conciliacion_id, tipo, descripcion, monto_diferencia, estado)
                VALUES (gen_random_uuid(), ?, 'MONTO_DISTINTO', 'diferencia de monto sintetica', ?, ?)
                """,
                conciliacion,
                new BigDecimal("-5.00"),
                estado);
    }

    private int abiertas(UUID grupo) {
        return transaccion.execute(t -> consulta().abiertas(grupo, DESDE, HASTA, como("SERVICIO_TRANSPARENCIA")));
    }

    @Test
    @DisplayName("correcto: cuenta las excepciones no resueltas de los pagos acreditados del grupo en el periodo")
    void cuentaLasAbiertas() {
        var p = pago("ACREDITADO", DESDE.plusDays(3));
        excepcion(p.conciliacionId(), "ABIERTA");
        excepcion(p.conciliacionId(), "EN_GESTION");

        assertThat(abiertas(p.grupoId())).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "limite: resuelta no cuenta; borde superior es del periodo siguiente; otro grupo y pago no acreditado no cuentan")
    void bordesYExclusiones() {
        var propio = pago("ACREDITADO", DESDE.plusDays(1));
        excepcion(propio.conciliacionId(), "RESUELTA");
        assertThat(abiertas(propio.grupoId())).isZero();

        var enElBorde = pago("ACREDITADO", HASTA);
        excepcion(enElBorde.conciliacionId(), "ABIERTA");
        assertThat(abiertas(enElBorde.grupoId()))
                .as("el borde superior es del periodo siguiente")
                .isZero();

        var sinAcreditar = pago("EN_PROCESO", DESDE.plusDays(2));
        excepcion(sinAcreditar.conciliacionId(), "ABIERTA");
        assertThat(abiertas(sinAcreditar.grupoId()))
                .as("un pago no acreditado no es un hecho del periodo")
                .isZero();

        var otro = pago("ACREDITADO", DESDE.plusDays(2));
        excepcion(otro.conciliacionId(), "ESCALADA");
        assertThat(abiertas(otro.grupoId())).isEqualTo(1);
        assertThat(abiertas(propio.grupoId()))
                .as("la excepcion de otro grupo no se mezcla")
                .isZero();
    }

    @Test
    @DisplayName("invalido: otra identidad de servicio, periodo invertido o de mas de 366 dias se rechazan")
    void rechazos() {
        UUID grupo = UUID.randomUUID();
        assertThatThrownBy(() ->
                        transaccion.execute(t -> consulta().abiertas(grupo, DESDE, HASTA, como("SERVICIO_ENTREGAS"))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("SERVICIO_TRANSPARENCIA");
        assertThatThrownBy(() -> transaccion.execute(
                        t -> consulta().abiertas(grupo, HASTA, DESDE, como("SERVICIO_TRANSPARENCIA"))))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> transaccion.execute(
                        t -> consulta().abiertas(grupo, DESDE, DESDE.plusDays(367), como("SERVICIO_TRANSPARENCIA"))))
                .isInstanceOf(ErrorDeNegocio.class);
    }
}
