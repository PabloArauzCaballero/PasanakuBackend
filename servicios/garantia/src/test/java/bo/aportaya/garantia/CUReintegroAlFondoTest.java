package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AnotarElAporteAlFondo;
import bo.aportaya.garantia.aplicacion.AporteAlFondoDelModeloA;
import bo.aportaya.garantia.aplicacion.PedirElAporteAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Resultado;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Vuelta;
import bo.aportaya.garantia.dominio.puertos.NivelDelParticipante;
import bo.aportaya.garantia.infraestructura.AporteDelFondoRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaDeLaCuotaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.ParametrosDelModeloA;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.ObjectProvider;

/** Modelo A · lo que vuelve al fondo y lo que entra como aporte. El registro y el nivel son dobles. Datos sinteticos. */
class CUReintegroAlFondoTest extends BaseDeCobertura {

    private final DeudaDeLaCuotaRepositorio porCuota = new DeudaDeLaCuotaRepositorio();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private AnotarElAporteAlFondo anotador() {
        return new AnotarElAporteAlFondo(
                new Datos(dsl), new FondoRepositorio(), new AporteDelFondoRepositorio(), porCuota, Reloj.delSistema());
    }

    private ReintegrarAlFondo reintegros() {
        return new ReintegrarAlFondo(
                new Datos(dsl),
                new DeudaRepositorio(),
                porCuota,
                new FondoRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema(),
                anotador());
    }

    private Caso cubierto() {
        Caso c = caso("200.00");
        cubrir(cuota(c, "50.00", 1));
        return c;
    }

    private static Vuelta vuelta(Caso c, UUID referencia, String monto) {
        return new Vuelta(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.obligacion(),
                referencia,
                c.participante(),
                Dinero.de(monto, Moneda.BOB));
    }

    private Resultado reposicion(Vuelta v) {
        return transaccion.execute(t -> reintegros().reposicion(v));
    }

    private Resultado reversar(UUID transaccionId) {
        return transaccion.execute(t -> reintegros().reversar(UUID.randomUUID(), UUID.randomUUID(), transaccionId));
    }

    private BigDecimal debe(Caso c) {
        return dslFixtura
                .fetchOne(
                        "SELECT saldo_actual FROM garantia.deuda_participante WHERE participante_id = ?",
                        c.participante())
                .get(0, BigDecimal.class);
    }

    @Test
    @DisplayName("idempotencia: la reposicion abona la deuda una vez, repetida o republicada")
    void reposicionUnaVez() {
        Caso c = cubierto();
        UUID transaccionId = UUID.randomUUID();
        Vuelta v = vuelta(c, transaccionId, "50.00");

        assertThat(reposicion(v)).isEqualTo(Resultado.ABONADO);
        assertThat(reposicion(v)).isEqualTo(Resultado.DUPLICADO);
        assertThat(reposicion(vuelta(c, transaccionId, "50.00"))).isNotEqualTo(Resultado.ABONADO);

        assertThat(debe(c)).isEqualByComparingTo("0.00");
        assertThat(saldo(c)).isEqualByComparingTo("200.00");
    }

    @Test
    @DisplayName("cuadre: el sobrante abona y propone mover del pozo al fondo")
    void sobrante() {
        Caso c = cubierto();
        UUID cobertura = UUID.randomUUID();

        transaccion.execute(t -> reintegros().sobrante(vuelta(c, cobertura, "20.00")));

        assertThat(debe(c)).isEqualByComparingTo("30.00");
        assertThat(saldo(c)).isEqualByComparingTo("170.00");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = ? AND payload ->> 'coberturaId' = ?",
                        ReintegrarAlFondo.REINTEGRADA,
                        cobertura.toString()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: la reversa de la reposicion devuelve la deuda una sola vez")
    void reversa() {
        Caso c = cubierto();
        UUID transaccionId = UUID.randomUUID();
        reposicion(vuelta(c, transaccionId, "50.00"));

        assertThat(reversar(transaccionId)).isEqualTo(Resultado.REVERTIDO);
        assertThat(reversar(transaccionId)).isEqualTo(Resultado.DUPLICADO);

        assertThat(debe(c)).isEqualByComparingTo("50.00");
        assertThat(saldo(c)).isEqualByComparingTo("150.00");
    }

    @Test
    @DisplayName("fuera de orden: la reversa que llega antes impide el abono")
    void reversaAntes() {
        Caso c = cubierto();
        UUID transaccionId = UUID.randomUUID();

        reversar(transaccionId);

        assertThat(reposicion(vuelta(c, transaccionId, "50.00"))).isEqualTo(Resultado.REVERSADO_ANTES);
        assertThat(debe(c)).isEqualByComparingTo("50.00");
        assertThat(saldo(c)).isEqualByComparingTo("150.00");
    }

    private AnotarElAporteAlFondo.Resultado anotar(Caso c, UUID transaccionId) {
        return transaccion.execute(t -> anotador()
                .anotar(new AnotarElAporteAlFondo.Pagado(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        c.grupo(),
                        c.participante(),
                        transaccionId,
                        Dinero.de("10.00", Moneda.BOB))));
    }

    @Test
    @DisplayName("cuadre: el aporte al fondo se anota una vez a nombre de quien pago, y su reversa lo resta")
    void aporteYReversa() {
        Caso c = caso("200.00");
        UUID transaccionId = UUID.randomUUID();

        assertThat(anotar(c, transaccionId)).isEqualTo(AnotarElAporteAlFondo.Resultado.ANOTADO);
        assertThat(anotar(c, transaccionId)).isEqualTo(AnotarElAporteAlFondo.Resultado.DUPLICADO);
        assertThat(saldo(c)).isEqualByComparingTo("210.00");
        assertThat(aportado(c)).isEqualByComparingTo("210.00");

        assertThat(reversar(transaccionId)).isEqualTo(Resultado.REVERTIDO);
        assertThat(saldo(c)).isEqualByComparingTo("200.00");
        assertThat(aportado(c)).isEqualByComparingTo("200.00");
    }

    private BigDecimal aportado(Caso c) {
        return new FondoRepositorio()
                .aportantes(dslFixtura, c.fondo(), Moneda.BOB).stream()
                        .map(a -> a.aportado().monto())
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @SuppressWarnings("unchecked")
    private PedirElAporteAlFondo pedidor(NivelDelParticipante niveles) {
        var parametros = Mockito.mock(ParametrosDelModeloA.class);
        Mockito.when(parametros.porcentajeDelFondoPorNivel()).thenReturn(Map.of("SEMILLA", new BigDecimal("2")));
        ObjectProvider<NivelDelParticipante> proveedor = Mockito.mock(ObjectProvider.class);
        Mockito.when(proveedor.getIfAvailable()).thenReturn(niveles);
        return new PedirElAporteAlFondo(
                new Datos(dsl),
                new AporteAlFondoDelModeloA(parametros, (grupo, moneda) -> Optional.empty()),
                new AporteDelFondoRepositorio(),
                proveedor,
                new Outbox("garantia"),
                Reloj.delSistema());
    }

    private static PedirElAporteAlFondo.Periodo periodo(UUID grupoId, String cuota) {
        return new PedirElAporteAlFondo.Periodo(
                UUID.randomUUID(),
                UUID.randomUUID(),
                grupoId,
                UUID.randomUUID(),
                Reloj.delSistema().hoy().plusDays(5),
                Reloj.delSistema().hoy().plusDays(8),
                OffsetDateTime.parse("2027-01-01T00:00:00-04:00"),
                List.of(new PedirElAporteAlFondo.Cupo(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Dinero.de(cuota, Moneda.BOB))));
    }

    @Test
    @DisplayName("limite y rechaza: pide el porcentaje del nivel; cero no pide; sin nivel no se calcula nada")
    void pedir() {
        NivelDelParticipante semilla = (usuario, instante) -> Optional.of("SEMILLA");
        UUID grupo = UUID.randomUUID();
        var p = periodo(grupo, "500.00");

        assertThat(transaccion.execute(t -> pedidor(semilla).pedir(p)).intValue())
                .isEqualTo(1);
        assertThat(transaccion.execute(t -> pedidor(semilla).pedir(p)).intValue())
                .isZero();
        assertThat(transaccion
                        .execute(t -> pedidor(semilla).pedir(periodo(grupo, "0.20")))
                        .intValue())
                .isZero();
        assertThat(dslFixtura
                        .fetchOne(
                                """
                                SELECT payload ->> 'monto' FROM garantia.evento_dominio
                                 WHERE tipo = ? AND payload ->> 'grupoId' = ?
                                """,
                                PedirElAporteAlFondo.CALCULADO,
                                grupo.toString())
                        .get(0, String.class))
                .isEqualTo("10.00");
        assertThatThrownBy(() -> transaccion.execute(
                        t -> pedidor((u, i) -> Optional.empty()).pedir(periodo(grupo, "500.00"))))
                .isInstanceOf(IllegalStateException.class);
    }

    private String partidas(Caso c) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT COALESCE(string_agg(referencia_tipo || ' ' || monto, ', ' ORDER BY referencia_tipo, monto DESC), '')
                          FROM garantia.movimiento_fondo
                         WHERE fondo_id = ? AND (referencia_tipo LIKE 'PARTIDA%' OR referencia_tipo LIKE 'ANULA%')
                        """,
                        c.fondo())
                .get(0, String.class);
    }

    @Test
    @DisplayName("limite: el excedente queda a aclarar una vez, sin tocar el saldo, y su reversa lo anula")
    void excedente() {
        Caso c = cubierto();
        UUID transaccionId = UUID.randomUUID();
        Vuelta v = vuelta(c, transaccionId, "80.00");

        assertThat(reposicion(v)).isEqualTo(Resultado.ABONADO);
        assertThat(reposicion(vuelta(c, transaccionId, "80.00"))).isEqualTo(Resultado.DUPLICADO);
        assertThat(debe(c)).isEqualByComparingTo("0.00");
        assertThat(saldo(c)).isEqualByComparingTo("200.00");
        assertThat(partidas(c)).isEqualTo("PARTIDA_EN_FONDO 30.00");

        assertThat(reversar(transaccionId)).isEqualTo(Resultado.REVERTIDO);
        assertThat(saldo(c)).isEqualByComparingTo("150.00");
        assertThat(partidas(c)).isEqualTo("ANULA_EN_FONDO 30.00, PARTIDA_EN_FONDO 30.00");
        // Una entrega tardia del mismo cobro, con otro evento, no vuelve a imputar.
        assertThat(reposicion(vuelta(c, transaccionId, "80.00"))).isEqualTo(Resultado.REVERSADO_ANTES);
        assertThat(saldo(c)).isEqualByComparingTo("150.00");
    }

    @Test
    @DisplayName("limite: un pago sin deuda queda entero a aclarar y un aporte tras el cierre tambien")
    void sinDondeImputar() {
        Caso c = cubierto();
        reposicion(vuelta(c, UUID.randomUUID(), "50.00"));

        assertThat(reposicion(vuelta(c, UUID.randomUUID(), "25.00"))).isEqualTo(Resultado.SIN_DEUDA);
        dslFixtura.execute("UPDATE garantia.fondo_garantia SET estado = 'CERRADO' WHERE id = ?", c.fondo());
        assertThat(anotar(c, UUID.randomUUID())).isEqualTo(AnotarElAporteAlFondo.Resultado.SIN_FONDO_ACTIVO);

        assertThat(partidas(c)).isEqualTo("PARTIDA_EN_FONDO 25.00, PARTIDA_EN_FONDO 10.00");
        // ALR-86: la persona que tiene que mirarlo se entera.
        assertThat(contar(
                        "SELECT count(*) FROM aportes.fn_ops_fondos_de_grupo_con_problema() WHERE motivo = ?",
                        "PARTIDA_A_ACLARAR"))
                .isEqualTo(1);
    }
}
