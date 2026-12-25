package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU104CobrarCuenta;
import bo.aportaya.erp.aplicacion.CuentaPorFacturaDePublicidad;
import bo.aportaya.erp.infraestructura.CobranzasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** El plazo de vencimiento lo decide Contabilidad: encendido sin el, el servicio no arranca (regla 90.3.4). */
class ArranqueDeFacturasDePublicidadTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withBean(Datos.class, () -> Mockito.mock(Datos.class))
            .withBean(CobranzasRepositorio.class)
            .withBean(CU104CobrarCuenta.class, () -> Mockito.mock(CU104CobrarCuenta.class))
            .withBean(Reloj.class, Reloj::delSistema)
            .withUserConfiguration(CuentaPorFacturaDePublicidad.class)
            .withPropertyValues("aportaya.esquema=erp");

    @Test
    @DisplayName("Apagado por omision: no existe, y no pide el plazo")
    void apagado() {
        contexto.run(c -> assertThat(c).hasNotFailed().doesNotHaveBean(CuentaPorFacturaDePublicidad.class));
    }

    @Test
    @DisplayName("Encendido con el plazo arranca; sin el, no")
    void encendido() {
        var encendido = contexto.withPropertyValues(CuentaPorFacturaDePublicidad.INTERRUPTOR + "=true");
        String plazo = "aportaya.erp.facturas-de-publicidad.dias-de-vencimiento=";
        encendido
                .withPropertyValues(plazo + "15")
                .run(c -> assertThat(c).hasNotFailed().hasSingleBean(CuentaPorFacturaDePublicidad.class));
        encendido.withPropertyValues(plazo).run(c -> assertThat(c).hasFailed());
    }
}
