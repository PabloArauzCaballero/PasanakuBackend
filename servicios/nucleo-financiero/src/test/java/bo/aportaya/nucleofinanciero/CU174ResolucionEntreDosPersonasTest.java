package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.AcreditarLoCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.CU174ResolverRecargaSinAcreditar;
import bo.aportaya.nucleofinanciero.aplicacion.CU174ResolverRecargaSinAcreditar.Accion;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga;
import bo.aportaya.nucleofinanciero.dominio.CobroRecibido.Estado;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.CobroQr;
import bo.aportaya.nucleofinanciero.infraestructura.BitacoraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RecargaSinAcreditarRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ResolucionDeRecargaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-174 · R-LIM-01 (dos personas no saltan un tope) y R-BIL-42: lo que Tesoreria decide sobre una recarga cobrada que no se pudo sumar al saldo. */
class CU174ResolucionEntreDosPersonasTest extends BaseDeRecargaSinAcreditar {

    private static final String MOTIVO = "Lo confirme con el extracto del banco de hoy";

    private CU174ResolverRecargaSinAcreditar cu174;

    @BeforeEach
    void armar() {
        cu174 = new CU174ResolverRecargaSinAcreditar(
                new Datos(dsl),
                new RecargaSinAcreditarRepositorio(),
                new ResolucionDeRecargaRepositorio(),
                new AcreditarLoCobrado(
                        new Datos(dsl),
                        new OrdenRecargaRepositorio(),
                        new CuentaBilleteraRepositorio(),
                        SaldoMaximoDePrueba.abono(),
                        recargaCU),
                new BitacoraRepositorio(),
                Reloj.delSistema());
    }

    private ContextoSesion tesoreria() {
        return ContextoSesion.de(
                fixtura.usuario(), "TESORERIA", new Traza(UUID.randomUUID().toString()));
    }

    /** Una vencida que el banco cobro por {@code cobrado} y no se pudo sumar. */
    private UUID sinAcreditar(UUID orden, String cobrado, OffsetDateTime cuando) {
        cobrada(orden, cobrado, cuando);
        assertThat(catchThrowable(() -> flujo.confirmar(orden, sistema))).isInstanceOf(ErrorDeNegocio.class);
        return (UUID) dsl.fetchValue(
                "SELECT id FROM nucleo_financiero.recarga_sin_acreditar WHERE orden_recarga_id = ?", orden);
    }

    private UUID proponer(UUID recarga, Accion accion, UUID clave, ContextoSesion quien) {
        return transaccion
                .execute(t -> cu174.proponer(recarga, accion, MOTIVO, clave, quien))
                .id();
    }

    private Throwable aprobar(UUID propuesta, ContextoSesion quien) {
        return catchThrowable(() -> transaccion.executeWithoutResult(t -> cu174.aprobar(propuesta, quien)));
    }

    private static String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    private void tope(String monto) {
        dslFixtura.execute(
                "UPDATE catalogo.limite_operativo_billetera SET monto_maximo = ?::numeric", new BigDecimal(monto));
    }

    @Test
    @DisplayName(
            "Dada una recarga que superaba un tope y ya no lo supera · Cuando una persona propone acreditarla y otra lo aprueba · Entonces entra al saldo y se deshace el asiento provisorio")
    void acreditarLaQueSuperabaUnTope() {
        UUID orden = vencida("200.00", Duration.ofHours(5));
        tope("100");
        BigDecimal antes = porAplicar();
        OffsetDateTime pago = ahora().minusHours(4);
        UUID recarga = sinAcreditar(orden, "200.00", pago);
        assertThat(porAplicar().subtract(antes)).isEqualByComparingTo("200.00");
        var ana = tesoreria();
        var beto = tesoreria();
        UUID clave = UUID.randomUUID();
        UUID propuesta = proponer(recarga, Accion.ACREDITAR, clave, ana);
        assertThat(proponer(recarga, Accion.ACREDITAR, clave, ana)).isEqualTo(propuesta);

        assertThat(codigo(aprobar(propuesta, ana))).as("la misma persona").isEqualTo("AP-CU174-03");
        assertThat(codigo(aprobar(propuesta, beto)))
                .as("dos personas no saltan un tope")
                .isEqualTo("AP-CU174-04");
        assertThat(saldo()).isZero();
        assertThat(porAplicar().subtract(antes)).isEqualByComparingTo("200.00");

        tope("1000");
        assertThat(aprobar(propuesta, beto)).isNull();

        assertThat(saldo()).isEqualTo(200);
        assertThat(estado(orden)).isEqualTo("ACREDITADA");
        assertThat(registrado(orden)).isEqualTo("LIMITE_SUPERADO|200.00|ACREDITADA");
        assertThat(porAplicar()).isEqualByComparingTo(antes);
        assertThat(dsl.fetchValue(
                        """
                        SELECT count(*) FROM nucleo_financiero.transaccion_billetera t
                          JOIN nucleo_financiero.recarga_sin_acreditar r ON r.transaccion_id = t.id
                         WHERE r.id = ? AND t.ocurrida_en = ?::timestamptz""",
                        recarga,
                        pago))
                .isEqualTo(1L);
        assertThat(codigo(aprobar(propuesta, tesoreria()))).isEqualTo("AP-CU174-02");
        flujo.confirmar(orden, sistema);
        assertThat(saldo()).as("repetir la confirmacion no suma otra vez").isEqualTo(200);
        assertThat(contar("SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id = ?", recarga))
                .as("la propuesta y la aprobacion")
                .isEqualTo(2);
    }

    @Test
    @DisplayName("cuadre: acreditado por otro importe, la orden sigue pendiente y ya no ofrece el QR")
    void acreditadoPorOtroImporteSinQr() {
        UUID orden = pedir("200.00");
        transaccion.executeWithoutResult(
                t -> new OrdenRecargaRepositorio().guardarQr(dsl, orden, new CobroQr("QR-SINTETICO-2", "PRUEBA")));
        UUID recarga = sinAcreditar(orden, "150.00", ahora());
        assertThat(aprobar(proponer(recarga, Accion.ACREDITAR, UUID.randomUUID(), tesoreria()), tesoreria()))
                .isNull();

        var consultar = new ConsultarRecarga(
                new Datos(dsl),
                new OrdenRecargaRepositorio(),
                new CuentaBilleteraRepositorio(),
                new RecargaSinAcreditarRepositorio());
        var vista = transaccion.execute(t -> consultar.ver(orden, titular));

        assertThat(vista.estado()).isEqualTo("PENDIENTE");
        assertThat(vista.cobro()).hasValueSatisfying(c -> assertThat(c.estado()).isEqualTo(Estado.ACREDITADO));
        assertThat(vista.qr()).isEmpty();
    }

    @Test
    @DisplayName("cuadre: un cobro por otro importe entra tal cual y la orden no se da por pagada")
    void acreditarOtroImporte() {
        UUID orden = vencida("200.00", Duration.ofHours(5));
        BigDecimal antes = porAplicar();
        UUID recarga = sinAcreditar(orden, "150.00", ahora().minusHours(4));

        assertThat(aprobar(proponer(recarga, Accion.ACREDITAR, UUID.randomUUID(), tesoreria()), tesoreria()))
                .isNull();

        assertThat(saldo()).isEqualTo(150);
        assertThat(estado(orden)).isEqualTo("EXPIRADA");
        assertThat(porAplicar()).isEqualByComparingTo(antes);
    }

    @Test
    @DisplayName("compensa: el segundo pago de una recarga ya acreditada se suma una sola vez")
    void acreditarElSegundoPago() {
        UUID orden = pedir("80.00");
        cobrada(orden, "80.00", ahora());
        flujo.confirmar(orden, titular);
        UUID recarga = sinAcreditar(orden, "80.00", ahora());

        assertThat(aprobar(proponer(recarga, Accion.ACREDITAR, UUID.randomUUID(), tesoreria()), tesoreria()))
                .isNull();

        assertThat(saldo()).isEqualTo(160);
    }

    @Test
    @DisplayName(
            "Dada una recarga sin acreditar que el banco nunca cobró · Cuando dos personas lo confirman · Entonces se deshace su asiento y el saldo no cambia")
    void anular() {
        UUID orden = vencida("200.00", Duration.ofHours(5));
        BigDecimal antes = porAplicar();
        UUID recarga = sinAcreditar(orden, "150.00", ahora().minusHours(4));

        assertThat(aprobar(proponer(recarga, Accion.ANULAR, UUID.randomUUID(), tesoreria()), tesoreria()))
                .isNull();

        assertThat(saldo()).isZero();
        assertThat(registrado(orden)).isEqualTo("IMPORTE_DISTINTO|150.00|ANULADA");
        assertThat(porAplicar()).isEqualByComparingTo(antes);
    }

    @Test
    @DisplayName("rechaza una segunda propuesta sin revisar, y la rechazada deja proponer otra vez")
    void unaPropuestaALaVez() {
        UUID recarga = sinAcreditar(vencida("200.00", Duration.ofHours(5)), "150.00", ahora());
        UUID primera = proponer(recarga, Accion.ANULAR, UUID.randomUUID(), tesoreria());

        assertThat(codigo(catchThrowable(() -> proponer(recarga, Accion.ACREDITAR, UUID.randomUUID(), tesoreria()))))
                .isEqualTo("AP-CU174-02");
        assertThat(codigo(catchThrowable(
                        () -> proponer(UUID.randomUUID(), Accion.ANULAR, UUID.randomUUID(), tesoreria()))))
                .isEqualTo("AP-CU174-01");
        var bandeja = transaccion.execute(t -> cu174.listar("PENDIENTE", Optional.empty(), 100, tesoreria()));
        assertThat(bandeja)
                .filteredOn(e -> e.recarga().id().equals(recarga))
                .singleElement()
                .satisfies(e -> assertThat(e.propuesta().orElseThrow().id()).isEqualTo(primera));

        transaccion.executeWithoutResult(t -> cu174.rechazar(primera, "El extracto si la muestra", tesoreria()));
        assertThat(aprobar(proponer(recarga, Accion.ACREDITAR, UUID.randomUUID(), tesoreria()), tesoreria()))
                .isNull();
        assertThat(saldo()).isEqualTo(150);
    }

    @Test
    @DisplayName("rechaza en la base editar lo recibido, borrarlo o que la misma persona apruebe")
    void laBaseTambienLoExige() {
        UUID recarga = sinAcreditar(vencida("200.00", Duration.ofHours(5)), "150.00", ahora());
        UUID propuesta = proponer(recarga, Accion.ANULAR, UUID.randomUUID(), tesoreria());

        assertThat(rechazo("UPDATE nucleo_financiero.recarga_sin_acreditar SET monto = 1 WHERE id = ?", recarga))
                .contains("R-BIL-42");
        assertThat(rechazo("DELETE FROM nucleo_financiero.recarga_sin_acreditar WHERE id = ?", recarga))
                .contains("R-BIL-42");
        assertThat(rechazo(
                        """
                        UPDATE nucleo_financiero.resolucion_recarga_sin_acreditar
                           SET estado = 'APROBADA', revisada_por = propuesta_por, revisada_en = now() WHERE id = ?""",
                        propuesta))
                .contains("ck_resolucion_recarga_cuatro_ojos");
    }

    private String rechazo(String sql, UUID id) {
        return String.valueOf(catchThrowable(() -> dslFixtura.execute(sql, id)));
    }
}
