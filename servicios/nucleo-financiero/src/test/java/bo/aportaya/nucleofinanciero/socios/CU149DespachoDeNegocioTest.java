package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.DesembolsoDePrueba;
import bo.aportaya.nucleofinanciero.aplicacion.DespacharRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.RetiroDeUnNegocio;
import bo.aportaya.nucleofinanciero.dominio.puertos.SimuladorDeDesembolso;
import bo.aportaya.nucleofinanciero.infraestructura.ColaDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DesembolsosProveedorLocal;
import bo.aportaya.nucleofinanciero.infraestructura.MisRetirosRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoRepresenta;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/** Condicion 133 · el retiro de un negocio se despacha solo, con las reglas del de una persona. */
class CU149DespachoDeNegocioTest extends BaseDeRetiroDeSocio {

    private final DesembolsosProveedorLocal banco = new DesembolsosProveedorLocal();
    private UUID orden;

    @BeforeEach
    void pedido() {
        cuentaLista();
        orden = retirar("300.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
    }

    private void despachar(boolean negociosHabilitados) {
        new DespacharRetiros(
                        new Datos(dsl),
                        transaccion.getTransactionManager(),
                        new ColaDeRetirosRepositorio(),
                        DespachoDeSocios.despacho(retiroCU, banco, frenos()),
                        banco,
                        new BanderaDeRetirosDeSocio(negociosHabilitados))
                .correr(sistema);
    }

    private DesembolsoDePrueba prueba() {
        var fabrica = new StaticListableBeanFactory();
        fabrica.addBean("simulador", banco);
        return new DesembolsoDePrueba(
                null,
                new RetiroDeUnNegocio(
                        new Datos(dsl),
                        transaccion.getTransactionManager(),
                        new ColaDeRetirosRepositorio(),
                        new MisRetirosRepositorio(),
                        new AccesoDeSocio(representacion)),
                DespachoDeSocios.despacho(retiroCU, banco, frenos()),
                fabrica.getBeanProvider(SimuladorDeDesembolso.class));
    }

    @Test
    @DisplayName("compensa · el retiro de un negocio sale solo; con los retiros de negocio apagados, espera")
    void saleSolo() {
        despachar(false);
        assertThat(estadoDe(orden)).isEqualTo("AUTORIZADA");

        despachar(true);
        assertThat(estadoDe(orden)).isEqualTo("EN_PROCESO");
        assertThat(banco.consultar(orden)).isPresent();

        banco.terminar(orden, true);
        despachar(false);
        assertThat(estadoDe(orden))
                .as("apagado, igual se cierra lo que el banco ya pago")
                .isEqualTo("PAGADA");
    }

    @Test
    @DisplayName(
            "rechaza · frenado o con la cuenta en enfriamiento no sale; cuando se puede, sale en la corrida siguiente")
    void mismasReglas() {
        enPublicidad.set(Optional.of(new Freno(true, 1)));
        despachar(true);
        assertThat(estadoDe(orden)).isEqualTo("AUTORIZADA");

        enPublicidad.set(Optional.of(new Freno(false, 2)));
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_retiro SET ventana_enfriamiento_hasta = now() + interval '1 hour' WHERE id = ?",
                orden);
        despachar(true);
        assertThat(estadoDe(orden)).isEqualTo("AUTORIZADA");

        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_retiro SET ventana_enfriamiento_hasta = now() - interval '1 minute' WHERE id = ?",
                orden);
        despachar(true);
        assertThat(estadoDe(orden)).isEqualTo("EN_PROCESO");
    }

    @Test
    @DisplayName(
            "cuadre · en pruebas el ADMIN lo termina: pagado, sale del libro del negocio una sola vez; VENTAS y otro negocio, no")
    void loTerminaElAdmin() {
        representacion.veredicto.set(new Representa(RolDelSocio.VENTAS, "ACTIVO"));
        assertThatThrownBy(() -> prueba().terminar(orden, true, admin))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU149-02"));
        representacion.veredicto.set(new NoRepresenta());
        assertThatThrownBy(() -> prueba().terminar(orden, true, admin))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU148-03"));
        assertThat(estadoDe(orden)).isEqualTo("AUTORIZADA");

        representacion.veredicto.set(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
        assertThat(prueba().terminar(orden, true, admin).estado()).isEqualTo("PAGADA");
        assertThat(prueba().terminar(orden, true, admin).estado()).isEqualTo("PAGADA");
        assertThat(saldoDelLibro(cuentaDelSocio)).isEqualByComparingTo("700.00");
    }
}
