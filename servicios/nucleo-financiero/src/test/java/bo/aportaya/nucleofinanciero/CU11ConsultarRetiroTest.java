package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro;
import bo.aportaya.nucleofinanciero.infraestructura.LecturaDeRetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC10 · {@code GET /billetera/retiros/{ordenId}} contra la base real con el ROL REAL {@code svc_nucleo_financiero}
 * (politica de fila y permisos reales): destino enmascarado, titular, ultimo cambio de cuenta, enfriamiento, y el rastro
 * de la lectura en {@code comun.registro_acceso_datos}. Datos sinteticos.
 */
class CU11ConsultarRetiroTest extends BaseDeBilletera {

    private static ConsultarRetiro consulta;

    @BeforeAll
    static void armarConsulta() {
        consulta = new ConsultarRetiro(new Datos(dsl), new LecturaDeRetiroRepositorio(), Reloj.delSistema());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return acto.get();
        });
    }

    private record Orden(UUID ordenId, UUID solicitante) {}

    private Orden enRevision(String clave, Integer horasDeBloqueo) {
        fixtura.tipoDeCambioDeHoy();
        custodia.cumpleEncaje();
        fixtura.limite("RETIRO", "ESTANDAR", "MES", new BigDecimal("100000.00"), null);
        UUID usuario = fixtura.usuario();
        UUID cuenta = fixtura.billetera(usuario, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(cuenta, new BigDecimal("50000.00"));
        UUID instrumento = custodia.instrumentoDestino(usuario, true, true, null);
        var salida = transaccion.execute(t -> retiroCU.solicitar(
                new EntradaRetiro(
                        clave,
                        cuenta,
                        Dinero.de("6000.00", Moneda.BOB),
                        Dinero.de("5.00", Moneda.BOB),
                        instrumento,
                        true,
                        true,
                        true),
                contextoDe(usuario)));
        if (horasDeBloqueo != null) {
            // Un cambio de cuenta DESPUES de pedir el retiro: la ventana vuelve a correr (regla 91.3.3).
            dslFixtura.execute(
                    """
                    UPDATE nucleo_financiero.instrumento_fondeo SET bloqueado_hasta = now() + make_interval(hours => ?)
                    WHERE id = ?""",
                    horasDeBloqueo,
                    instrumento);
        }
        return new Orden(salida.ordenRetiroId(), usuario);
    }

    private static ContextoSesion operador() {
        return ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private int lecturas(UUID consultor) {
        return contar(
                """
                SELECT count(*)::int FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?
                   AND tipo_dato = 'CUENTA_BANCARIA' AND operacion = 'LECTURA'""",
                consultor);
    }

    @Test
    @DisplayName(
            "rls · CORRECTO · el aprobador lee la orden con su destino enmascarado y titular; la lectura queda auditada")
    void leeYAudita() {
        Orden o = enRevision("lee-1", null);
        ContextoSesion aprobador = operador();

        var v = comoServicio(() -> consulta.ver(o.ordenId(), true, "10.0.0.7", aprobador));

        assertThat(v.orden().neto()).isEqualByComparingTo("5995.00");
        assertThat(v.orden().destinoEnmascarado()).isEqualTo("****1234");
        assertThat(v.orden().titularNombre()).isEqualTo("Prueba Titular");
        assertThat(v.orden().destinoVerificadoEn()).isNotNull();
        assertThat(v.enfriamientoVigente()).isFalse();
        assertThat(v.puedeDecidir()).isTrue();
        assertThat(lecturas(aprobador.usuarioId())).isEqualTo(1);
        assertThat(dsl.fetchValue(
                        "SELECT usuario_afectado_id FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                        aprobador.usuarioId()))
                .isEqualTo(o.solicitante());
    }

    @Test
    @DisplayName("rls · LIMITE · la cuenta cambio despues del pedido: enfriamiento VIGENTE")
    void enfriamientoVigente() {
        Orden o = enRevision("lee-2", 24);
        assertThat(comoServicio(() -> consulta.ver(o.ordenId(), true, "10.0.0.7", operador()))
                        .enfriamientoVigente())
                .isTrue();
    }

    @Test
    @DisplayName("rls · LIMITE · quien pidio el retiro lo lee (es suyo) pero puedeDecidir=false")
    void elSolicitanteNoDecide() {
        Orden o = enRevision("lee-3", null);
        ContextoSesion solicitante = ContextoSesion.de(
                o.solicitante(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        assertThat(comoServicio(() -> consulta.ver(o.ordenId(), true, "10.0.0.7", solicitante))
                        .puedeDecidir())
                .isFalse();
    }

    @Test
    @DisplayName(
            "rls · LIMITE · R10-11: Auditoria (sin RETIRO_APROBAR) lee la orden en revision pero puedeDecidir=false")
    void auditoriaNoDecide() {
        Orden o = enRevision("lee-4", null);
        assertThat(comoServicio(() -> consulta.ver(o.ordenId(), false, "10.0.0.7", operador()))
                        .puedeDecidir())
                .isFalse();
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · otro participante (sin rol privilegiado) no ve la orden ajena: AP-CU11-16 y nada se audita")
    void otroParticipanteNoVe() {
        Orden o = enRevision("lee-4", null);
        UUID otro = fixtura.usuario();
        assertThatThrownBy(() -> comoServicio(() -> consulta.ver(o.ordenId(), true, "10.0.0.7", contextoDe(otro))))
                .isInstanceOf(ConsultarRetiro.RetiroNoEncontrado.class);
        assertThat(lecturas(otro)).isZero();
    }

    @Test
    @DisplayName("rls · INVALIDO · orden inexistente: AP-CU11-16")
    void inexistente() {
        assertThatThrownBy(() -> comoServicio(() -> consulta.ver(UUID.randomUUID(), true, "10.0.0.7", operador())))
                .isInstanceOfSatisfying(
                        ConsultarRetiro.RetiroNoEncontrado.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU11-16"));
    }
}
