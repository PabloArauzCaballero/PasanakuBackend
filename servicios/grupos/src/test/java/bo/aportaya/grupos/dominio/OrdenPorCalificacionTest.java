package bo.aportaya.grupos.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-137 · ADR-059 · El atomo del orden por calificacion, sin red ni base. Datos sinteticos. */
class OrdenPorCalificacionTest {

    private static final OffsetDateTime DIA1 = OffsetDateTime.parse("2026-11-01T10:00:00Z");
    private static final OffsetDateTime DIA2 = OffsetDateTime.parse("2026-11-02T10:00:00Z");

    private static OrdenPorCalificacion.Ocupante ocupante(int numero, OffsetDateTime ingreso) {
        return new OrdenPorCalificacion.Ocupante(
                UUID.randomUUID(), numero, UUID.randomUUID(), UUID.randomUUID(), ingreso);
    }

    private static OrdenPorCalificacion.Calificacion con(OrdenPorCalificacion.Ocupante o, String puntaje) {
        return new OrdenPorCalificacion.Calificacion(
                o.usuarioId(), true, new BigDecimal(puntaje), "v1", DIA1, List.of());
    }

    private static List<Integer> numeros(List<OrdenPorCalificacion.Asignado> orden) {
        return orden.stream().map(a -> a.ocupante().numero()).toList();
    }

    @Test
    @DisplayName("mejor puntaje primero, con los ordenes 1..N sin huecos")
    void mejorPrimero() {
        var a = ocupante(1, DIA1);
        var b = ocupante(2, DIA1);
        var c = ocupante(3, DIA1);
        var orden = OrdenPorCalificacion.ordenar(
                List.of(a, b, c),
                Map.of(
                        a.usuarioId(),
                        con(a, "500.00"),
                        b.usuarioId(),
                        con(b, "700.00"),
                        c.usuarioId(),
                        con(c, "600.00")));
        assertThat(numeros(orden)).containsExactly(2, 3, 1);
        assertThat(orden).extracting(OrdenPorCalificacion.Asignado::orden).containsExactly(1, 2, 3);
    }

    @Test
    @DisplayName("sin historial va despues de cualquier puntaje, incluso cero; empate por ingreso y despues por numero")
    void sinHistorialYEmpates() {
        var cero = ocupante(4, DIA2);
        var sinA = ocupante(1, DIA2);
        var sinB = ocupante(2, DIA1);
        var mismoDiaMenorNumero = ocupante(3, DIA2);
        var orden = OrdenPorCalificacion.ordenar(
                List.of(sinA, sinB, mismoDiaMenorNumero, cero),
                Map.of(
                        cero.usuarioId(), con(cero, "0.00"),
                        sinA.usuarioId(), OrdenPorCalificacion.Calificacion.sinHistorial(sinA.usuarioId()),
                        sinB.usuarioId(), OrdenPorCalificacion.Calificacion.sinHistorial(sinB.usuarioId()),
                        mismoDiaMenorNumero.usuarioId(),
                                OrdenPorCalificacion.Calificacion.sinHistorial(mismoDiaMenorNumero.usuarioId())));
        // cero (con historial) · sinB (dia 1) · sinA (dia 2, cupo 1) · cupo 3 (dia 2)
        assertThat(numeros(orden)).containsExactly(4, 2, 1, 3);
    }

    @Test
    @DisplayName(
            "el mismo plantel con las mismas calificaciones da siempre el mismo orden, venga en el orden que venga")
    void determinista() {
        var a = ocupante(1, DIA1);
        var b = ocupante(2, DIA1);
        var calif = Map.of(a.usuarioId(), con(a, "600.00"), b.usuarioId(), con(b, "600.00"));
        assertThat(numeros(OrdenPorCalificacion.ordenar(List.of(a, b), calif)))
                .isEqualTo(numeros(OrdenPorCalificacion.ordenar(List.of(b, a), calif)))
                .containsExactly(1, 2);
    }

    @Test
    @DisplayName("rechaza ordenar con un hueco: un ocupante sin calificacion no se supone sin historial")
    void rechazaHueco() {
        var a = ocupante(1, DIA1);
        var b = ocupante(2, DIA1);
        assertThatThrownBy(() -> OrdenPorCalificacion.ordenar(List.of(a, b), Map.of(a.usuarioId(), con(a, "1.00"))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("rechaza una calificacion con historial sin puntaje, y una sin historial nunca guarda puntaje")
    void rechazaIncoherente() {
        UUID u = UUID.randomUUID();
        assertThatThrownBy(() -> new OrdenPorCalificacion.Calificacion(u, true, null, "v1", DIA1, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new OrdenPorCalificacion.Calificacion(u, false, BigDecimal.TEN, null, null, null).puntaje())
                .isNull();
    }
}
