package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.entregas.aplicacion.DesembolsoAutomatico.Resultado;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S2.M1 · los niveles LIMITE e INVALIDO de la maquina de estados de la entrega sin pasos humanos (el camino feliz y
 * el doble disparo estan en {@link CU133DesembolsoAutomaticoTest}). Base real; aportes, la medida de identidad y el
 * proveedor de las ordenes son dobles declarados (regla 65). Ninguno de estos casos desembolsa: el dinero no sale si
 * la cuenta no es apta, el recaudo no esta completo, hay una medida o una validacion sin resolver.
 */
class CU133DesembolsoAutomaticoRechazosTest extends BaseDeSagaAutomatica {

    @Test
    @DisplayName(
            "invalido (91.3.3): sin cuenta verificada, o solo con la verificada de OTRA persona, no se desembolsa a nadie")
    void sinCuentaVerificadaDelBeneficiario() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        // Una cuenta del beneficiario sin verificar y una VERIFICADA pero de otro usuario: ninguna sirve.
        transaccion.execute(t -> cuentaCU.registrar(
                new bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro(
                        "AHORRO", "Banco de Prueba", "4012345678", NOMBRE, DOCUMENTO, NOMBRE, DOCUMENTO, "BOB"),
                c.ctx()));
        var otro = fixtura.usuario();
        var ajena = transaccion.execute(t -> cuentaCU.registrar(
                new bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro(
                        "AHORRO", "Banco de Prueba", "4012345678", NOMBRE, DOCUMENTO, NOMBRE, DOCUMENTO, "BOB"),
                contextoDe(otro)));
        fixtura.verificadaPorElVerificador(ajena.cuentaId());
        fixtura.fueraDeEnfriamiento(ajena.cuentaId());

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(EntregaAutomatica.Resultado.ESPERA_DESTINO);

        assertThat(ordenes(c)).isZero();
        assertThat(estadoDeLaEntrega(c)).isEqualTo("PROGRAMADA");
        assertThat(estadoDeLaSaga(c)).isEqualTo("INICIADA");
    }

    @Test
    @DisplayName(
            "invalido (91.3): recaudo insuficiente = no avanza; el recaudo vuelve a estar completo y un aviso nuevo reabre la saga y ordena")
    void recaudoInsuficienteNoAvanza() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        UUID cuenta = cuentaDelBeneficiario(c, false);
        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(EntregaAutomatica.Resultado.ESPERA_DESTINO);
        // Entre el fondeo y la orden una reversa devuelve cuotas a pendiente: aportes informa faltante 1.000.
        aportesConfirma(c, "5000.00");
        fixtura.fueraDeEnfriamiento(cuenta);

        assertThat(automatica.avanzar(c.e().periodoId())).isEqualTo(EntregaAutomatica.Resultado.SIN_RECAUDO);

        System.out.println("EVIDENCIA recaudo insuficiente · ordenes=" + ordenes(c) + " saga=" + estadoDeLaSaga(c));
        assertThat(ordenes(c)).isZero();
        assertThat(estadoDeLaSaga(c)).isEqualTo("EN_CURSO");
        assertThat(eventos("entregas.desembolso_ordenado", UUID.randomUUID())).isZero();

        aportesConfirma(c, "6000.00");
        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(EntregaAutomatica.Resultado.ORDENADA);
        assertThat(ordenes(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("invalido: aportes no contesta justo al emitir: no se ordena el pago y el paso se reintenta")
    void aportesCaidoAlEmitir() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        UUID cuenta = cuentaDelBeneficiario(c, false);
        automatica.recibir(aviso(c, "COMPLETO"));
        fixtura.fueraDeEnfriamiento(cuenta);
        aportesDoble.seCae();

        assertThat(paso(c)).isEqualTo(Resultado.ESPERA_APORTES);

        assertThat(ordenes(c)).isZero();
        aportesConfirma(c, "6000.00");
        assertThat(paso(c)).isEqualTo(Resultado.ORDENADA);
    }

    @Test
    @DisplayName("invalido: una medida vigente sobre el beneficiario retiene el pago: ni se autoriza ni se ordena")
    void medidaVigenteRetiene() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, true);
        medidaVigente.set(true);

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(EntregaAutomatica.Resultado.ESPERA_DESTINO);
        assertThat(ordenes(c)).isZero();
        assertThat(estadoDeLaEntrega(c)).isEqualTo("PROGRAMADA");

        medidaVigente.set(false);
        assertThat(automatica.barrer(Duration.ofMinutes(-1), 10)).isEqualTo(1);
        assertThat(ordenes(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("invalido: sin proveedor elegido (DECISION_REQUIRED) la orden espera y no se autoriza nada")
    void sinProveedorElegido() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, true);
        proveedorElegido = java.util.Optional.empty();

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(EntregaAutomatica.Resultado.ESPERA_DESTINO);
        assertThat(ordenes(c)).isZero();
        assertThat(estadoDeLaEntrega(c)).isEqualTo("PROGRAMADA");
    }

    @Test
    @DisplayName("invalido: una validacion bloqueante sin resolver frena la autorizacion; resuelta, la saga sigue sola")
    void validacionBloqueanteFrena() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        UUID cuenta = cuentaDelBeneficiario(c, false);
        automatica.recibir(aviso(c, "COMPLETO"));
        fixtura.fueraDeEnfriamiento(cuenta);
        UUID regla = fixtura.regla("REGLA-" + UUID.randomUUID().toString().substring(0, 6), true);
        UUID validacion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO entregas.validacion_pre_entrega
                    (id, entrega_id, regla_id, resultado, valor_esperado, valor_obtenido, es_bloqueante)
                VALUES (?, ?, ?, 'RECHAZADA', 'sin mora', 'con mora', true)""",
                validacion,
                entregaDe(c),
                regla);

        assertThat(paso(c)).isEqualTo(Resultado.ESPERA_VALIDACION);
        assertThat(ordenes(c)).isZero();
        assertThat(estadoDeLaEntrega(c)).isEqualTo("PROGRAMADA");

        dslFixtura.execute(
                "UPDATE entregas.validacion_pre_entrega SET resultado = 'APROBADA' WHERE id = ?", validacion);
        assertThat(paso(c)).isEqualTo(Resultado.ORDENADA);
    }

    @Test
    @DisplayName("invalido: los pasos de sistema los rechaza una sesion humana, y la emision humana rechaza al sistema")
    void soloElActorDeSistema() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, true);
        automatica.recibir(aviso(c, "COMPLETO"));
        UUID entrega = entregaDe(c);
        var operador = deOperador();
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));

        assertThatThrownBy(() -> transaccion.execute(t -> entregaCU.autorizarPorSistema(entrega, operador)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> desembolsoCU.emitirPorSistema(
                        new CU28EmitirDesembolso.EntradaOrden(
                                entrega, UUID.randomUUID(), UUID.randomUUID(), "g", "k", false, null),
                        operador))
                .isInstanceOf(IllegalArgumentException.class);
        // El camino humano sigue pidiendo una sesion de operador: la de sistema no entra por ahi (403 AP-CU28-14).
        assertThatThrownBy(() -> transaccion.execute(t -> desembolsoCU.emitir(
                        new CU28EmitirDesembolso.EntradaOrden(
                                entrega, UUID.randomUUID(), UUID.randomUUID(), "g", "k2", false, null),
                        sistema)))
                .hasMessageContaining("firma es de un operador");
    }
}
