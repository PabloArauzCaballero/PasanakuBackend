package bo.aportaya.grupos.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.SorteoVerificable;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-137 · P-19 · El sorteo verificable que desempata a quienes no tienen historial: el mismo protocolo de CU-60/CU-61
 * ({@link SorteoVerificable}). Datos sinteticos y fijos: la semilla y los cupos son constantes para que el resultado
 * esperado sea un vector de prueba que cualquiera puede recomputar.
 */
class DesempateSorteadoTest {

    private static final UUID C1 = UUID.fromString("e2000000-0000-4000-8000-000000000031");
    private static final UUID C2 = UUID.fromString("e2000000-0000-4000-8000-000000000032");
    private static final UUID C3 = UUID.fromString("e2000000-0000-4000-8000-000000000033");
    private static final UUID C4 = UUID.fromString("e2000000-0000-4000-8000-000000000034");
    private static final String SEMILLA = "semilla-sintetica-de-prueba-p19";

    private static SnapshotDeSorteo snapshot() {
        return new SnapshotDeSorteo(
                List.of(
                        new SnapshotDeSorteo.CupoCongelado(
                                1, C1, UUID.fromString("e2000000-0000-4000-8000-000000000041")),
                        new SnapshotDeSorteo.CupoCongelado(
                                2, C2, UUID.fromString("e2000000-0000-4000-8000-000000000042")),
                        new SnapshotDeSorteo.CupoCongelado(
                                3, C3, UUID.fromString("e2000000-0000-4000-8000-000000000043")),
                        new SnapshotDeSorteo.CupoCongelado(
                                4, C4, UUID.fromString("e2000000-0000-4000-8000-000000000044"))),
                List.of(new SnapshotDeSorteo.PeriodoCongelado(
                        1, UUID.fromString("e2000000-0000-4000-8000-000000000021"), LocalDate.parse("2026-12-10"))),
                "monto=100.00\nmoneda=BOB");
    }

    @Test
    @DisplayName("correcto: el compromiso ata semilla y snapshot, y la permutacion es la de SorteoVerificable")
    void correcto() {
        var s = DesempateSorteado.sortear(SEMILLA, snapshot());
        assertThat(s.entropias()).containsExactly(snapshot().entropia());
        assertThat(s.hashComprometido())
                .hasSize(64)
                .isEqualTo(SorteoVerificable.hashDelCompromiso(
                        SEMILLA, List.of(snapshot().entropia())));
        assertThat(s.cuposEnOrden())
                .containsExactlyInAnyOrder(C1, C2, C3, C4)
                .isEqualTo(SorteoVerificable.barajarDeterminista(SEMILLA, List.of(C1, C2, C3, C4)));
        assertThat(DesempateSorteado.verifica(
                        s.semilla(), s.entropias(), s.hashComprometido(), List.of(C1, C2, C3, C4), s.cuposEnOrden()))
                .isTrue();
    }

    @Test
    @DisplayName("reproducible: la misma semilla con el mismo plantel da siempre el mismo resultado")
    void reproducible() {
        var uno = DesempateSorteado.sortear(SEMILLA, snapshot());
        var otro = DesempateSorteado.sortear(SEMILLA, snapshot());
        assertThat(otro).isEqualTo(uno);
        // Vector fijo: si el protocolo cambiara, todo sorteo ya publicado dejaria de verificar.
        assertThat(uno.cuposEnOrden()).containsExactly(VECTOR);
    }

    @Test
    @DisplayName("limite: un plantel de un solo cupo se sortea a si mismo y verifica")
    void unSoloCupo() {
        var uno =
                new SnapshotDeSorteo(List.of(new SnapshotDeSorteo.CupoCongelado(1, C1, null)), List.of(), "monto=1.00");
        var s = DesempateSorteado.sortear(SEMILLA, uno);
        assertThat(s.cuposEnOrden()).containsExactly(C1);
        assertThat(DesempateSorteado.verifica(SEMILLA, s.entropias(), s.hashComprometido(), List.of(C1), List.of(C1)))
                .isTrue();
    }

    @Test
    @DisplayName("invalido: sin semilla no se sortea ni se verifica")
    void semillaAusente() {
        assertThatThrownBy(() -> DesempateSorteado.sortear(null, snapshot())).isInstanceOf(ErrorDeDominio.class);
        var s = DesempateSorteado.sortear(SEMILLA, snapshot());
        assertThat(DesempateSorteado.verifica(
                        null, s.entropias(), s.hashComprometido(), List.of(C1, C2, C3, C4), s.cuposEnOrden()))
                .isFalse();
    }

    @Test
    @DisplayName("invalido: una semilla, un snapshot o un resultado manipulados no verifican")
    void manipulado() {
        var s = DesempateSorteado.sortear(SEMILLA, snapshot());
        List<UUID> porNumero = List.of(C1, C2, C3, C4);
        assertThat(DesempateSorteado.verifica(
                        SEMILLA + "x", s.entropias(), s.hashComprometido(), porNumero, s.cuposEnOrden()))
                .isFalse();
        assertThat(DesempateSorteado.verifica(
                        SEMILLA,
                        List.of("snapshot:" + "0".repeat(64)),
                        s.hashComprometido(),
                        porNumero,
                        s.cuposEnOrden()))
                .isFalse();
        // El orden publicado no es el que da la semilla (el vector fijo no es el orden de numero): no verifica.
        assertThat(s.cuposEnOrden()).isNotEqualTo(porNumero);
        assertThat(DesempateSorteado.verifica(SEMILLA, s.entropias(), s.hashComprometido(), porNumero, porNumero))
                .isFalse();
        // Otra semilla da otro resultado con este plantel (vector fijo).
        assertThat(DesempateSorteado.sortear(SEMILLA + "x", snapshot()).cuposEnOrden())
                .isNotEqualTo(s.cuposEnOrden());
    }

    // Recomputado tambien fuera de la JVM (Python, protocolo publico de CU-61): C1 C3 C2 C4.
    private static final UUID[] VECTOR = {C1, C3, C2, C4};
}
