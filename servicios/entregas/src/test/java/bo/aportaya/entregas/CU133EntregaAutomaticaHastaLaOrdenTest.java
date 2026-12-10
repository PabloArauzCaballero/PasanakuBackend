package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.EntregaAutomatica;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica.Resultado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S2.M1 · la saga de entrega automatica llega hasta la orden de desembolso, sin persona (contra PostgreSQL real; aportes y el
 * proveedor son dobles declarados, regla 65). Tres niveles: correcto (la saga fondea, autoriza, emite y termina COMPLETADA),
 * limite (sin cuenta verificada la saga ESPERA; el barrido la termina con UNA sola orden), invalido (sin proveedor configurado
 * no se emite nada) — el detalle del desembolso esta en {@link CU133DesembolsoAutomaticoTest}.
 */
class CU133EntregaAutomaticaHastaLaOrdenTest extends BaseDeSagaAutomatica {
    /** La misma saga, con el desembolso automatico encadenado (H3.S2.M1) sobre el proveedor y la medida dobladas. */
    private EntregaAutomatica conDesembolso(UUID proveedor) {
        var desembolso = new bo.aportaya.entregas.aplicacion.DesembolsoAutomatico(
                entregaCU,
                desembolsoCU,
                usuario -> false,
                new Datos(dsl),
                new bo.aportaya.entregas.infraestructura.EntregaRepositorio(),
                new bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio(),
                transaccion,
                proveedor == null ? "" : proveedor.toString());
        org.springframework.beans.factory.ObjectProvider<bo.aportaya.entregas.aplicacion.DesembolsoAutomatico>
                proveedorDe = new org.springframework.beans.factory.ObjectProvider<>() {
                    @Override
                    public bo.aportaya.entregas.aplicacion.DesembolsoAutomatico getObject() {
                        return desembolso;
                    }

                    @Override
                    public bo.aportaya.entregas.aplicacion.DesembolsoAutomatico getObject(Object... args) {
                        return desembolso;
                    }

                    @Override
                    public bo.aportaya.entregas.aplicacion.DesembolsoAutomatico getIfAvailable() {
                        return desembolso;
                    }

                    @Override
                    public bo.aportaya.entregas.aplicacion.DesembolsoAutomatico getIfUnique() {
                        return desembolso;
                    }
                };
        return new EntregaAutomatica(
                pasosDeLaSaga,
                pozoCU,
                Reloj.delSistema(),
                participante -> Optional.of("TRANSFERENCIA_BANCARIA"),
                proveedorDe);
    }

    private void cuentaVerificadaDe(Caso c) {
        var cuenta = transaccion.execute(t -> cuentaCU.registrar(
                new bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro(
                        "AHORRO",
                        "Banco de Prueba",
                        "4012345678",
                        "Maria Quispe",
                        "8123456",
                        "Maria Quispe",
                        "8123456",
                        "BOB"),
                c.ctx()));
        fixtura.verificadaPorElVerificador(cuenta.cuentaId());
        dsl.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET es_principal = true, bloqueada_hasta = now() - interval '1 hour' WHERE id = ?",
                cuenta.cuentaId());
    }

    @Test
    @DisplayName(
            "H3.S2.M1 correcto: el aviso de recaudo fondea, autoriza y emite la orden de desembolso, sin persona, y la saga termina COMPLETADA")
    void sagaHastaLaOrden() {
        var c = casoSinReplica();
        turnosCU.procesar(turnos(c, 1));
        aportesConfirma(c, "6000.00");
        cuentaVerificadaDe(c);
        var saga = conDesembolso(fixtura.proveedor());

        assertThat(saga.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.FONDEADO);

        assertThat(estadoDeLaSaga(c)).isEqualTo("COMPLETADA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.orden_desembolso o JOIN entregas.entrega_fondo e ON e.id = o.entrega_id
                         WHERE e.turno_id = ? AND e.estado = 'AUTORIZADA' AND e.autorizada_por IS NULL
                        """,
                        c.e().turnoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "H3.S2.M1 limite: sin cuenta verificada la entrega queda fondeada y la saga ESPERA (INICIADA); cuando hay cuenta, el barrido emite la orden UNA vez")
    void sagaEsperaYElBarridoLaTermina() {
        var c = casoSinReplica();
        turnosCU.procesar(turnos(c, 1));
        aportesConfirma(c, "6000.00");
        var saga = conDesembolso(fixtura.proveedor());

        assertThat(saga.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.ESPERA_DESEMBOLSO);
        assertThat(estadoDeLaSaga(c)).isEqualTo("INICIADA");
        assertThat(entregasDelTurno(c)).isEqualTo(1);

        cuentaVerificadaDe(c);
        saga.barrer(Duration.ofMinutes(-1), 10);
        saga.barrer(Duration.ofMinutes(-1), 10);

        assertThat(estadoDeLaSaga(c)).isEqualTo("COMPLETADA");
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.orden_desembolso o JOIN entregas.entrega_fondo e ON e.id = o.entrega_id WHERE e.turno_id = ?",
                        c.e().turnoId()))
                .isEqualTo(1);
    }
}
