package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.DevolverElFondoDelGrupoPerfecto;
import bo.aportaya.garantia.aplicacion.DevolverElFondoDelGrupoPerfecto.GrupoPerfectoOtorgado;
import bo.aportaya.garantia.aplicacion.DevolverElFondoDelGrupoPerfecto.Resultado;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S7.M3 · «Grupo perfecto» devuelve el fondo ANTES (CU-29), contra PostgreSQL real. {@code grupos} (titulares) es un
 * DOBLE declarado ({@link TitularesDeEnsayo}); el reparto y el asiento son los REALES de {@code CU29DevolverFondo}.
 * Importes sinteticos. Cubre: asiento propuesto (debe = haber), idempotencia (mismo mensaje, otro mensaje del mismo
 * ciclo, fondo ya en cero), cuadre contra el saldo, redondeo del residuo y los rechazos. No cubre el broker ni que el
 * mayor acredite las billeteras (eso es de nucleo-financiero).
 */
class GrupoPerfectoDevuelveElFondoResilienciaTest extends BaseDeGarantia {

    private static final ObjectMapper JSON = new ObjectMapper();

    private DevolverElFondoDelGrupoPerfecto caso;

    @BeforeEach
    void armarElCaso() {
        titulares.restablecer();
        caso = new DevolverElFondoDelGrupoPerfecto(
                new Datos(dsl), new FondoRepositorio(), new DeudaRepositorio(), devolucionCU);
    }

    @AfterEach
    void limpiar() {
        titulares.restablecer();
        fixtura.limpiar();
    }

    private record Fondo(UUID grupoId, UUID fondoId, UUID expedienteId) {}

    /** Un fondo con {@code aportes} aportantes de 100.00 y el saldo que quedo tras las coberturas. */
    private Fondo fondo(String saldo, int aportantes) {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        UUID politica = fixtura.politica(e.grupoId(), "100.00", "50000.00", "50000.00", 3, "100000.00", 15);
        UUID fondo = fixtura.fondo(e.grupoId(), politica, saldo);
        fixtura.aportarAlFondo(fondo, e.participanteId(), "100.00", saldo);
        for (int i = 1; i < aportantes; i++) {
            fixtura.aportarAlFondo(fondo, fixtura.otroParticipante(e.grupoId()), "100.00", saldo);
        }
        return new Fondo(e.grupoId(), fondo, null);
    }

    private static GrupoPerfectoOtorgado aviso(UUID grupo) {
        return new GrupoPerfectoOtorgado(UUID.randomUUID(), UUID.randomUUID(), grupo, 1);
    }

    private Resultado ejecutar(GrupoPerfectoOtorgado e) {
        return transaccion.execute(t -> caso.ejecutar(e));
    }

    private int eventos(UUID fondo) {
        return contar(
                "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.fondo_devuelto' AND agregado_id = ?",
                fondo);
    }

    private int movimientos(UUID fondo) {
        return contar(
                "SELECT count(*)::int FROM garantia.movimiento_fondo WHERE fondo_id = ? AND tipo = 'DEVOLUCION_A_PARTICIPANTES'",
                fondo);
    }

    private BigDecimal saldo(UUID fondo) {
        return dsl.fetchOne("SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", fondo)
                .get(0, BigDecimal.class);
    }

    @Test
    @DisplayName(
            "correcto + redondeo: devuelve el fondo entre 3 aportantes (100.00 no se divide exacto: 33.33 + 33.33 + "
                    + "33.34), el asiento propuesto cuadra (debe = haber), el saldo queda en cero y no sobra un centavo")
    void devuelveYCuadra() throws Exception {
        Fondo f = fondo("100.00", 3);

        assertThat(ejecutar(aviso(f.grupoId()))).isEqualTo(Resultado.DEVUELTO);

        BigDecimal suma = dsl.fetchOne(
                        "SELECT sum(monto_a_devolver) FROM garantia.devolucion_fondo WHERE fondo_id = ?", f.fondoId())
                .get(0, BigDecimal.class);
        assertThat(suma).isEqualByComparingTo("100.00");
        assertThat(dsl.fetch(
                                "SELECT monto_a_devolver FROM garantia.devolucion_fondo WHERE fondo_id = ? ORDER BY monto_a_devolver",
                                f.fondoId())
                        .getValues(0, BigDecimal.class))
                .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactly(new BigDecimal("33.33"), new BigDecimal("33.33"), new BigDecimal("33.34"));
        assertThat(saldo(f.fondoId())).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(movimientos(f.fondoId())).isEqualTo(1);
        assertThat(eventos(f.fondoId())).isEqualTo(1);
        JsonNode carga = JSON.readTree(dsl.fetchOne(
                        "SELECT payload::text FROM garantia.evento_dominio WHERE tipo = 'garantia.fondo_devuelto' AND agregado_id = ?",
                        f.fondoId())
                .get(0, String.class));
        JsonNode partidas = carga.get("asiento").get("partidas");
        BigDecimal debe = BigDecimal.ZERO;
        BigDecimal haber = BigDecimal.ZERO;
        for (JsonNode p : partidas) {
            debe = debe.add(new BigDecimal(p.get("debe").asText()));
            haber = haber.add(new BigDecimal(p.get("haber").asText()));
        }
        assertThat(debe).isEqualByComparingTo("100.00");
        assertThat(haber).isEqualByComparingTo(debe);
        assertThat(carga.get("totalDevuelto").asText()).isEqualTo("100.00");
    }

    @Test
    @DisplayName("idempotencia: el MISMO mensaje es DUPLICADO; OTRO mensaje del mismo ciclo encuentra el fondo en cero "
            + "(YA_DEVUELTO); en ambos casos queda UN movimiento, UN evento y las mismas 3 devoluciones")
    void idempotente() {
        Fondo f = fondo("100.00", 3);
        var primero = aviso(f.grupoId());

        assertThat(ejecutar(primero)).isEqualTo(Resultado.DEVUELTO);
        assertThat(ejecutar(primero)).isEqualTo(Resultado.DUPLICADO);
        assertThat(ejecutar(aviso(f.grupoId()))).isEqualTo(Resultado.YA_DEVUELTO);

        assertThat(movimientos(f.fondoId())).isEqualTo(1);
        assertThat(eventos(f.fondoId())).isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM garantia.devolucion_fondo WHERE fondo_id = ?", f.fondoId()))
                .isEqualTo(3);
    }

    @Test
    @DisplayName(
            "limite: un grupo SIN fondo de garantia no tiene nada que devolver (SIN_FONDO) y el mensaje queda consumido")
    void sinFondo() {
        var e = aviso(UUID.randomUUID());

        assertThat(ejecutar(e)).isEqualTo(Resultado.SIN_FONDO);
        assertThat(ejecutar(e)).isEqualTo(Resultado.DUPLICADO);
    }

    @Test
    @DisplayName(
            "invalido: con una deuda VIVA con el fondo no se reparte (AP-CU29-02), no queda marca y no se escribe nada")
    void conDeudaViva() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        UUID politica = fixtura.politica(e.grupoId(), "100.00", "50000.00", "50000.00", 3, "100000.00", 15);
        UUID fondo = fixtura.fondo(e.grupoId(), politica, "100.00");
        fixtura.aportarAlFondo(fondo, e.participanteId(), "100.00", "100.00");
        UUID expediente = expedienteDe(e, usuario);
        fixturaDeDeudor.deuda(expediente, "50.00", Moneda.BOB, "VIGENTE");
        var mensaje = aviso(e.grupoId());

        assertThatThrownBy(() -> ejecutar(mensaje))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("deuda");

        assertThat(saldo(fondo)).isEqualByComparingTo("100.00");
        assertThat(movimientos(fondo)).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.evento_consumido WHERE id_evento = ?", mensaje.eventoId()))
                .isZero();
    }

    @Test
    @DisplayName(
            "invalido: si `grupos` no confirma el titular de una parte (o esta caido) no se devuelve NADA, no queda "
                    + "marca, y el MISMO mensaje reintentado se completa cuando vuelve")
    void titularNoConfirmado() {
        Fondo f = fondo("100.00", 3);
        var mensaje = aviso(f.grupoId());
        titulares.caido();

        assertThatThrownBy(() -> ejecutar(mensaje)).isInstanceOf(ServicioNoDisponible.class);

        assertThat(saldo(f.fondoId())).isEqualByComparingTo("100.00");
        assertThat(movimientos(f.fondoId())).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.evento_consumido WHERE id_evento = ?", mensaje.eventoId()))
                .isZero();
        titulares.restablecer();
        assertThat(ejecutar(mensaje)).isEqualTo(Resultado.DEVUELTO);
        assertThat(saldo(f.fondoId())).isEqualByComparingTo(BigDecimal.ZERO);
    }

    private UUID expedienteDe(FixturaDeGarantia.Escenario e, UUID usuario) {
        return transaccion
                .execute(t -> expedienteCU.declarar(
                        new bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion(
                                "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                                usuario,
                                e.participanteId(),
                                e.grupoId(),
                                e.periodoId(),
                                e.cupoId(),
                                e.obligacionId(),
                                "APORTE_IMPAGO",
                                "GRAVE",
                                "AUTOMATICO_VENCIMIENTO",
                                bo.aportaya.plataforma.dominio.Dinero.de("500.00", Moneda.BOB),
                                30,
                                true,
                                "LOG_SISTEMA",
                                "Vencido y sin pago",
                                null,
                                null),
                        contextoDe(fixtura.usuario())))
                .expedienteId();
    }
}
