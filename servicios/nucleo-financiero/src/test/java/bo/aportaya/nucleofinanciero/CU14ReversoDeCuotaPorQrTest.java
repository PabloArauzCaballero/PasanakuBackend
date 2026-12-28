package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.SalidaReverso;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-14 · Reversar una cuota pagada por QR: la plata queda en el saldo de la persona y no en la custodia (R3). */
class CU14ReversoDeCuotaPorQrTest extends BaseDeAportes {

    private static final String QR = "QR_INTEROPERABLE";
    private static final String MOTIVO = "La pasarela confirmo el pago de otra persona";

    @BeforeEach
    void cotizacion() {
        fixtura.tipoDeCambioDeHoy();
    }

    private UUID solicitar(UUID transaccionId) {
        var pide = operadorDe(fixtura.usuario());
        return transaccion
                .execute(t -> reversoCU.solicitar(
                        new EntradaReverso(UUID.randomUUID().toString(), transaccionId, "ERROR_OPERATIVO", MOTIVO),
                        reversoCU.porComprobar(transaccionId, pide),
                        pide))
                .solicitudId();
    }

    private SalidaReverso autorizar(UUID solicitudId) {
        var autoriza = operadorDe(fixtura.usuario());
        return transaccion.execute(t -> {
            UUID original = reversoCU.verSolicitud(solicitudId, autoriza).transaccionOriginalId();
            return reversoCU.autorizar(solicitudId, reversoCU.porComprobar(original, autoriza), autoriza);
        });
    }

    private static BigDecimal mayor(String codigo) {
        return (BigDecimal)
                dsl.fetchValue("SELECT saldo FROM nucleo_financiero.cuenta_contable WHERE codigo = ?", codigo);
    }

    @Test
    @DisplayName("cuadre: el reverso devuelve la cuota al saldo de la persona, y mayor y billeteras dicen lo mismo")
    void vuelveALaPersona() {
        var a = aporte("1000.00");
        BigDecimal puenteAntes = saldoDelLibro(puente);
        BigDecimal custodiaAntes = mayor(FixturaDeEspejo.actual().codigoCustodia());
        BigDecimal personasAntes = mayor(MAPEO.get("SALDO_USUARIOS.BOB"));
        BigDecimal gruposAntes = mayor(MAPEO.get("SALDO_GRUPOS.BOB"));
        var cobro = procesar(cobrado(a, "500.00", "BOB", QR));

        var reverso = autorizar(solicitar(cobro.transaccionId().orElseThrow()));

        assertThat(reverso.generaObligacionDeRestitucion()).isFalse();
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("1500.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        // La plata entro al banco y sigue ahi: ahora se la debemos a la persona y no al grupo.
        assertThat(saldoDelLibro(puente).subtract(puenteAntes)).isEqualByComparingTo("-500.00");
        assertThat(mayor(FixturaDeEspejo.actual().codigoCustodia()).subtract(custodiaAntes))
                .isEqualByComparingTo("500.00");
        assertThat(mayor(MAPEO.get("SALDO_USUARIOS.BOB")).subtract(personasAntes))
                .isEqualByComparingTo("500.00");
        assertThat(mayor(MAPEO.get("SALDO_GRUPOS.BOB")).subtract(gruposAntes)).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("reintento: pedir o autorizar otra vez el mismo reverso no devuelve la plata dos veces")
    void unaSolaVez() {
        var a = aporte("0.00");
        UUID cobro = procesar(cobrado(a, "500.00", "BOB", QR)).transaccionId().orElseThrow();
        UUID solicitud = solicitar(cobro);
        autorizar(solicitud);

        assertThatThrownBy(() -> autorizar(solicitud)).hasMessageContaining("ya fue resuelta");
        assertThatThrownBy(() -> solicitar(cobro)).hasMessageContaining("ya fue reversada");
        // Lo que entro a la persona no se deshace: quedaria plata sin dueño en la custodia.
        UUID haberDeLaPersona = dslFixtura
                .fetchOne(
                        "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?",
                        "reverso-de-cuota-por-qr:" + cobro)
                .get(0, UUID.class);
        assertThatThrownBy(() -> solicitar(haberDeLaPersona)).hasMessageContaining("viene de un reverso");
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("500.00");
    }

    @Test
    @DisplayName("compensa: si el grupo ya gasto la cuota no se mueve nada y queda la restitucion pendiente")
    void grupoSinPlata() {
        var a = aporte("0.00");
        UUID cobro = procesar(cobrado(a, "500.00", "BOB", QR)).transaccionId().orElseThrow();
        gastar(a.billeteraDelGrupo(), "300.00");

        assertThat(autorizar(solicitar(cobro)).generaObligacionDeRestitucion()).isTrue();

        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("200.00");
    }

    @Test
    @DisplayName(
            "rechaza el reverso si la persona no tiene una billetera activa: no se mueve nada y se puede reintentar")
    void sinBilleteraActiva() {
        var a = aporte("0.00");
        UUID cobro = procesar(cobrado(a, "500.00", "BOB", QR)).transaccionId().orElseThrow();
        UUID solicitud = solicitar(cobro);
        estado(a.billetera(), "CONGELADA");

        assertThatThrownBy(() -> autorizar(solicitud))
                .extracting("codigo.valor")
                .isEqualTo("AP-CU14-14");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("500.00");

        estado(a.billetera(), "ACTIVA");
        autorizar(solicitud);
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("500.00");
    }

    @Test
    @DisplayName("cuadre: una cuota pagada desde la billetera se reversa como siempre, sin una segunda devolucion")
    void desdeLaBilletera() {
        var a = aporte("1000.00");
        UUID cobro = procesar(cobrado(a, "500.00", "BOB", "BILLETERA_MOVIL"))
                .transaccionId()
                .orElseThrow();

        autorizar(solicitar(cobro));

        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("1000.00");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera
                         WHERE tipo = 'DEVOLUCION' AND origen_id = ?
                        """,
                        a.obligacion()))
                .isZero();
    }

    private static void estado(UUID billetera, String estado) {
        dslFixtura.execute("UPDATE nucleo_financiero.cuenta_billetera SET estado = ? WHERE id = ?", estado, billetera);
    }

    private static void gastar(UUID billetera, String monto) {
        transaccion.executeWithoutResult(t -> {
            bo.aportaya.plataforma.dominio.Dinero cuanto =
                    bo.aportaya.plataforma.dominio.Dinero.de(monto, bo.aportaya.plataforma.dominio.Moneda.BOB);
            libroReal.registrar(
                    dsl,
                    "AJUSTE_OPERATIVO",
                    "AJUSTE",
                    UUID.randomUUID(),
                    "BATCH",
                    cuanto,
                    "gasto-" + UUID.randomUUID(),
                    java.util.Optional.empty(),
                    java.util.List.of(
                            bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata.debito(
                                    billetera, cuanto, "gasto del grupo"),
                            bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata.credito(
                                    puente, cuanto, "gasto del grupo")),
                    java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC));
        });
    }
}
