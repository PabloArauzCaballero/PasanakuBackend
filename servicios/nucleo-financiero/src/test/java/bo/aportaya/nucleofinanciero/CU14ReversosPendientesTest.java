package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ReversaDirecta;
import bo.aportaya.nucleofinanciero.aplicacion.ReversosPendientes;
import bo.aportaya.nucleofinanciero.aplicacion.ReversosPendientes.Fila;
import bo.aportaya.nucleofinanciero.aplicacion.ReversosPendientes.Impedimento;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.PagosSinReversaDirectaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversosPendientesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-14 · la lectura de lo pendiente, con el rol real del servicio y contra el contra-asiento que se escribe de verdad. */
class CU14ReversosPendientesTest extends BaseDeContraAsiento {

    private final ReversosPendientes pendientes = new ReversosPendientes(
            new Datos(dsl),
            new ReversosPendientesRepositorio(),
            new ReversaDirecta(new Datos(dsl), new PagosSinReversaDirectaRepositorio(), false, false),
            new ReversoRepositorio(),
            new CuentaBilleteraRepositorio(),
            new DevolucionRepositorio());

    private ReversosPendientes.Pagina pagina(
            UUID quien, Optional<OffsetDateTime> despuesDe, Optional<UUID> despuesDeId, int limite) {
        return comoServicio(() -> pendientes.listar(despuesDe, despuesDeId, limite, operador(quien)));
    }

    /** La base se comparte: se busca la propia recorriendo las paginas. */
    private Optional<Fila> buscar(UUID quien, UUID solicitud) {
        return todas(quien).stream()
                .filter(f -> f.pendiente().solicitudId().equals(solicitud))
                .findFirst();
    }

    private List<Fila> todas(UUID quien) {
        var filas = new ArrayList<Fila>();
        Optional<OffsetDateTime> desde = Optional.empty();
        Optional<UUID> desdeId = Optional.empty();
        while (true) {
            var p = pagina(quien, desde, desdeId, 2);
            filas.addAll(p.items());
            if (!p.hayMas()) {
                return filas;
            }
            var ultima = p.items().getLast().pendiente();
            desde = Optional.of(ultima.solicitadaEn());
            desdeId = Optional.of(ultima.solicitudId());
        }
    }

    private static List<String> lineas(Fila f) {
        return f.contraAsiento().stream()
                .map(l -> l.cuentaCodigo() + "|" + l.debe() + "|" + l.haber() + "|"
                        + l.debe().moneda())
                .sorted()
                .toList();
    }

    @Test
    @DisplayName("cuadre · el asiento que se muestra es el que se escribe al autorizar, y despues ya no esta pendiente")
    void elAsientoQueSeMuestra() {
        Aplicado ap = aporteAplicado("300.00");
        UUID solicitud = solicitar(ap.transaccion(), "pend-" + UUID.randomUUID(), operador(fixtura.usuario()));
        UUID otra = fixtura.usuario();

        Fila fila = buscar(otra, solicitud).orElseThrow();

        assertThat(fila.impedimento()).isEmpty();
        assertThat(fila.pendiente().monto().toString()).isEqualTo("300.00");
        assertThat(fila.pendiente().motivo()).isEqualTo(MOTIVO);
        assertThat(fila.dejaRestitucion()).isFalse();
        assertThat(fila.contraAsiento()).isNotEmpty();
        autorizar(solicitud, otra);
        assertThat(lineas(fila))
                .containsExactlyElementsOf(
                        lineasDe(contraAsientosDe(ap.asiento()).getFirst()).stream()
                                .sorted()
                                .toList());
        assertThat(buscar(otra, solicitud)).isEmpty();
    }

    @Test
    @DisplayName("rechaza · dice por que quien mira no puede: la pidio, o tiene una billetera en la operacion")
    void porQueNoPuede() {
        Aplicado ap = aporteAplicado("120.00");
        UUID pide = fixtura.usuario();
        UUID solicitud = solicitar(ap.transaccion(), "pend-" + UUID.randomUUID(), operador(pide));
        UUID titular = dslFixtura
                .fetchOne(
                        "SELECT usuario_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?",
                        ap.aporte().billetera())
                .get(0, UUID.class);

        assertThat(buscar(pide, solicitud).orElseThrow().impedimento()).contains(Impedimento.LA_PEDISTE);
        assertThat(buscar(titular, solicitud).orElseThrow().impedimento()).contains(Impedimento.TENES_PARTE);
    }

    @Test
    @DisplayName(
            "cuadre · si a la otra billetera ya no le alcanza, avisa que no se mueve plata, y asi pasa al autorizar")
    void dejaRestitucion() {
        Aplicado ap = aporteAplicado("200.00");
        UUID solicitud = solicitar(ap.transaccion(), "pend-" + UUID.randomUUID(), operador(fixtura.usuario()));
        UUID otra = fixtura.usuario();
        sacarDelGrupo(ap.aporte().billeteraDelGrupo(), new java.math.BigDecimal("0.01"));

        assertThat(buscar(otra, solicitud).orElseThrow().dejaRestitucion()).isTrue();
        assertThat(autorizar(solicitud, otra).generaObligacionDeRestitucion()).isTrue();
    }

    @Test
    @DisplayName(
            "rls · las paginas de a dos traen todo, de la mas vieja a la mas nueva y sin repetir; el cursor a medias se rechaza")
    void paginas() {
        var mias = new ArrayList<UUID>();
        for (int i = 0; i < 5; i++) {
            mias.add(solicitar(
                    aporteAplicado("10.00").transaccion(), "pend-" + UUID.randomUUID(), operador(fixtura.usuario())));
        }
        UUID otra = fixtura.usuario();

        var ids = todas(otra).stream().map(f -> f.pendiente().solicitudId()).toList();

        assertThat(ids).doesNotHaveDuplicates().containsSubsequence(mias);
        assertThatThrownBy(() -> pagina(otra, Optional.empty(), Optional.of(UUID.randomUUID()), 2))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU14-04"));
    }
}
