package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.ConfirmacionDePago;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoDeLaPersona;
import bo.aportaya.aportes.aplicacion.PertenenciaDelParticipante;
import bo.aportaya.aportes.dominio.SegundoFactorDePago;
import bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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

    @Test
    @DisplayName(
            "cuadre · en la espera tras recuperar la clave, lo encendido antes se sigue cobrando; encender otro grupo no vale y ahí no se cobra")
    void enLaEsperaSoloLoDeAntes() {
        UUID persona = fixtura.usuario();
        var deAntes = encendida(persona, 0);
        var otro = encendida(persona, 0);
        fijar(otro.participanteId(), false, persona);
        var tx = transaccion.getTransactionManager();
        var datos = new Datos(dsl);
        var preferencia = new PagoAutomaticoDeLaPersona(
                datos,
                new PagoAutomaticoRepositorio(),
                new PertenenciaDelParticipante(
                        datos,
                        tx,
                        new EstadoDelParticipanteRepositorio(),
                        new ObligacionRepositorio(),
                        new PagoRepositorio(),
                        (participante, periodo) -> Optional.of(new HechosDeGrupos.Admisibilidad(true, true))),
                grupos,
                tx,
                new ConfirmacionDePago(
                        (usuario, evidencia, acto) -> Optional.of(new SegundoFactorDePago.Confirmacion(
                                Instant.now().plusSeconds(60), Optional.of(Instant.now()))),
                        true,
                        new SimpleMeterRegistry()));

        assertThatThrownBy(() -> preferencia.fijar(
                        otro.participanteId(),
                        true,
                        Optional.of(new ConfirmacionDePago.Presentada(UUID.randomUUID(), "vale")),
                        contextoDe(persona)))
                .hasMessageContaining("no vale");

        assertThat(correr().pedidas()).isEqualTo(1);
        assertThat(pagos(deAntes.id())).isEqualTo(1);
        assertThat(pagos(otro.id())).isZero();
    }
}
