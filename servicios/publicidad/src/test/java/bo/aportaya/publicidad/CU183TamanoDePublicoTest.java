package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
import bo.aportaya.publicidad.dominio.anuncios.PublicoElegible;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-183 · cuanta gente es cada publico, con el rol {@code svc_publicidad}. */
class CU183TamanoDePublicoTest extends EscenarioDeAnuncios {

    private static final AtomicInteger DIAS = new AtomicInteger();

    private UUID anuncioId;
    private Instant hoy;

    @BeforeEach
    void diaPropio() {
        // Un dia propio de cada prueba, lejos de las vistas que dejan las demas: la tabla es de solo agregar.
        hoy = Instant.parse("2031-01-01T16:00:00Z").plus(Duration.ofDays(DIAS.addAndGet(200)));
        UUID campana = enElAire(pedido());
        anuncioId = (UUID) dslFixtura.fetchValue(
                """
                SELECT a.id FROM publicidad.anuncio a
                  JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
                 WHERE cj.campana_publicitaria_id = ?
                """,
                campana);
    }

    private void ven(int personas, int haceDias) {
        for (int i = 0; i < personas; i++) {
            UUID persona = fixtura.usuario();
            for (int vez = 0; vez < 2; vez++) {
                dslFixtura.execute(
                        """
                        INSERT INTO publicidad.impresion_anuncio (anuncio_id, usuario_id, mostrada_en, costo, moneda)
                        VALUES (?, ?, ?::timestamptz, 0, 'BOB')
                        """,
                        anuncioId,
                        persona,
                        hoy.minus(Duration.ofDays(haceDias)).atOffset(ZoneOffset.UTC));
            }
        }
    }

    private Optional<Integer> tamano(PublicoDeAnuncio publico) {
        return comoServicio(() -> gestion(true, Reloj.fijo(hoy)).publicosConTamano(operadora)).stream()
                .filter(p -> p.publico() == publico)
                .findFirst()
                .flatMap(PublicoElegible::personasAproximadas);
    }

    @Test
    @DisplayName(
            "Dado un público que se puede medir · Cuando se lo elige · Entonces dice cuántas personas distintas son, aproximado y de los últimos 30 días")
    void personasDistintas() {
        ven(23, 1);
        ven(5, 40);
        assertThat(tamano(PublicoDeAnuncio.TODAS)).contains(23);
        assertThat(tamano(PublicoDeAnuncio.SIN_COMPRAS)).contains(23);
    }

    @Test
    @DisplayName(
            "Dado un público que no se mide, o de menos de 20 personas · Cuando se lo elige · Entonces no dice un tamaño")
    void loQueNoSeSabe() {
        assertThat(tamano(PublicoDeAnuncio.TODAS)).isEmpty();
        ven(19, 1);
        assertThat(tamano(PublicoDeAnuncio.TODAS)).isEmpty();
        ven(1, 1);
        assertThat(tamano(PublicoDeAnuncio.TODAS)).contains(20);
        assertThat(tamano(PublicoDeAnuncio.ANDROID))
                .as("la vista no guarda el sistema")
                .isEmpty();
    }
}
