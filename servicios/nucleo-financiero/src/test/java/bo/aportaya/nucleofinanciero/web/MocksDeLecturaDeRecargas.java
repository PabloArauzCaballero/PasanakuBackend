package bo.aportaya.nucleofinanciero.web;

import static org.mockito.Mockito.mock;

import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Los dos casos de uso de lectura de recargas que {@code BilleteraController} necesita para arrancar, como dobles. Para
 * las pruebas web que no hablan de recargas y estan al limite de largo del barrido (300 lineas): se importa en una linea.
 */
@TestConfiguration(proxyBeanMethods = false)
class MocksDeLecturaDeRecargas {

    @Bean
    ConsultarRecarga consultarRecarga() {
        return mock(ConsultarRecarga.class);
    }

    @Bean
    BandejaDeRecargas bandejaDeRecargas() {
        return mock(BandejaDeRecargas.class);
    }
}
