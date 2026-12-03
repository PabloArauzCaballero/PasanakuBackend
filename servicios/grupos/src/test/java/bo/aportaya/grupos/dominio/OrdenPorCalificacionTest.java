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

/**
 * CU-137 · ADR-059 · P-19 · El atomo del orden por calificacion, sin red ni base. Datos sinteticos. Entre quienes no
 * tienen historial manda el sorteo verificable (su prueba propia: {@link DesempateSorteadoTest}); aca el sorteo llega
 * como la permutacion que ese sorteo produce.
 */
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

    private static OrdenPorCalificacion.Calificacion sin(OrdenPorCalificacion.Ocupante o) {
        return OrdenPorCalificacion.Calificacion.sinHistorial(o.usuarioId());
    }

    private static List<UUID> sorteo(OrdenPorCalificacion.Ocupante... enOrden) {
        return java.util.Arrays.stream(enOrden)
                .map(OrdenPorCalificacion.Ocupante::cupoId)
                .toList();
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
                        con(c, "600.00")),
                sorteo(c, b, a));
        assertThat(numeros(orden)).containsExactly(2, 3, 1);
        assertThat(orden).extracting(OrdenPorCalificacion.Asignado::orden).containsExactly(1, 2, 3);
    }

    @Test
    @DisplayName("P-19 correcto: todos sin historial, el orden es el del sorteo, no el de ingreso ni el del cupo")
    void todosSinHistorialSiguenAlSorteo() {
        // El organizador entra primero y tiene el cupo 1: con el desempate viejo cobraba siempre primero (R11-01).
        var organizador = ocupante(1, DIA1);
        var b = ocupante(2, DIA2);
        var c = ocupante(3, DIA2);
        var d = ocupante(4, DIA2);
        var calif = Map.of(
                organizador.usuarioId(),
                sin(organizador),
                b.usuarioId(),
                sin(b),
                c.usuarioId(),
                sin(c),
                d.usuarioId(),
                sin(d));
        var orden = OrdenPorCalificacion.ordenar(List.of(organizador, b, c, d), calif, sorteo(c, organizador, d, b));
        assertThat(numeros(orden)).containsExactly(3, 1, 4, 2);
        var otro = OrdenPorCalificacion.ordenar(List.of(organizador, b, c, d), calif, sorteo(d, b, c, organizador));
        assertThat(numeros(otro)).containsExactly(4, 2, 3, 1);
    }

    @Test
    @DisplayName("P-19 limite: uno solo sin historial va al final aunque el sorteo lo ponga primero")
    void unoSoloSinHistorial() {
        var a = ocupante(1, DIA1);
        var b = ocupante(2, DIA1);
        var nuevo = ocupante(3, DIA2);
        var orden = OrdenPorCalificacion.ordenar(
                List.of(a, b, nuevo),
                Map.of(a.usuarioId(), con(a, "10.00"), b.usuarioId(), con(b, "90.00"), nuevo.usuarioId(), sin(nuevo)),
                sorteo(nuevo, a, b));
        assertThat(numeros(orden)).containsExactly(2, 1, 3);
    }

    @Test
    @DisplayName("P-19 limite: todos con historial, el sorteo no cambia nada; el empate de puntaje sigue por ingreso")
    void todosConHistorial() {
        var a = ocupante(1, DIA2);
        var b = ocupante(2, DIA1);
        var c = ocupante(3, DIA1);
        var calif =
                Map.of(a.usuarioId(), con(a, "60.00"), b.usuarioId(), con(b, "60.00"), c.usuarioId(), con(c, "80.00"));
        var uno = OrdenPorCalificacion.ordenar(List.of(a, b, c), calif, sorteo(a, b, c));
        var otro = OrdenPorCalificacion.ordenar(List.of(a, b, c), calif, sorteo(c, a, b));
        // 80 · 60 (dia 1) · 60 (dia 2): P-19 no decide el empate con historial (A8), queda como estaba.
        assertThat(numeros(uno)).containsExactly(3, 2, 1).isEqualTo(numeros(otro));
        assertThat(numeros(OrdenPorCalificacion.ordenar(List.of(a, b, c), calif, List.of())))
                .containsExactly(3, 2, 1);
    }

    @Test
    @DisplayName(
            "P-19 limite: mezcla, con historial por puntaje (un 0.00 incluido) y despues los sin historial por sorteo")
    void mezcla() {
        var cero = ocupante(4, DIA2);
        var bueno = ocupante(5, DIA2);
        var sinA = ocupante(1, DIA1);
        var sinB = ocupante(2, DIA1);
        var sinC = ocupante(3, DIA1);
        var orden = OrdenPorCalificacion.ordenar(
                List.of(sinA, sinB, sinC, cero, bueno),
                Map.of(
                        cero.usuarioId(), con(cero, "0.00"),
                        bueno.usuarioId(), con(bueno, "75.50"),
                        sinA.usuarioId(), sin(sinA),
                        sinB.usuarioId(), sin(sinB),
                        sinC.usuarioId(), sin(sinC)),
                sorteo(cero, sinC, bueno, sinA, sinB));
        assertThat(numeros(orden)).containsExactly(5, 4, 3, 1, 2);
    }

    @Test
    @DisplayName("el mismo plantel con las mismas calificaciones y el mismo sorteo da el mismo orden, venga como venga")
    void determinista() {
        var a = ocupante(1, DIA1);
        var b = ocupante(2, DIA1);
        var c = ocupante(3, DIA1);
        var calif = Map.of(a.usuarioId(), con(a, "600.00"), b.usuarioId(), sin(b), c.usuarioId(), sin(c));
        var s = sorteo(c, a, b);
        assertThat(numeros(OrdenPorCalificacion.ordenar(List.of(a, b, c), calif, s)))
                .isEqualTo(numeros(OrdenPorCalificacion.ordenar(List.of(c, b, a), calif, s)))
                .containsExactly(1, 3, 2);
    }

    @Test
    @DisplayName("P-19 invalido: sin sorteo, o con uno que no tiene a alguien sin historial o lo repite, no se ordena")
    void rechazaSorteoAusenteOIncompleto() {
        var a = ocupante(1, DIA1);
        var b = ocupante(2, DIA2);
        var calif = Map.of(a.usuarioId(), sin(a), b.usuarioId(), sin(b));
        assertThatThrownBy(() -> OrdenPorCalificacion.ordenar(List.of(a, b), calif, null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> OrdenPorCalificacion.ordenar(List.of(a, b), calif, sorteo(a)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> OrdenPorCalificacion.ordenar(List.of(a, b), calif, sorteo(a, b, a)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("rechaza ordenar con un hueco: un ocupante sin calificacion no se supone sin historial")
    void rechazaHueco() {
        var a = ocupante(1, DIA1);
        var b = ocupante(2, DIA1);
        assertThatThrownBy(() -> OrdenPorCalificacion.ordenar(
                        List.of(a, b), Map.of(a.usuarioId(), con(a, "1.00")), sorteo(a, b)))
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
