package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU29DevolverFondo.EntradaDevolucion;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D24 / mayor H1.S2.M4 · la devolucion del fondo dice A QUIEN le vuelve cuanto (usuario por beneficiario) para que el
 * mayor acredite cada billetera. {@code grupos} se simula con un DOBLE (regla 65) en tres niveles del contrato
 * «participante -> usuario»: correcto, limite (fondo en cero) e invalido (sin titular / servicio caido).
 */
class CU29TitularesTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        titulares.restablecer();
        fixtura.limpiar();
    }

    private record Caso(UUID grupoId, UUID fondoId, List<UUID> participantes) {}

    private Caso caso(String saldo, String... aportes) {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        UUID politica = fixtura.politica(escenario.grupoId(), "100.00", "50000.00", "50000.00", 3, "100000.00", 15);
        UUID fondo = fixtura.fondo(escenario.grupoId(), politica, saldo);
        var participantes = new java.util.ArrayList<UUID>();
        participantes.add(escenario.participanteId());
        fixtura.aportarAlFondo(fondo, escenario.participanteId(), aportes[0], saldo);
        for (int i = 1; i < aportes.length; i++) {
            UUID otro = fixtura.otroParticipante(escenario.grupoId());
            participantes.add(otro);
            fixtura.aportarAlFondo(fondo, otro, aportes[i], saldo);
        }
        return new Caso(escenario.grupoId(), fondo, participantes);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> devolucionesDelEvento(UUID fondoId) throws Exception {
        String json = dsl.fetchOne(
                        "SELECT payload::text FROM garantia.evento_dominio WHERE tipo = 'garantia.fondo_devuelto'"
                                + " AND agregado_id = ?",
                        fondoId)
                .get(0, String.class);
        Map<String, Object> carga = new ObjectMapper().readValue(json, Map.class);
        return (List<Map<String, Object>>) carga.get("devoluciones");
    }

    @Test
    @DisplayName(
            "cuadre (correcto): el evento lleva usuario y monto por beneficiario y la suma cierra con el total devuelto")
    void correcto() throws Exception {
        Caso c = caso("100.00", "300.00", "100.00");

        transaccion.execute(
                t -> devolucionCU.devolver(new EntradaDevolucion(c.grupoId(), true, 0), contextoDe(fixtura.usuario())));

        var devoluciones = devolucionesDelEvento(c.fondoId());
        assertThat(devoluciones).hasSize(2);
        assertThat(devoluciones).allSatisfy(d -> {
            UUID participante = UUID.fromString((String) d.get("participanteId"));
            assertThat(c.participantes()).contains(participante);
            assertThat(d.get("usuarioId"))
                    .isEqualTo(TitularesDeEnsayo.usuarioEsperadoDe(participante).toString());
            assertThat(d.get("moneda")).isEqualTo("BOB");
        });
        BigDecimal suma = devoluciones.stream()
                .map(d -> new BigDecimal((String) d.get("monto")))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(suma).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName(
            "reintento (limite): un fondo ya en cero no emite otro evento (no hay billetera que acreditar dos veces)")
    void limiteFondoEnCero() {
        Caso c = caso("200.00", "200.00");
        transaccion.execute(
                t -> devolucionCU.devolver(new EntradaDevolucion(c.grupoId(), true, 0), contextoDe(fixtura.usuario())));
        transaccion.execute(
                t -> devolucionCU.devolver(new EntradaDevolucion(c.grupoId(), true, 0), contextoDe(fixtura.usuario())));

        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.fondo_devuelto' AND agregado_id = ?",
                        c.fondoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza (invalido): si `grupos` no conoce al titular de uno, no se devuelve NADA y se puede reintentar")
    void invalidoSinTitular() {
        Caso c = caso("100.00", "300.00", "100.00");
        titulares.sinTitular(c.participantes().get(1));

        assertThatThrownBy(() -> transaccion.execute(t -> devolucionCU.devolver(
                        new EntradaDevolucion(c.grupoId(), true, 0), contextoDe(fixtura.usuario()))))
                .isInstanceOf(ServicioNoDisponible.class);

        assertNadaSeEscribio(c);

        // Al volver `grupos`, el mismo pedido se completa: falla cerrado y es reintentable.
        titulares.restablecer();
        transaccion.execute(
                t -> devolucionCU.devolver(new EntradaDevolucion(c.grupoId(), true, 0), contextoDe(fixtura.usuario())));
        assertThat(contar("SELECT count(*)::int FROM garantia.devolucion_fondo WHERE fondo_id = ?", c.fondoId()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza (invalido): `grupos` caido (excepcion) se trata como «no se sabe»: nada se escribe")
    void invalidoGruposCaido() {
        Caso c = caso("200.00", "200.00");
        titulares.caido();

        assertThatThrownBy(() -> transaccion.execute(t -> devolucionCU.devolver(
                        new EntradaDevolucion(c.grupoId(), true, 0), contextoDe(fixtura.usuario()))))
                .isInstanceOf(ServicioNoDisponible.class);

        assertNadaSeEscribio(c);
    }

    private void assertNadaSeEscribio(Caso c) {
        assertThat(contar("SELECT count(*)::int FROM garantia.devolucion_fondo WHERE fondo_id = ?", c.fondoId()))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.fondo_devuelto' AND agregado_id = ?",
                        c.fondoId()))
                .isZero();
        assertThat(dsl.fetchOne("SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondoId())
                        .get("saldo_disponible", BigDecimal.class))
                .isPositive();
    }
}
