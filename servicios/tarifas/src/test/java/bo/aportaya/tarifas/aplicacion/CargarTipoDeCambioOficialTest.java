package bo.aportaya.tarifas.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.dominio.CotizacionOficialNoDisponible;
import bo.aportaya.tarifas.dominio.puertos.PaginaOficialDelBcb;
import bo.aportaya.tarifas.dominio.puertos.PaginaOficialDelBcb.Descarga;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio.Guardado;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D29 · la orquestacion de la descarga diaria, con dobles declarados de la pagina del BCB (HTML grabado) y del guardado.
 * Tres niveles: correcto (la pagina de hoy se guarda con su URL), limite (la antiguedad justo en el tope; la segunda
 * corrida del dia) e invalido (pagina rota, fecha futura o vencida, cotizacion distinta ya cargada): en todos, NADA se
 * escribe con un valor inventado.
 */
class CargarTipoDeCambioOficialTest {

    private static final String URL = "https://www.bcb.gob.bo/";
    private static final Traza TRAZA = new Traza(UUID.randomUUID().toString());
    /** La pagina grabada dice 2026-12-08: «hoy» es esa fecha mas lo que cada caso necesite. */
    private static final Instant MARTES_8 = Instant.parse("2026-12-08T15:00:00Z");

    private final RegistroDeTipoDeCambioOficial registro = mock(RegistroDeTipoDeCambioOficial.class);

    private static String grabado() {
        try (var in = CargarTipoDeCambioOficialTest.class.getResourceAsStream("/bcb/portada-recorte-20261209.html")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private CargarTipoDeCambioOficial carga(String html, Instant ahora) {
        PaginaOficialDelBcb pagina = () -> new Descarga(URL, html);
        return new CargarTipoDeCambioOficial(pagina, registro, Reloj.fijo(ahora), 5);
    }

    @Test
    @DisplayName("Correcto · la pagina de hoy se guarda como USD->BOB, fuente BCB, con su fecha y la URL descargada")
    void guardaLaDeHoy() {
        when(registro.registrar(any(), eq(URL), eq(TRAZA))).thenReturn(Guardado.NUEVA);

        var resultado = carga(grabado(), MARTES_8).cargar(TRAZA);

        assertThat(resultado.guardado()).isEqualTo(Guardado.NUEVA);
        assertThat(resultado.cotizacion().origen()).isEqualTo(Moneda.USD);
        assertThat(resultado.cotizacion().destino()).isEqualTo(Moneda.BOB);
        assertThat(resultado.cotizacion().tasa()).isEqualByComparingTo("12.10");
        assertThat(resultado.cotizacion().fecha()).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(resultado.cotizacion().fuente()).isEqualTo("BCB");
        verify(registro).registrar(eq(resultado.cotizacion()), eq(URL), eq(TRAZA));
    }

    @Test
    @DisplayName("Límite · la segunda corrida del dia: ya estaba, y no es un error")
    void segundaCorrida() {
        when(registro.registrar(any(), eq(URL), eq(TRAZA))).thenReturn(Guardado.YA_ESTABA);

        assertThat(carga(grabado(), MARTES_8).cargar(TRAZA).guardado()).isEqualTo(Guardado.YA_ESTABA);
    }

    @Test
    @DisplayName("Límite · la cotizacion de hace justo cinco dias (el tope) se acepta; de seis, no")
    void antiguedadEnElTope() {
        when(registro.registrar(any(), any(), any())).thenReturn(Guardado.NUEVA);

        carga(grabado(), MARTES_8.plusSeconds(5 * 86_400L)).cargar(TRAZA);

        assertThatThrownBy(() ->
                        carga(grabado(), MARTES_8.plusSeconds(6 * 86_400L)).cargar(TRAZA))
                .isInstanceOf(CotizacionOficialNoDisponible.class)
                .hasMessageContaining("vencida");
    }

    @Test
    @DisplayName("Inválido · una pagina de fecha futura no se guarda")
    void fechaFutura() {
        assertThatThrownBy(() ->
                        carga(grabado(), MARTES_8.minusSeconds(2 * 86_400L)).cargar(TRAZA))
                .isInstanceOf(CotizacionOficialNoDisponible.class)
                .hasMessageContaining("futura");
        verify(registro, never()).registrar(any(), any(), any());
    }

    @Test
    @DisplayName("Inválido · pagina que cambio de forma o vacia: no disponible y no se escribe nada")
    void paginaRota() {
        assertThatThrownBy(() -> carga("<html>otra pagina</html>", MARTES_8).cargar(TRAZA))
                .isInstanceOf(CotizacionOficialNoDisponible.class);
        assertThatThrownBy(() -> carga("", MARTES_8).cargar(TRAZA)).isInstanceOf(CotizacionOficialNoDisponible.class);
        verify(registro, never()).registrar(any(), any(), any());
    }

    @Test
    @DisplayName("Inválido · el BCB no responde: la excepcion sube y no se escribe nada")
    void bcbCaido() {
        PaginaOficialDelBcb caida = () -> {
            throw new CotizacionOficialNoDisponible("el BCB respondio 503");
        };
        var carga = new CargarTipoDeCambioOficial(caida, registro, Reloj.fijo(MARTES_8), 5);

        assertThatThrownBy(() -> carga.cargar(TRAZA)).isInstanceOf(CotizacionOficialNoDisponible.class);
        verify(registro, never()).registrar(any(), any(), any());
    }

    @Test
    @DisplayName("Inválido · ya hay una cotizacion distinta para esa fecha: se alerta, no se pisa")
    void yaHayOtraDistinta() {
        when(registro.registrar(any(), any(), any()))
                .thenThrow(new CotizacionOficialNoDisponible("ya hay otra cotizacion distinta"));

        assertThatThrownBy(() -> carga(grabado(), MARTES_8).cargar(TRAZA))
                .isInstanceOf(CotizacionOficialNoDisponible.class);
    }
}
