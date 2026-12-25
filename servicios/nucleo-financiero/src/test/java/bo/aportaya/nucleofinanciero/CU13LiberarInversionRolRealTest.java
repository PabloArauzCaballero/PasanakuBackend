package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.nucleofinanciero.aplicacion.CU13EjecutarConDestino;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** ADR-093 · liberar lo apartado para una inversion con {@code svc_nucleo_financiero}. */
class CU13LiberarInversionRolRealTest extends BaseDeInversiones {

    @Test
    @DisplayName(
            "rls · inversiones libera lo apartado de cada persona; la persona no llega, y a la otra no se le mueve nada")
    void soloElServicio() {
        var fuente = ComoElServicio.conRol("svc_nucleo_financiero");
        var datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        var enTransaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        var cuentas = new CuentaBilleteraRepositorio();
        var retenciones = new RetencionRepositorio();
        var outbox = new Outbox("nucleo_financiero");
        var liberaciones = new CU13EjecutarConDestino(
                datos,
                cuentas,
                retenciones,
                new CuentasDeSistemaRepositorio(),
                new CU13RetenerSaldo(
                        datos, cuentas, retenciones, outbox, Reloj.delSistema(), new RegistroDeIdempotencia()),
                new LibroDeBilletera(),
                outbox,
                Reloj.delSistema());

        UUID una = fixtura.usuario();
        UUID suya = fixtura.billetera(una, "ESTANDAR", new BigDecimal("1000.00"));
        UUID otra = fixtura.usuario();
        UUID ajena = fixtura.billetera(otra, "ESTANDAR", new BigDecimal("1000.00"));
        UUID retencion = retenerInversion(una, suya, "300.00", UUID.randomUUID());
        retenerInversion(otra, ajena, "200.00", UUID.randomUUID());

        var rechazo = catchThrowableOfType(
                ErrorDeNegocio.class,
                () -> enTransaccion.execute(t -> liberaciones.liberarInversion(retencion, contextoDe(una))));
        assertThat(rechazo.codigo().valor()).isEqualTo("AP-CU13-09");
        assertThat(retenido(suya)).isEqualByComparingTo("300.00");

        enTransaccion.execute(t -> liberaciones.liberarInversion(retencion, comoServicio("SERVICIO_INVERSIONES")));
        assertThat(retenido(suya)).isEqualByComparingTo("0.00");
        assertThat(retenido(ajena)).isEqualByComparingTo("200.00");
    }

    private static BigDecimal retenido(UUID cuenta) {
        return (BigDecimal) dslFixtura.fetchValue(
                "SELECT saldo_retenido FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuenta);
    }
}
