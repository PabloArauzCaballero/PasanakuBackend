package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.DespacharRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.DespacharRetiros.Corrida;
import bo.aportaya.nucleofinanciero.aplicacion.PreparacionDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentaDeCobro;
import bo.aportaya.nucleofinanciero.infraestructura.ColaDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoDeCobroRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-11 · la corrida que mueve los retiros (cierra H8-01) contra un proveedor que falla, tarda o se contradice. */
class CU11DespachoDeRetirosTest extends BaseDeBilletera {

    private final ProveedorDeRetirosFalso proveedor = new ProveedorDeRetirosFalso();
    private DespacharRetiros despacho;

    @BeforeEach
    void armar() {
        EscenarioDeRetiro.catalogo();
        despacho = new DespacharRetiros(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new ColaDeRetirosRepositorio(),
                FlujosDePrueba.retiros(proveedor),
                proveedor,
                new BanderaDeRetirosDeSocio(false)); // los de personas salen con la de negocios apagada
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private static String estado(UUID orden) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                .get(0, String.class);
    }

    private static UUID pedir(EscenarioDeRetiro e, String monto) {
        return e.solicitar(UUID.randomUUID().toString(), monto, "0.00").ordenRetiroId();
    }

    @Test
    @DisplayName(
            "Dado que no hay proveedor de desembolso habilitado · Cuando corre el planificador · Entonces no toca nada: la orden sigue AUTORIZADA y nadie recibe un envío")
    void sinProveedor() {
        UUID orden = pedir(EscenarioDeRetiro.nuevo("500.00"), "100.00");
        proveedor.contratado = false;
        assertThat(despacho.correr(sistema())).isEqualTo(new Corrida(0, 0, 0));
        assertThat(estado(orden)).isEqualTo("AUTORIZADA");
        assertThat(proveedor.envios).isZero();
    }

    @Test
    @DisplayName("rechaza · sin proveedor habilitado un retiro nuevo, antes de preguntar por la cuenta (AP-CU11-15)")
    void sinProveedorNoSeAcepta() {
        var e = EscenarioDeRetiro.nuevo("500.00");
        proveedor.contratado = false;
        CuentaDeCobro nadieLaPregunta = () -> {
            throw new AssertionError("no habia que preguntar");
        };
        var preparacion = new PreparacionDeRetiro(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                nadieLaPregunta,
                proveedor,
                new DestinoDeCobroRepositorio(),
                Reloj.delSistema());
        assertThatThrownBy(() -> preparacion.exigir(e.instrumento(), Moneda.BOB, e.ctx()))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, x -> assertThat(x.codigo()).isEqualTo(CodigoError.de(11, 15)));
    }

    @Test
    @DisplayName(
            "reintento · la respuesta del envío se pierde después de pagar: se paga una vez y la corrida siguiente no reenvía")
    void respuestaPerdida() {
        var e = EscenarioDeRetiro.nuevo("500.00");
        UUID orden = pedir(e, "200.00");
        proveedor.liquidaYPierde = true;

        assertThat(despacho.correr(sistema())).isEqualTo(new Corrida(1, 0, 0));
        assertThat(despacho.correr(sistema())).isEqualTo(new Corrida(0, 0, 0));

        assertThat(estado(orden)).isEqualTo("PAGADA");
        assertThat(proveedor.envios).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera WHERE origen_id = ?", orden))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento · proveedor caído: queda EN_PROCESO con el saldo retenido, y cuando vuelve se envía y se paga")
    void proveedorCaido() {
        var e = EscenarioDeRetiro.nuevo("500.00");
        UUID orden = pedir(e, "200.00");
        proveedor.caido = true;
        assertThat(despacho.correr(sistema())).isEqualTo(new Corrida(0, 1, 0));
        assertThat(estado(orden)).isEqualTo("EN_PROCESO");
        proveedor.caido = false;
        assertThat(despacho.correr(sistema())).isEqualTo(new Corrida(0, 1, 0));
        proveedor.resuelve(orden, "CONFIRMADO");
        assertThat(despacho.correr(sistema())).isEqualTo(new Corrida(1, 0, 0));
        assertThat(estado(orden)).isEqualTo("PAGADA");
    }

    @Test
    @DisplayName("rechaza · una orden cuyo importe no coincide no se paga, ni frena a la que viene detrás")
    void unaMalaNoFrenaAlResto() {
        UUID mala = pedir(EscenarioDeRetiro.nuevo("500.00"), "100.00");
        UUID buena = pedir(EscenarioDeRetiro.nuevo("500.00"), "50.00");
        proveedor.dice(mala, "999.00", "CONFIRMADO");
        proveedor.dice(buena, "50.00", "CONFIRMADO");

        assertThat(despacho.correr(sistema())).isEqualTo(new Corrida(1, 0, 1));

        assertThat(estado(mala)).isEqualTo("EN_PROCESO");
        assertThat(estado(buena)).isEqualTo("PAGADA");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.discrepancia_proveedor WHERE referencia_id = ?",
                        mala))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia · dos réplicas sobre las mismas órdenes: cada una se paga una sola vez, con un solo asiento")
    void dosReplicas() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            UUID orden = pedir(EscenarioDeRetiro.nuevo("500.00"), "100.00");
            proveedor.dice(orden, "100.00", "CONFIRMADO");
            Callable<Corrida> corrida = () -> despacho.correr(sistema());
            try (var hilos = Executors.newFixedThreadPool(2)) {
                for (var f : hilos.invokeAll(List.of(corrida, corrida))) {
                    assertThat(f.get().fallidas()).isZero();
                }
            }
            assertThat(estado(orden)).isEqualTo("PAGADA");
            assertThat(contar(
                            """
                            SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera t
                              JOIN nucleo_financiero.asiento_contable a ON a.origen_id = t.id
                             WHERE t.origen_id = ?
                            """,
                            orden))
                    .isEqualTo(1);
        }
    }

    @Test
    @DisplayName("rechaza · con el encaje roto no sale una orden nueva, pero la que ya salió se cierra")
    void encajeRoto() {
        UUID yaSalio = pedir(EscenarioDeRetiro.nuevo("500.00"), "100.00");
        despacho.correr(sistema());
        UUID porSalir = pedir(EscenarioDeRetiro.nuevo("500.00"), "50.00");
        custodia.noCumpleEncaje();
        proveedor.resuelve(yaSalio, "CONFIRMADO");

        assertThat(despacho.correr(sistema())).isEqualTo(new Corrida(1, 0, 1));

        assertThat(estado(yaSalio)).isEqualTo("PAGADA");
        assertThat(estado(porSalir)).isEqualTo("AUTORIZADA");
        assertThat(proveedor.operaciones).doesNotContainKey(porSalir);
    }

    @Test
    @DisplayName(
            "Dado un retiro de 100.00 con un costo de 2.00 · Cuando se paga · Entonces el asiento debe 100.00 al saldo de la persona y haber 98.00 de custodia y 2.00 de ingreso")
    void costoEnElAsiento() {
        var e = EscenarioDeRetiro.nuevo("500.00");
        UUID orden = e.solicitar(UUID.randomUUID().toString(), "100.00", "2.00").ordenRetiroId();
        proveedor.dice(orden, "98.00", "CONFIRMADO");
        despacho.correr(sistema());
        var lineas = dslFixtura.fetch(
                """
                SELECT c.tipo, m.debe, m.haber FROM nucleo_financiero.orden_retiro o
                  JOIN nucleo_financiero.asiento_contable a ON a.origen_id = o.transaccion_id
                  JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                 WHERE o.id = ?
                """,
                orden);
        assertThat(lineas.map(l -> l.get(0) + " " + l.get(1) + "/" + l.get(2)))
                .containsExactlyInAnyOrder("PASIVO 100.00/0.00", "ACTIVO 0.00/98.00", "INGRESO 0.00/2.00");
        assertThat(lineas.stream().map(l -> l.get("debe", BigDecimal.class)).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("100.00");
        System.out.println(
                "E1 ASIENTO retiro con costo " + lineas.map(l -> l.get(0) + " " + l.get(1) + "/" + l.get(2)));
    }

    @Test
    @DisplayName("rechaza · sin cuenta del mayor para la moneda: al pedir y sin retener, no cuando ya se pagó")
    void sinCuentaDelMayor() {
        var e = EscenarioDeRetiro.nuevo("500.00");
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = NULL WHERE id = ?", puente);
        try {
            assertThatThrownBy(() -> pedir(e, "100.00"))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class, x -> assertThat(x.codigo()).isEqualTo(CodigoError.de(24, 2)));
            assertThat(contar(
                            "SELECT count(*)::int FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?",
                            e.cuenta()))
                    .isZero();
        } finally {
            dslFixtura.execute(
                    """
                    UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id =
                     (SELECT id FROM nucleo_financiero.cuenta_contable WHERE codigo = ?) WHERE id = ?
                    """,
                    FixturaDeEspejo.actual().codigoCustodia(),
                    puente);
        }
    }
}
