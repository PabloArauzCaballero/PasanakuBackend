package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.FixturaDeAportes.Obligacion;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21CompensarAporte;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.aplicacion.DevolucionDeUnPago;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.MoraDeCuotasVencidas;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer.Resultado;
import bo.aportaya.aportes.dominio.PasarelaDePagos;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** A quien no se le cobra solo. */
class CU21PagoAutomaticoRechazosTest extends BaseDePagoAutomatico {

    @Test
    @DisplayName("rechaza · la participación cambió de manos: a la persona nueva, que no lo confirmó, no se le cobra")
    void cambioDeManos() {
        var o = encendida(fixtura.usuario(), 0);
        grupos.titularDe.put(o.participanteId(), fixtura.usuario());

        var r = correr();

        assertThat(r.pedidas()).isZero();
        assertThat(r.noCorresponde()).isEqualTo(1);
        assertThat(pagos(o.id())).isZero();
    }

    @Test
    @DisplayName(
            "rechaza · límite · apagado, encendido antes de saber quién, que todavía no vence, o ya en mora: no se cobra")
    void soloLasQueCorresponden() {
        UUID persona = fixtura.usuario();
        var apagada = encendida(persona, 0);
        fijar(apagada.participanteId(), false, persona);
        var sinPersona = encendida(persona, 0);
        dslFixtura.execute(
                "UPDATE aportes.preferencia_pago_automatico SET encendido_por = NULL WHERE participante_id = ?",
                sinPersona.participanteId());
        var futura = encendida(persona, 3);
        var enMora = encendida(persona, -30);
        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET estado = 'EN_MORA' WHERE id = ?", enMora.id());

        assertThat(correr().pedidas()).isZero();
        for (var o : List.of(apagada, sinPersona, futura, enMora)) {
            assertThat(pagos(o.id())).isZero();
        }
    }

    @Test
    @DisplayName(
            "rechaza · inválido · grupos no contesta, falla, o el período cerró: no se cobra, y la siguiente corrida lo retoma")
    void gruposNoContesta() {
        var o = encendida(fixtura.usuario(), 0);
        grupos.mudo = true;
        assertThat(correr().sinDatos()).isEqualTo(1);
        grupos.mudo = false;
        grupos.explota = true;
        assertThat(correr().fallidas()).isEqualTo(1);
        grupos.explota = false;
        grupos.abierto = false;
        assertThat(correr().noCorresponde()).isEqualTo(1);
        assertThat(pagos(o.id())).isZero();

        grupos.abierto = true;
        assertThat(correr().pedidas()).isEqualTo(1);
    }
}
}
