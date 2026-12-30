package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.CierreDelCicloDelFondo;
import bo.aportaya.garantia.aplicacion.CierreDelCicloDelFondo.Resultado;
import bo.aportaya.garantia.aplicacion.RepartoDeRecargosSobrantes;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El reparto de los recargos sobrantes dentro del cierre del ciclo: sin las dos firmas, el cierre espera. */
class CUCierreDelCicloConRecargosTest extends EscenarioDeCierreDelCiclo {

    @Test
    @DisplayName(
            "Dado un fondo con recargos sobrantes y el reparto encendido · Cuando se cierra el ciclo sin las firmas y despues con ellas · Entonces primero queda esperando sin tocar el fondo y despues cuadra y cada uno recibe su parte")
    void cierreConRecargos() {
        var c = caso(null);
        dslFixtura.execute("UPDATE garantia.fondo_garantia SET saldo_disponible = 330 WHERE id = ?", c.fondo());
        dslFixtura.execute(
                """
                INSERT INTO garantia.movimiento_fondo
                    (id, fondo_id, tipo, monto, saldo_resultante, referencia_tipo, referencia_id,
                     descripcion, fecha, clave_idempotencia)
                VALUES (gen_random_uuid(), ?, 'RECARGO_MORA', 30, 330, 'TRANSACCION_BILLETERA', gen_random_uuid(),
                        'Sintetico', now(), 'fixtura-' || gen_random_uuid())
                """,
                c.fondo());
        var recargos = new RepartoDeRecargosSobrantes(
                true, (g, m) -> Optional.of(Map.of(c.aportantes().get(0), new BigDecimal("100.00"))));
        var servicio = new CierreDelCicloDelFondo(
                new Datos(dsl),
                transaccion,
                new FondoRepositorio(),
                new DeudaRepositorio(),
                mayor("330.00"),
                criterio(),
                new Outbox("garantia"),
                Reloj.delSistema(),
                recargos);

        var espera = servicio.cerrar(c.grupo(), Moneda.BOB, true, UUID.randomUUID());
        assertThat(espera.resultado()).isEqualTo(Resultado.ESPERA_FIRMAS);
        assertThat(saldoDelFondo(c)).isEqualByComparingTo("330.00");

        dslFixtura.execute(
                """
                UPDATE garantia.reparto_de_recargos
                   SET preparado_por = ?, preparado_en = now(), autorizado_por = ?, autorizado_en = now()
                 WHERE fondo_id = ?""",
                fixtura.usuario(),
                fixtura.usuario(),
                c.fondo());
        var salida = servicio.cerrar(c.grupo(), Moneda.BOB, true, UUID.randomUUID());

        assertThat(salida.resultado()).isEqualTo(Resultado.CERRADO);
        assertThat(saldoDelFondo(c)).isEqualByComparingTo("0.00");
        assertThat((BigDecimal) dslFixtura
                        .fetchOne(
                                "SELECT sum(monto_a_devolver) FROM garantia.devolucion_fondo WHERE fondo_id = ?",
                                c.fondo())
                        .get(0))
                .isEqualByComparingTo("330.00");
    }
}
