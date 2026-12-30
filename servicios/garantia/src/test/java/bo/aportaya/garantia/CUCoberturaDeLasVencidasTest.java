package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.CoberturaAutomatica;
import bo.aportaya.garantia.aplicacion.CoberturaDeLasVencidas;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.infraestructura.VencidasSinCubrirRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.UUID;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;

/** Modelo A · quien llama a la cobertura automatica. El doble es {@code aportes}. Datos sinteticos. */
class CUCoberturaDeLasVencidasTest extends BaseDeCobertura {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private CoberturaDeLasVencidas recorrido(ObligacionesEnMora aportes) {
        return new CoberturaDeLasVencidas(
                new Datos(dsl),
                transaccion,
                new VencidasSinCubrirRepositorio(),
                aportes,
                conSuTransaccion(),
                Reloj.delSistema());
    }

    /** En produccion la abre Spring por {@code @Transactional}; aqui la prueba arma el mismo proxy. */
    private CoberturaAutomatica conSuTransaccion() {
        var fabrica = new ProxyFactory(servicio());
        fabrica.setProxyTargetClass(true);
        fabrica.addAdvice((MethodInterceptor) llamada -> transaccion.execute(t -> {
            try {
                return llamada.proceed();
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        }));
        return (CoberturaAutomatica) fabrica.getProxy();
    }

    private ObligacionesEnMora debe(Caso c, String saldo, int diasDesdeElFinDeGracia, boolean pagoEnProceso) {
        return obligacion -> obligacion.equals(c.obligacion())
                ? ObligacionesEnMora.Resultado.de(new ObligacionesEnMora.Lectura(
                        obligacion,
                        c.grupo(),
                        c.periodo(),
                        UUID.randomUUID(),
                        c.participante(),
                        Dinero.de(saldo, Moneda.BOB),
                        10,
                        Reloj.delSistema().hoy().minusDays(diasDesdeElFinDeGracia),
                        pagoEnProceso))
                : ObligacionesEnMora.Resultado.sinRespuesta();
    }

    @Test
    @DisplayName("idempotencia: la vencida se cubre una vez con el fondo de SU grupo, aunque el recorrido se repita")
    void cubreUnaVez() {
        Caso c = caso("200.00");
        Caso otro = caso("200.00");
        var recorrido = recorrido(debe(c, "50.00", 1, false));

        recorrido.cubrirTodas();
        recorrido.cubrirTodas();

        assertThat(saldo(c)).isEqualByComparingTo("150.00");
        assertThat(movimientos(c)).isEqualTo(1);
        assertThat(saldo(otro)).isEqualByComparingTo("200.00");
    }

    @Test
    @DisplayName(
            "limite y rechaza: en el ultimo dia de gracia, con un pago en curso, sin deuda o sin respuesta no cubre")
    void noCubre() {
        Caso c = caso("200.00");

        recorrido(debe(c, "50.00", 0, false)).cubrirTodas();
        recorrido(debe(c, "50.00", 1, true)).cubrirTodas();
        recorrido(debe(c, "0.00", 1, false)).cubrirTodas();
        recorrido(o -> ObligacionesEnMora.Resultado.sinRespuesta()).cubrirTodas();

        assertThat(saldo(c)).isEqualByComparingTo("200.00");
        assertThat(movimientos(c)).isZero();
    }
}
