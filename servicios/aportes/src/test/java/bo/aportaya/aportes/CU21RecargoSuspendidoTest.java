package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.RegistrarAccesoParaRecargo;
import bo.aportaya.aportes.dominio.CambioDeAcceso;
import bo.aportaya.aportes.dominio.CambioDeAcceso.Acceso;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** R-GRP-26 · una cuota que vence con la cuenta suspendida no suma recargo; la cuota vence igual. */
class CU21RecargoSuspendidoTest extends BaseDeAportes {

    @Autowired
    private RegistrarAccesoParaRecargo accesos;

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Una cuota de 500 vencida hace diez dias, con politica de 3 %. */
    private UUID cuotaVencida(UUID usuario) {
        var obligacion = fixtura.obligacion(usuario, "500.00", -10);
        fixtura.politicaDeMora(obligacion.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET titular_usuario_id = ? WHERE id = ?", usuario, obligacion.id());
        return obligacion.id();
    }

    private CambioDeAcceso cambio(UUID usuario, Acceso acceso, int haceDias) {
        return new CambioDeAcceso(
                UUID.randomUUID(),
                UUID.randomUUID(),
                usuario,
                acceso,
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(haceDias));
    }

    private int recargosDe(UUID obligacion) {
        transaccion.execute(t -> cobroCU.generarRecargos(contextoDe(fixtura.usuario())));
        return contar(
                "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE obligacion_origen_id = ?", obligacion);
    }

    @Test
    @DisplayName("Dada una cuenta suspendida o bloqueada · Cuando corre el recargo · Entonces la cuota vence sin recargo")
    void suspendidaNoSumaRecargo() {
        for (Acceso acceso : new Acceso[] {Acceso.RESTRINGIDO, Acceso.NINGUNO}) {
            UUID usuario = fixtura.usuario();
            UUID obligacion = cuotaVencida(usuario);
            accesos.registrar(cambio(usuario, acceso, 20));

            assertThat(recargosDe(obligacion)).as(acceso.name()).isZero();
        }
    }

    @Test
    @DisplayName("limite: suspendida antes del vencimiento y de vuelta hoy · ningun dia de atraso cuenta todavia")
    void vuelveHoy() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        accesos.registrar(cambio(usuario, Acceso.RESTRINGIDO, 20));
        accesos.registrar(cambio(usuario, Acceso.COMPLETO, 0));

        assertThat(recargosDe(obligacion)).isZero();
    }

    @Test
    @DisplayName("limite: volvio hace dias · el atraso posterior si suma, una sola vez")
    void trasVolverSuma() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        accesos.registrar(cambio(usuario, Acceso.RESTRINGIDO, 20));
        accesos.registrar(cambio(usuario, Acceso.COMPLETO, 4));

        assertThat(recargosDe(obligacion)).isEqualTo(1);
        assertThat(recargosDe(obligacion)).isEqualTo(1);
    }

    @Test
    @DisplayName("el aviso repetido se anota una vez, y uno viejo que llega tarde no pisa al mas nuevo")
    void repetidoYDesordenado() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        var volvio = cambio(usuario, Acceso.COMPLETO, 8);

        assertThat(accesos.registrar(volvio)).isTrue();
        assertThat(accesos.registrar(volvio)).isFalse();
        accesos.registrar(cambio(usuario, Acceso.RESTRINGIDO, 20));

        assertThat(recargosDe(obligacion)).isEqualTo(1);
    }
}
