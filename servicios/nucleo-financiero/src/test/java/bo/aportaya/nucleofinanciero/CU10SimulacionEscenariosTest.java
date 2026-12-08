package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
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
 * PAGADO_VENCIDO, EXCEDE_SALDO_MAXIMO (hoy es el limite de recarga del periodo, ver su prueba), RECHAZADO,
 * ERROR_BANCO.
 */
class CU10SimulacionEscenariosTest extends BaseDeBilletera {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000013");

    private UUID cuenta;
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

    private int saldo() {
        return contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id=?", cuenta);
    }

    private int creditos() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id=? AND sentido='CREDITO'",
                cuenta);
    }

    private String estado(UUID orden) {
        return (String) dsl.fetchOne("SELECT estado FROM nucleo_financiero.orden_recarga WHERE id=?", orden)
                .get(0);
    }

    private int discrepancias(UUID orden, String tipo) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.discrepancia_proveedor WHERE referencia_id=? AND tipo=?",
                orden,
                tipo);
    }

    private int eventos(UUID orden, String tipo) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE agregado_id=? AND tipo=?",
                orden,
                "nucleo_financiero." + tipo);
    }

    @Test
    @DisplayName("PAGADO (correcto) · el Sistema acredita una vez, con asiento espejo, y avisa recarga_acreditada")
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
            "PAGADO_DOS_VECES (límite) · el banco informa dos veces y la consulta corre en paralelo (dos réplicas y tesorería): un solo movimiento")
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
    @DisplayName("PAGADO_AL_LIMITE (límite) · el banco cobró 1 s antes del vencimiento: se acredita")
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
            "SIN_RESPUESTA (límite) · el banco no responde: sigue PENDIENTE, se reintenta con espera y después se acredita una vez")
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
            "MONTO_DISTINTO (inválido) · el banco cobró otro importe: discrepancia, sin acreditar (U3), con una alerta")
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
    @DisplayName("PAGADO_VENCIDO (inválido) · el banco cobró después del vencimiento: discrepancia, sin acreditar (U3)")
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
            "PAGADO_VENCIDO (inválido) · la orden ya expiró y tesorería fuerza la consulta: discrepancia, sin acreditar")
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
            "EXCEDE_SALDO_MAXIMO (inválido) · el pago pasa el límite de recarga del periodo: no se acredita, el saldo queda y la corrida sigue")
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

        // Nada se mueve y el trabajo no se cae. OJO (U3, A MEDIAS en el plan): hoy esta orden queda PENDIENTE sin
        // discrepancia; falta decidir con negocio que es «saldo maximo» (no hay parametro) y registrar el problema.
        assertThat(corrida.acreditadas()).isZero();
        assertThat(saldo()).isEqualTo(800);
        assertThat(creditos()).isEqualTo(1);
        assertThat(estado(segunda)).isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName(
            "RECHAZADO (inválido) · el banco rechaza: la orden pasa a RECHAZADA, sin saldo, y no se vuelve a consultar")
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
            "ERROR_BANCO (inválido) · el banco responde 5xx: no acredita, la orden sigue PENDIENTE y se reintenta con espera")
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
