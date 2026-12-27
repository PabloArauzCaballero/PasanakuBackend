package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.DesembolsoDePrueba;
import bo.aportaya.nucleofinanciero.aplicacion.DespacharRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.LiberarRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.RetiroDeUnNegocio;
import bo.aportaya.nucleofinanciero.dominio.puertos.SimuladorDeDesembolso;
import bo.aportaya.nucleofinanciero.infraestructura.ColaDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DesembolsosProveedorLocal;
import bo.aportaya.nucleofinanciero.infraestructura.MisRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosPendientesRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoRepresenta;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio.Vinculo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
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
        despachar(negociosHabilitados, "2026-01-01T00:00:00-04:00");
    }

    private void despachar(boolean negociosHabilitados, String desde) {
        despacho(negociosHabilitados, desde).correr(sistema);
    }

    private DespacharRetiros despacho(boolean negociosHabilitados, String desde) {
        var bandera = new BanderaDeRetirosDeSocio(negociosHabilitados, desde);
        return new DespacharRetiros(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new ColaDeRetirosRepositorio(),
                DespachoDeSocios.despacho(retiroCU, banco, frenos(), bandera),
                banco,
                bandera);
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
            "rechaza · apagado, al que quedó en camino sin que el banco lo conozca se le pregunta y no se lo manda")
    void apagadoNoReenvia() {
        dslFixtura.execute("UPDATE nucleo_financiero.orden_retiro SET estado = 'EN_PROCESO' WHERE id = ?", orden);

        despachar(false);
        assertThat(banco.consultar(orden)).as("no se le pidio nada al banco").isEmpty();
        assertThat(estadoDe(orden)).isEqualTo("EN_PROCESO");

        despachar(true);
        assertThat(banco.consultar(orden)).as("encendido, si").isPresent();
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

    private LiberarRetiros liberar(String desde) {
        return new LiberarRetiros(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new RetirosPendientesRepositorio(),
                new BanderaDeRetirosDeSocio(true, desde),
                (negocio, persona) -> Vinculo.AJENA,
                new Outbox("nucleo_financiero"));
    }

    private static ContextoSesion tesorera() {
        return ContextoSesion.de(
                UUID.randomUUID(), "TESORERIA", new Traza(UUID.randomUUID().toString()));
    }

    private void rechazado(String codigo, ThrowingCallable intento) {
        assertThatThrownBy(intento).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    @Test
    @DisplayName(
            "rechaza · lo pedido antes de encender el despacho, o sin fecha de encendido, no sale solo: hacen falta dos personas")
    void loAcumulado() {
        String manana = OffsetDateTime.now().plusDays(1).toString();
        despachar(true, "");
        despachar(true, manana);
        assertThat(estadoDe(orden)).isEqualTo("AUTORIZADA");

        var liberar = liberar(manana);
        var ana = tesorera();
        var beto = tesorera();
        rechazado("AP-CU11-23", () -> transaccion.execute(t -> liberar.autorizar(List.of(orden), true, beto)));
        assertThat(transaccion.<Integer>execute(t -> liberar.proponer(List.of(orden), true, ana)))
                .isOne();
        assertThat(transaccion.<Integer>execute(t -> liberar.proponer(List.of(orden), true, beto)))
                .as("ya estaba propuesto")
                .isZero();
        rechazado("AP-CU11-24", () -> transaccion.execute(t -> liberar.autorizar(List.of(orden), true, ana)));
        despachar(true, manana);
        assertThat(estadoDe(orden)).as("con una sola firma no sale").isEqualTo("AUTORIZADA");

        assertThat(transaccion.<Integer>execute(t -> liberar.autorizar(List.of(orden), true, beto)))
                .isOne();
        assertThat(transaccion.<Integer>execute(t -> liberar.autorizar(List.of(orden), true, beto)))
                .as("repetir no cambia nada")
                .isZero();
        despachar(true, manana);
        assertThat(estadoDe(orden)).isEqualTo("EN_PROCESO");
    }

    @Test
    @DisplayName("rechaza · un lote con uno que no espera liberacion no libera ninguno; frenado, ni liberado sale")
    void todoONada() {
        String manana = OffsetDateTime.now().plusDays(1).toString();
        var liberar = liberar(manana);
        rechazado(
                "AP-CU11-23",
                () -> transaccion.execute(t -> liberar.proponer(List.of(orden, UUID.randomUUID()), true, tesorera())));
        rechazado(
                "AP-CU11-23",
                () -> transaccion.execute(
                        t -> liberar("2026-01-01T00:00:00-04:00").proponer(List.of(orden), true, tesorera())));

        transaccion.execute(t -> liberar.proponer(List.of(orden), true, tesorera()));
        transaccion.execute(t -> liberar.autorizar(List.of(orden), true, tesorera()));
        enPublicidad.set(Optional.of(new Freno(true, 1)));
        despachar(true, manana);
        assertThat(estadoDe(orden)).isEqualTo("AUTORIZADA");
    }

    @Test
    @DisplayName("rechaza · quien pidio el retiro no pone ninguna de las dos firmas, tampoco en la base")
    void quienLoPidio() {
        String manana = OffsetDateTime.now().plusDays(1).toString();
        var liberar = liberar(manana);
        rechazado("AP-CU11-24", () -> transaccion.execute(t -> liberar.proponer(List.of(orden), true, admin)));
        transaccion.execute(t -> liberar.proponer(List.of(orden), true, tesorera()));
        rechazado("AP-CU11-24", () -> transaccion.execute(t -> liberar.autorizar(List.of(orden), true, admin)));

        for (String firma : List.of("liberacion_propuesta", "liberada")) {
            assertThatThrownBy(() -> dslFixtura.execute(
                            "UPDATE nucleo_financiero.orden_retiro SET %s_por = solicitada_por, %s_en = now() WHERE id = ?"
                                    .formatted(firma, firma),
                            orden))
                    .as(firma)
                    .hasMessageContaining("ck_orden_retiro_liberacion");
        }
    }

    @Test
    @DisplayName("rechaza · sin liberar no sale aunque se lo mande por fuera de la lista del despacho")
    void otroCamino() {
        var directo = DespachoDeSocios.despacho(retiroCU, banco, frenos(), new BanderaDeRetirosDeSocio(true, ""));

        rechazado("AP-CU11-23", () -> directo.despachar(orden, sistema));
        assertThat(estadoDe(orden)).isEqualTo("AUTORIZADA");
        assertThat(banco.consultar(orden)).isEmpty();
    }

    @Test
    @DisplayName("cuadre · al arrancar se sabe cuantos esperan firmas y cuantos salen solos; apagado, nada")
    void alArrancar() {
        String manana = OffsetDateTime.now().plusDays(1).toString();
        assertThat(despacho(false, manana).acumulados(sistema)).isEmpty();
        var antes = despacho(true, manana).acumulados(sistema).orElseThrow();
        var vieja =
                despacho(true, "2026-01-01T00:00:00-04:00").acumulados(sistema).orElseThrow();
        assertThat(vieja.salenSolos())
                .as("una fecha vieja los manda sin firmas")
                .isPositive();
        assertThat(vieja.esperanFirmas() + vieja.salenSolos()).isEqualTo(antes.esperanFirmas() + antes.salenSolos());

        retirar("10.00", UUID.randomUUID().toString());
        assertThat(despacho(true, manana).acumulados(sistema).orElseThrow().esperanFirmas())
                .isEqualTo(antes.esperanFirmas() + 1);
    }

    @Test
    @DisplayName("rechaza · la base no admite que la misma persona ponga las dos firmas")
    void laBaseTambien() {
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        UPDATE nucleo_financiero.orden_retiro
                           SET liberacion_propuesta_por = ?, liberacion_propuesta_en = now(), liberada_por = ?, liberada_en = now()
                         WHERE id = ?
                        """,
                        socio,
                        socio,
                        orden))
                .hasMessageContaining("ck_orden_retiro_liberacion");
    }
}
