package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Entrada;
import java.time.YearMonth;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-113 y CU-114 con el rol de produccion ({@code svc_publicidad}). {@code impresion_anuncio} y {@code clic_anuncio}
 * tienen politica de fila por el espectador: bajo el contexto de quien opera, la base rechazaba la impresion y, peor,
 * escondia lo gastado y lo facturable. Como dueño de la base —asi corren las demas pruebas— no se veia.
 */
class CU113CU114RolRealTest extends EscenarioDeCampana {

    private <T> T comoServicio(Supplier<T> accion) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_publicidad");
            return accion.get();
        });
    }

    @Test
    @DisplayName("CU-113 · correcto: la impresion de un espectador se registra y se cobra una sola vez por clave")
    void entrega() {
        var enAire = campanaEnAire("500.00", "50.00", "20.00", "CPM");
        UUID espectador = fixtura.usuario();
        var entrada = new Entrada(espacioId, espectador, "clave-" + UUID.randomUUID());

        var una = comoServicio(() -> entregaCU.entregar(entrada, operaciones));
        var reintento = comoServicio(() -> entregaCU.entregar(entrada, operaciones));

        assertThat(una.anuncioId()).isEqualTo(enAire.anuncioId());
        assertThat(reintento.impresionId()).isEqualTo(una.impresionId());
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.impresion_anuncio WHERE anuncio_id = ? AND usuario_id = ?",
                        enAire.anuncioId(),
                        espectador))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.campana_publicitaria WHERE id = ? AND presupuesto_consumido = 0.0200",
                        enAire.campanaId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("CU-113 · limite: el tope diario cuenta lo que gastaron OTROS espectadores")
    void topeDiario() {
        campanaEnAire("500.00", "0.03", "20.00", "CPM");
        comoServicio(() -> entregaCU.entregar(new Entrada(espacioId, fixtura.usuario()), operaciones));

        var segunda = comoServicio(() -> entregaCU.entregar(new Entrada(espacioId, fixtura.usuario()), operaciones));

        assertThat(segunda.anuncioId()).isNull();
        assertThat(segunda.motivo()).isEqualTo("SIN_ANUNCIO_ELEGIBLE");
    }

    @Test
    @DisplayName("CU-113 · el clic y la conversion sobre la impresion de otra persona se registran")
    void clicYConversion() {
        campanaEnAire("500.00", "50.00", "3.00", "CPC");
        var impresion = comoServicio(() -> entregaCU.entregar(new Entrada(espacioId, fixtura.usuario()), operaciones));

        var clic = comoServicio(
                () -> entregaCU.registrarClic(impresion.impresionId(), "c-" + UUID.randomUUID(), operaciones));
        UUID conversion =
                comoServicio(() -> entregaCU.registrarConversion(clic.clicId(), null, "REGISTRO", null, operaciones));

        assertThat(clic.costo()).isEqualByComparingTo("3.0000");
        assertThat(conversion).isNotNull();
    }

    @Test
    @DisplayName("CU-114 · el consumo del periodo suma las impresiones de los espectadores, no cero")
    void consumo() {
        campanaEnAire("500.00", "50.00", "20.00", "CPM");
        comoServicio(() -> entregaCU.entregar(new Entrada(espacioId, fixtura.usuario()), operaciones));
        String periodo = YearMonth.now(Reloj.ZONA).toString();

        var total = comoServicio(() -> liquidacionCU.consumoDelPeriodo(cuentaId, periodo, operaciones));

        assertThat(total).isEqualByComparingTo("0.02");
    }
}
