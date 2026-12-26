package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.TransaccionalDePrueba;
import bo.aportaya.nucleofinanciero.aplicacion.CerrarClave;
import bo.aportaya.nucleofinanciero.dominio.CierreDeClave;
import bo.aportaya.nucleofinanciero.dominio.CierreDeClave.Cerrada;
import bo.aportaya.nucleofinanciero.dominio.CierreDeClave.Hecha;
import bo.aportaya.nucleofinanciero.infraestructura.ClaveCerradaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CerrarClaveDeRetiro;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoRepresenta;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 194 · que paso con un retiro del negocio que no contesto. */
class CU149CerrarClaveTest extends BaseDeRetiroDeSocio {

    private final String clave = UUID.randomUUID().toString();
    private CerrarClaveDeRetiro cierre;

    @BeforeEach
    void armar() {
        cuentaLista();
        var cuentas = new CuentaBilleteraRepositorio();
        cierre = new CerrarClaveDeRetiro(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new AccesoDeSocio(representacion),
                cuentas,
                TransaccionalDePrueba.conTransaccion(
                        new CerrarClave(new Datos(dsl), cuentas, new ClaveCerradaRepositorio()),
                        transaccion.getTransactionManager()));
    }

    private CierreDeClave cerrar() {
        return cierre.cerrar(socio, clave, admin);
    }

    @Test
    @DisplayName(
            "reintento · hecho, dice cual y cuanto; sin hacer, se cierra y el que llega tarde se rechaza para siempre")
    void hechoYCerrado() {
        assertThat(cerrar()).isInstanceOf(Cerrada.class);
        assertThatThrownBy(() -> retirar("300.00", clave)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
            assertThat(e.codigo().valor()).isEqualTo("AP-CU00-05");
            assertThat(e.estadoHttp()).isEqualTo(409);
        });
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                        cuentaDelSocio))
                .isZero();

        String otra = UUID.randomUUID().toString();
        UUID orden = retirar("300.00", otra).salida().ordenRetiroId();
        assertThat(cierre.cerrar(socio, otra, admin)).isInstanceOfSatisfying(Hecha.class, h -> {
            assertThat(h.operacionId()).isEqualTo(orden);
            assertThat(h.estado()).isEqualTo("AUTORIZADA");
            assertThat(h.monto().monto()).isEqualByComparingTo("300.00");
        });
    }

    @Test
    @DisplayName("rechaza · solo quien puede pedirlo; a los demas no se les dice nada ni se cierra")
    void permiso() {
        for (var quien : new RolDelSocio[] {RolDelSocio.VENTAS, RolDelSocio.ATENCION}) {
            representacion.veredicto.set(new Representa(quien, "ACTIVO"));
            assertThatThrownBy(this::cerrar).as(quien.name()).isInstanceOf(RuntimeException.class);
        }
        representacion.veredicto.set(new NoRepresenta());
        assertThatThrownBy(this::cerrar).isInstanceOf(RuntimeException.class);

        representacion.veredicto.set(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
        assertThat(retirar("300.00", clave).salida().estado()).isEqualTo("AUTORIZADA");
    }
}
