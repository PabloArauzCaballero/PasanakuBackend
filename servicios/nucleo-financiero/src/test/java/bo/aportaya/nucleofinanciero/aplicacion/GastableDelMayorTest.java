package bo.aportaya.nucleofinanciero.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * F1.L6.M06 (DINERO-001): {@code gastable} lo calcula el servidor desde el libro; si el libro es incoherente
 * (comprometido mayor que el disponible) NO se recorta a cero: se omite. Doble declarado: la lectura del libro
 * ({@link LecturaDeSaldo}) y {@code aportes} ({@link HechosDeOtrosServicios}) son dobles; la lectura real del libro
 * ya la cubre {@code CU24SaldoDerivadoTest}. Datos sinteticos.
 */
class GastableDelMayorTest {

    private static final UUID CUENTA = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    private static final UUID TITULAR = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final OffsetDateTime CORTE = OffsetDateTime.of(2026, 3, 15, 14, 30, 0, 0, ZoneOffset.UTC);

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static ConsultarSaldo.Salida consultar(String disponible, Optional<Dinero> comprometido) {
        var lectura = Mockito.mock(LecturaDeSaldo.class);
        var afuera = Mockito.mock(HechosDeOtrosServicios.class);
        Mockito.when(lectura.ejecutar(Mockito.any(), Mockito.any(), Mockito.anyBoolean(), Mockito.any()))
                .thenReturn(new ConsultarSaldo.Salida(CUENTA, bob(disponible), bob("0.00"), CORTE, TITULAR, null));
        Mockito.when(afuera.comprometidoEnPozos(Mockito.any(), Mockito.any())).thenReturn(comprometido);
        return new ConsultarSaldo(lectura, afuera).ejecutar(CUENTA, Mockito.mock(ContextoSesion.class));
    }

    @Test
    @DisplayName("correcto: disponible 1000.00 y comprometido 160.00 -> gastable 840.00, calculado por el servidor")
    void correcto() {
        var salida = consultar("1000.00", Optional.of(bob("160.00")));
        assertThat(salida.gastable()).isEqualTo(bob("840.00"));
        assertThat(salida.comprometidoEnPozos()).isEqualTo(bob("160.00"));
    }

    @Test
    @DisplayName("limite: comprometido igual al disponible -> gastable 0.00 (cero real, no ausente)")
    void limite() {
        var salida = consultar("500.00", Optional.of(bob("500.00")));
        assertThat(salida.gastable()).isEqualTo(bob("0.00"));
    }

    @Test
    @DisplayName(
            "invalido: comprometido mayor que el disponible -> sin gastable (el libro es incoherente, no se recorta)")
    void invalido() {
        var salida = consultar("100.00", Optional.of(bob("100.01")));
        assertThat(salida.gastable()).isNull();
        assertThat(salida.comprometidoEnPozos()).isEqualTo(bob("100.01"));
    }

    @Test
    @DisplayName("invalido: aportes no informa -> ni comprometido ni gastable (el consumidor falla cerrado)")
    void sinDato() {
        var salida = consultar("100.00", Optional.empty());
        assertThat(salida.gastable()).isNull();
        assertThat(salida.comprometidoEnPozos()).isNull();
    }

    @Test
    @DisplayName("soloLibro: el disponible sale del libro y no se le pregunta nada a otro servicio")
    void soloLibro() {
        var lectura = Mockito.mock(LecturaDeSaldo.class);
        var afuera = Mockito.mock(HechosDeOtrosServicios.class);
        var ctx = Mockito.mock(ContextoSesion.class);
        Mockito.when(lectura.ejecutar(CUENTA, ctx, false, "10.0.0.1"))
                .thenReturn(new ConsultarSaldo.Salida(CUENTA, bob("99.99"), bob("0.00"), CORTE, TITULAR, null));

        var salida = new ConsultarSaldo(lectura, afuera).soloLibro(CUENTA, ctx, false, "10.0.0.1");

        assertThat(salida.disponible()).isEqualTo(bob("99.99"));
        assertThat(salida.gastable()).isNull();
        Mockito.verifyNoInteractions(afuera);
    }

    @Test
    @DisplayName("invalido: monedas distintas no se restan -> sin gastable")
    void monedasDistintas() {
        assertThat(ConsultarSaldo.gastable(bob("10.00"), Dinero.de("5.00", Moneda.USD)))
                .isNull();
    }
}
