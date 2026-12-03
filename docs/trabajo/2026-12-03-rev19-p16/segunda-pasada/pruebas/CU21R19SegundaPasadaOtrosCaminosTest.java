package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-19, segunda pasada. P-16 dice «la cuota impaga pasa a EN_MORA y sigue el debido proceso», y el pacto
 * aportes-garantia-cuota-en-mora promete «cada cuota ... pasa a EN_MORA UNA vez y aportes publica aportes.cuota_en_mora».
 * Estas pruebas buscan caminos por los que una cuota llega a EN_MORA SIN ese aviso. Son de caracterizacion: afirman lo
 * que el sistema hace hoy. Postgres real, datos sinteticos.
 */
class CU21R19SegundaPasadaOtrosCaminosTest extends BaseDeReversaDeAporte {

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

    @Test
    @DisplayName(
            "REV19b · la reversa (CU-14) del pago de una cuota ya vencida la deja EN_MORA sin aportes.cuota_en_mora, y el vencimiento diario ya no la ve")
    void reversaDeVencidaQuedaEnMoraSinAviso() {
        Caso c = pagado("500.00", -10);
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        revertir(reverso(c.obligacion(), "500.00"));
        assertThat(estadoDe(c.obligacion())).isEqualTo("EN_MORA");
        assertThat(vencerHoy()).isZero();
        assertThat(eventos("aportes.cuota_en_mora", c.obligacion())).isZero();
        System.out.println("REV19b REVERSA | cuota PAGADO -> " + estadoDe(c.obligacion())
                + " | avisos cuota_en_mora=" + eventos("aportes.cuota_en_mora", c.obligacion())
                + " | vencimiento diario la ve: no");
    }

    @Test
    @DisplayName(
            "REV19b · un pago PARCIAL (CU-21) sobre una cuota vencida que el trabajo diario todavia no paso la deja EN_MORA sin aviso, y el vencimiento ya no la ve")
    void pagoParcialSobreVencidaQuedaEnMoraSinAviso() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        assertThat(estadoDe(o.id())).isEqualTo("PENDIENTE");
        pagar(o.id(), contextoDe(usuario), "200.00");
        assertThat(estadoDe(o.id())).isEqualTo("EN_MORA");
        assertThat(vencerHoy()).isZero();
        assertThat(eventos("aportes.cuota_en_mora", o.id())).isZero();
        System.out.println("REV19b PARCIAL | cuota PENDIENTE vencida + pago 200 -> " + estadoDe(o.id())
                + " | avisos cuota_en_mora=" + eventos("aportes.cuota_en_mora", o.id()));
    }

    @Test
    @DisplayName(
            "REV19b · control: la cuota vencida e impaga sin otro movimiento SI recibe su aviso del vencimiento diario")
    void control() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        assertThat(vencerHoy()).isGreaterThanOrEqualTo(1);
        assertThat(estadoDe(o.id())).isEqualTo("EN_MORA");
        assertThat(eventos("aportes.cuota_en_mora", o.id())).isEqualTo(1);
    }
}
