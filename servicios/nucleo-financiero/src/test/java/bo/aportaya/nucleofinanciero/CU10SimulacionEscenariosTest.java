package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU10ConsultarRecargasPendientes;
import bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H4.S3.M3 · los nueve escenarios del banco, de punta a punta: solicitar, consulta automatica del Sistema y
 * acreditacion, contra PostgreSQL real. Solo el banco es un doble ({@link BancoProgramable}); es el contrato del
 * puerto {@code ProveedorDeRecargas}, no el banco real (regla 65).
 *
 * <p>Correcto: PAGADO. Limite: PAGADO_DOS_VECES, PAGADO_AL_LIMITE, SIN_RESPUESTA. Invalido: MONTO_DISTINTO,
 * PAGADO_VENCIDO, EXCEDE_SALDO_MAXIMO (decision C de Pablo, 2026-12-10: se rechaza antes de cobrar, AP-CU10-02),
 * RECHAZADO, ERROR_BANCO. El limite de recarga DEL PERIODO es otro tope y tiene su propia prueba.
 */
class CU10SimulacionEscenariosTest extends ConsultasDeRecargaParaPruebas {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000013");

    private ContextoSesion titular;
    private ContextoSesion sistema;
    private ContextoSesion tesoreria;
    private final BancoProgramable banco = new BancoProgramable();
    private RecargasConProveedor flujo;

    @BeforeEach
    void preparar() {
        dsl.execute("UPDATE nucleo_financiero.orden_recarga SET estado = 'EXPIRADA' WHERE estado = 'PENDIENTE'");
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", "ESTANDAR", "MES", new BigDecimal("1000.00"), null);
        UUID usuario = fixtura.usuario();
        cuenta = fixtura.billetera(usuario, "ESTANDAR", BigDecimal.ZERO);
        titular = contextoDe(usuario);
        sistema = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        tesoreria = operadorDe(fixtura.usuario());
        flujo = FlujosDePrueba.recargas(banco);
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private CU10ConsultarRecargasPendientes replica() {
        return new CU10ConsultarRecargasPendientes(
                transaccion.getTransactionManager(),
                new Datos(dsl),
                new OrdenRecargaRepositorio(),
                flujo,
                Reloj.delSistema(),
                10_000L);
    }

    private UUID pedir(String clave, String monto) {
        UUID orden = flujo.solicitar(
                        new SolicitudDeRecarga(
                                clave,
                                cuenta,
                                Dinero.de(monto, Moneda.BOB),
                                Dinero.cero(Moneda.BOB),
                                "QR",
                                Optional.empty()),
                        titular)
                .ordenRecargaId();
        banco.pendiente(orden, monto);
        return orden;
    }

    @Test
    @DisplayName(
            "Dada una recarga pendiente que el banco ya cobró · Cuando corre la consulta automática · Entonces el Sistema acredita una vez, con asiento espejo, y avisa recarga_acreditada")
    void pagado() {
        UUID orden = pedir("esc-pagado", "250.00");
        banco.pagado(orden, "250.00");

        var corrida = replica().consultar(sistema, 10);

        assertThat(corrida.acreditadas()).isEqualTo(1);
        assertThat(estado(orden)).isEqualTo("ACREDITADA");
        assertThat(saldo()).isEqualTo(250);
        assertThat(creditos()).isEqualTo(1);
        assertThat(eventos(orden, "recarga_acreditada")).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera t JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id=t.id WHERE m.cuenta_billetera_id=? AND t.asiento_contable_id IS NOT NULL",
                        cuenta))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una recarga que el banco informa pagada dos veces · Cuando la consulta corre en paralelo (dos réplicas y tesorería) y otra vez después · Entonces hay un solo movimiento, un solo asiento y un solo aviso")
    void pagadoDosVeces() throws Exception {
        UUID orden = pedir("esc-doble", "120.00");
        banco.pagado(orden, "120.00");

        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            Callable<Object> a = () -> replica().consultar(sistema, 10);
            Callable<Object> b = () -> replica().consultar(sistema, 10);
            Callable<Object> t = () -> {
                try {
                    return flujo.forzarConsulta(orden, tesoreria);
                } catch (ErrorDeNegocio yaAcreditada) {
                    return yaAcreditada;
                }
            };
            for (Future<Object> f : pool.invokeAll(List.of(a, b, t))) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }
        // Y una vez mas, despues: el banco sigue diciendo que pago y nada se repite.
        replica().consultar(sistema, 10);
        flujo.forzarConsulta(orden, tesoreria);

        assertThat(estado(orden)).isEqualTo("ACREDITADA");
        assertThat(saldo()).isEqualTo(120);
        assertThat(creditos()).isEqualTo(1);
        assertThat(eventos(orden, "recarga_acreditada")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un cobro del banco un segundo antes del vencimiento · Cuando corre la consulta · Entonces se acredita")
    void pagadoAlLimite() {
        UUID orden = pedir("esc-limite", "60.00");
        // 20 s de plazo: el banco no puede informar un cobro del futuro (la tolerancia es de 30 s).
        OffsetDateTime expira = (OffsetDateTime) dsl.fetchOne(
                        "UPDATE nucleo_financiero.orden_recarga SET expira_en = now() + interval '20 seconds' WHERE id = ? RETURNING expira_en",
                        orden)
                .get(0);
        banco.pagadoEn(
                orden, "60.00", expira.withOffsetSameInstant(ZoneOffset.UTC).minusSeconds(1));

        var corrida = replica().consultar(sistema, 10);

        assertThat(corrida.acreditadas()).isEqualTo(1);
        assertThat(saldo()).isEqualTo(60);
    }

    @Test
    @DisplayName(
            "Dado un banco que no responde a la consulta automática · Cuando se reintenta · Entonces la orden sigue PENDIENTE, se espera entre intentos y al responder se acredita una vez")
    void sinRespuesta() {
        UUID orden = pedir("esc-silencio", "80.00");
        banco.sinRespuesta(orden);
        var replica = replica();

        assertThat(replica.consultar(sistema, 10).sinCambio()).isEqualTo(1);
        assertThat(replica.consultar(sistema, 10).consultadas()).as("en espera").isZero();
        assertThat(estado(orden)).isEqualTo("PENDIENTE");
        assertThat(saldo()).isZero();

        banco.pagado(orden, "80.00");
        assertThat(replica().consultar(sistema, 10).acreditadas()).isEqualTo(1);
        assertThat(saldo()).isEqualTo(80);
        assertThat(creditos()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un cobro del banco por otro importe · Cuando corre la consulta automática · Entonces hay una discrepancia con alerta y no se acredita")
    void montoDistinto() {
        UUID orden = pedir("esc-monto", "100.00");
        banco.pagado(orden, "90.00");

        replica().consultar(sistema, 10);

        assertThat(estado(orden)).isEqualTo("PENDIENTE");
        assertThat(saldo()).isZero();
        assertThat(discrepancias(orden, "MONTO_DISTINTO")).isEqualTo(1);
        assertThat(eventos(orden, "discrepancia_detectada")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un cobro del banco posterior al vencimiento de la orden · Cuando corre la consulta · Entonces hay una discrepancia y no se acredita")
    void pagadoVencido() {
        UUID orden = pedir("esc-vencido", "70.00");
        OffsetDateTime expira = (OffsetDateTime) dsl.fetchOne(
                        "UPDATE nucleo_financiero.orden_recarga SET expira_en = now() + interval '1 hour' WHERE id = ? RETURNING expira_en",
                        orden)
                .get(0);
        banco.pagadoEn(
                orden, "70.00", expira.withOffsetSameInstant(ZoneOffset.UTC).plusSeconds(1));

        replica().consultar(sistema, 10);

        assertThat(saldo()).isZero();
        assertThat(creditos()).isZero();
        assertThat(discrepancias(orden, "ESTADO_CONTRADICTORIO")).isEqualTo(1);
        assertThat(eventos(orden, "discrepancia_detectada")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una orden ya expirada que el banco cobró · Cuando tesorería fuerza la consulta · Entonces hay una discrepancia y no se acredita")
    void pagadoDespuesDeExpirada() {
        UUID orden = pedir("esc-expirada", "70.00");
        dsl.execute("UPDATE nucleo_financiero.orden_recarga SET estado = 'EXPIRADA' WHERE id = ?", orden);
        banco.pagado(orden, "70.00");

        assertThatThrownBy(() -> flujo.forzarConsulta(orden, tesoreria)).isInstanceOf(ErrorDeNegocio.class);

        assertThat(saldo()).isZero();
        assertThat(discrepancias(orden, "ESTADO_CONTRADICTORIO")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un cobro que pasa el límite de recarga del periodo · Cuando corre la consulta · Entonces no se acredita, el saldo queda y la corrida sigue")
    void excedeElLimite() {
        // Las dos se piden con el cupo del periodo libre (el consumo solo se acumula al acreditar) y el banco las cobra
        // las dos: la segunda ya no cabe cuando se la quiere acreditar.
        UUID primera = pedir("esc-tope-1", "800.00");
        UUID segunda = pedir("esc-tope-2", "500.00");
        banco.pagado(primera, "800.00");
        replica().consultar(sistema, 10);
        assertThat(saldo()).isEqualTo(800);
        banco.pagado(segunda, "500.00");

        var corrida = replica().consultar(sistema, 10);

        // Nada se mueve y el trabajo no se cae. OJO (U3): este es el limite de recarga DEL PERIODO, no el saldo maximo
        // (ese se rechaza antes de cobrar: excedeElSaldoMaximo); hoy esta orden queda PENDIENTE sin discrepancia y
        // registrarla sigue sin decidirse con negocio.
        assertThat(corrida.acreditadas()).isZero();
        assertThat(saldo()).isEqualTo(800);
        assertThat(creditos()).isEqualTo(1);
        assertThat(estado(segunda)).isEqualTo("PENDIENTE");
    }

    /**
     * Noveno escenario, EXCEDE_SALDO_MAXIMO (decision C de Pablo, 2026-12-10): la recarga que dejaria el saldo por encima
     * del maximo se RECHAZA antes de cobrar, sin acreditacion parcial. El maximo de la prueba es SINTETICO (600.00 BOB):
     * el valor real lo da Pablo y todavia no lo dio (regla 97.5.4).
     */
    private RecargasConProveedor flujoConSaldoMaximo(String bob) {
        return FlujosDePrueba.recargas(
                banco,
                new bo.aportaya.nucleofinanciero.aplicacion.CotizarOperacion(
                        new FlujosDePrueba.TarifaGratuita(), Reloj.delSistema(), false),
                recargaConSaldoMaximo(
                        new bo.aportaya.nucleofinanciero.aplicacion.SaldoMaximoDeBilletera(bob, "150000.00")));
    }

    private void pedirConSaldoMaximo(RecargasConProveedor otroFlujo, String clave, String monto) {
        otroFlujo.solicitar(
                new SolicitudDeRecarga(
                        clave, cuenta, Dinero.de(monto, Moneda.BOB), Dinero.cero(Moneda.BOB), "QR", Optional.empty()),
                titular);
    }

    @Test
    @DisplayName(
            "Dada una recarga que dejaría el saldo por encima del máximo · Cuando se solicita · Entonces se rechaza AP-CU10-02 ANTES de cobrar: sin orden, sin pedirle nada al banco y sin acreditación parcial")
    void excedeElSaldoMaximo() {
        var tope = flujoConSaldoMaximo("600.00");
        // Correcto: 250 + 0 de saldo cabe bajo 600; el banco cobra y se acredita.
        UUID primera = pedir("esc-max-1", "250.00");
        banco.pagado(primera, "250.00");
        replica().consultar(sistema, 10);
        assertThat(saldo()).isEqualTo(250);
        int cobrosAntes = banco.cobrosSolicitados();
        int ordenesAntes = contar(
                "SELECT count(*)::int FROM nucleo_financiero.orden_recarga WHERE cuenta_billetera_id = ?", cuenta);

        // Invalido: 250 + 400 = 650 > 600. El rechazo sale ANTES de crear la orden y de hablar con el banco.
        assertThatThrownBy(() -> pedirConSaldoMaximo(tope, "esc-max-2", "400.00"))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU10-02"));
        assertThat(banco.cobrosSolicitados()).isEqualTo(cobrosAntes);
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.orden_recarga WHERE cuenta_billetera_id = ?",
                        cuenta))
                .isEqualTo(ordenesAntes);
        // Sin acreditacion parcial: ni "hasta el tope" (350) ni nada; el saldo sigue en 250 y hay un solo credito.
        assertThat(saldo()).isEqualTo(250);
        assertThat(creditos()).isEqualTo(1);

        // Limite: justo en el maximo (250 + 350 = 600) NO lo excede.
        assertThatCode(() -> pedirConSaldoMaximo(tope, "esc-max-3", "350.00")).doesNotThrowAnyException();
        // Limite: con esa orden pendiente y vigente, un centavo mas ya excede (lo prometido cuenta; sin esto, dos
        // recargas pedidas a la vez pasarian las dos y la segunda excederia al acreditarse).
        assertThatThrownBy(() -> pedirConSaldoMaximo(tope, "esc-max-4", "0.01"))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU10-02"));
        // Limite: reintentar la MISMA solicitud ya aceptada devuelve la misma orden y no vuelve a evaluar el tope.
        assertThatCode(() -> pedirConSaldoMaximo(tope, "esc-max-3", "350.00")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName(
            "Dado un banco que rechaza la recarga · Cuando corre la consulta · Entonces la orden pasa a RECHAZADA, sin saldo, y no se vuelve a consultar")
    void rechazado() {
        UUID orden = pedir("esc-rechazo", "50.00");
        banco.rechazado(orden, "50.00");

        replica().consultar(sistema, 10);

        assertThat(estado(orden)).isEqualTo("RECHAZADA");
        assertThat(saldo()).isZero();
        assertThat(replica().consultar(sistema, 10).consultadas()).isZero();
        assertThat(banco.consultas(orden)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un banco que responde con error 5xx · Cuando corre la consulta · Entonces no se acredita, la orden sigue PENDIENTE y se reintenta con espera")
    void errorDelBanco() {
        UUID orden = pedir("esc-5xx", "40.00");
        banco.revienta(orden);
        var replica = replica();

        var primera = replica.consultar(sistema, 10);

        assertThat(primera.fallidas()).isEqualTo(1);
        assertThat(estado(orden)).isEqualTo("PENDIENTE");
        assertThat(saldo()).isZero();
        assertThat(replica.consultar(sistema, 10).consultadas()).as("en espera").isZero();
        assertThat(banco.consultas(orden)).isEqualTo(1);
    }
}
