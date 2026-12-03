package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-19 segunda pasada · R19-07 (Media). P-16: «la cuota impaga pasa a EN_MORA y sigue el debido proceso», y el pacto
 * {@code aportes-garantia-cuota-en-mora} promete UN {@code aportes.cuota_en_mora} por cuota. Antes de esta correccion
 * cuatro caminos escribian {@code EN_MORA} sin aviso (pago parcial CU-21, reversa CU-14, reembolso CU-19 y compensacion
 * CU-21) y el trabajo diario ya no las veia. Adopta como criterio las dos caracterizaciones de la revisora
 * ({@code CU21R19SegundaPasadaOtrosCaminosTest}) y agrega los dos caminos que ella solo leyo. Postgres real, datos
 * sinteticos.
 *
 * <p>Tres niveles: <b>correcto</b> (cada camino → EN_MORA con un aviso), <b>limite</b> (dos caminos sobre la misma cuota,
 * o un pago parcial sobre una cuota ya avisada → sigue habiendo UN aviso), <b>invalido</b> (la publicacion falla → nada
 * queda: {@code CU21R19MoraPorOtrosCaminosRollbackTest}).
 */
class CU21R19MoraPorOtrosCaminosTest extends BaseDeReversaDeAporte {

    private static final String AVISO = "aportes.cuota_en_mora";

    private int vencerHoy() {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            var ctx = ContextoSesion.deSistema(
                    UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
            return new Datos(dsl)
                    .conContexto(
                            ctx, d -> BaseDeCalendario.mora(Reloj.delSistema()).alVencer(d, UUID.randomUUID()))
                    .size();
        });
    }

    private int rastrosDeMora(UUID obligacion) {
        return contar(
                "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = 'obligacion_aporte' AND entidad_id = ?"
                        + " AND accion = 'CAMBIO_ESTADO' AND valor_nuevo::text LIKE '%EN_MORA%'",
                obligacion);
    }

    private void reembolsarTodo(Caso c, String monto) {
        ContextoSesion soporte = contextoDe(fixtura.usuario());
        var solicitud = transaccion.execute(t -> reembolsoCU.solicitar(
                new EntradaReembolso(c.pago(), bob(monto), "DUPLICADO", "reemb-" + UUID.randomUUID()), soporte));
        ContextoSesion aprobador = contextoDe(fixtura.usuario());
        var ejecucion = transaccion.execute(t -> reembolsoCU.aprobar(solicitud.reembolsoId(), aprobador));
        assertThat(ejecucion.estadoObligacion()).isEqualTo("EN_MORA");
    }

    // ---------------------------------------------------------------- correcto: cada camino avisa una vez

    @Test
    @DisplayName(
            "R19-07 · Dada una cuota vencida y PAGADA · Cuando la reversa CU-14 le quita el pago · Entonces queda EN_MORA con UN aviso cuota_en_mora y su rastro, y el vencimiento diario no emite otro")
    void reversaDeVencidaAvisa() {
        Caso c = pagado("500.00", -10);
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");

        var salida = revertir(reverso(c.obligacion(), "500.00"));

        assertThat(salida.estadoDeLaObligacion()).contains("EN_MORA");
        assertThat(estadoDe(c.obligacion())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, c.obligacion())).isEqualTo(1);
        assertThat(rastrosDeMora(c.obligacion())).isEqualTo(1);
        assertThat(vencerHoy()).isZero();
        assertThat(eventos(AVISO, c.obligacion())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "R19-07 · Dada una cuota vencida que el trabajo diario todavia no paso · Cuando entra un pago PARCIAL (CU-21) · Entonces queda EN_MORA con UN aviso y el vencimiento diario no emite otro")
    void pagoParcialSobreVencidaAvisa() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        assertThat(estadoDe(o.id())).isEqualTo("PENDIENTE");

        var cobro = pagar(o.id(), contextoDe(usuario), "200.00");

        assertThat(cobro.estadoObligacion()).isEqualTo("EN_MORA");
        assertThat(estadoDe(o.id())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, o.id())).isEqualTo(1);
        assertThat(rastrosDeMora(o.id())).isEqualTo(1);
        assertThat(vencerHoy()).isZero();
        assertThat(eventos(AVISO, o.id())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "R19-07 · Dada una cuota vencida y PAGADA · Cuando se aprueba el reembolso CU-19 de ese pago · Entonces queda EN_MORA con UN aviso")
    void reembolsoDeVencidaAvisa() {
        Caso c = pagado("500.00", -10);

        reembolsarTodo(c, "500.00");

        assertThat(estadoDe(c.obligacion())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, c.obligacion())).isEqualTo(1);
        assertThat(rastrosDeMora(c.obligacion())).isEqualTo(1);
        assertThat(vencerHoy()).isZero();
    }

    @Test
    @DisplayName(
            "R19-07 · Dada una cuota vencida y PAGADA · Cuando nucleo avisa que el aporte no se aplico (compensacion CU-21) · Entonces queda EN_MORA con UN aviso")
    void compensacionDeVencidaAvisa() {
        Caso c = pagado("500.00", -10);

        var salida = compensar(aviso(c));

        assertThat(salida.estadoDeLaObligacion()).contains("EN_MORA");
        assertThat(estadoDe(c.obligacion())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, c.obligacion())).isEqualTo(1);
        assertThat(rastrosDeMora(c.obligacion())).isEqualTo(1);
        assertThat(vencerHoy()).isZero();
    }

    // ---------------------------------------------------------------- limite: dos caminos, un aviso

    @Test
    @DisplayName(
            "R19-07 limite · Dada una cuota que el vencimiento diario ya paso a EN_MORA y aviso · Cuando se paga entera y despues se revierte el pago · Entonces vuelve a EN_MORA y sigue habiendo UN solo aviso")
    void vencimientoPagoYReversaUnSoloAviso() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        assertThat(vencerHoy()).isGreaterThanOrEqualTo(1);
        assertThat(eventos(AVISO, o.id())).isEqualTo(1);

        pagar(o.id(), contextoDe(usuario), "500.00");
        assertThat(estadoDe(o.id())).isEqualTo("PAGADO");
        revertir(reverso(o.id(), "500.00"));

        assertThat(estadoDe(o.id())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, o.id())).isEqualTo(1);
        assertThat(rastrosDeMora(o.id())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "R19-07 limite · Dada una cuota vencida · Cuando entran dos pagos PARCIALES seguidos y despues corre el vencimiento · Entonces queda EN_MORA con UN solo aviso")
    void dosParcialesUnSoloAviso() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);

        pagar(o.id(), contextoDe(usuario), "100.00");
        pagar(o.id(), contextoDe(usuario), "100.00");
        vencerHoy();

        assertThat(estadoDe(o.id())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, o.id())).isEqualTo(1);
        assertThat(rastrosDeMora(o.id())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "R19-07 limite · Dada una cuota NO vencida · Cuando entra un pago parcial · Entonces queda PAGADO_PARCIAL y sin aviso (la gracia no termino)")
    void parcialSinVencerNoAvisa() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", 10);

        var cobro = pagar(o.id(), contextoDe(usuario), "200.00");

        assertThat(cobro.estadoObligacion()).isEqualTo("PAGADO_PARCIAL");
        assertThat(eventos(AVISO, o.id())).isZero();
    }

    @Test
    @DisplayName("R19-07 limite · Dada una cuota vencida · Cuando se paga entera · Entonces queda PAGADO y sin aviso")
    void pagoTotalDeVencidaNoAvisa() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);

        var cobro = pagar(o.id(), contextoDe(usuario), "500.00");

        assertThat(cobro.estadoObligacion()).isEqualTo("PAGADO");
        assertThat(eventos(AVISO, o.id())).isZero();
        assertThat(vencerHoy()).isZero();
    }
}
