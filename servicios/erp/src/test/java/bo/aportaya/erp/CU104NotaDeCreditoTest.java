package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCobro;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.erp.aplicacion.ConsultarLibrosDeErp;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp.Filtro;
import bo.aportaya.erp.aplicacion.FilasDeErp;
import bo.aportaya.erp.aplicacion.NotaDeCreditoDePublicidad;
import bo.aportaya.erp.aplicacion.NotaDeCreditoDePublicidad.Correccion;
import bo.aportaya.erp.aplicacion.NotaDeCreditoDePublicidad.NotaQueNoEntra;
import bo.aportaya.erp.infraestructura.CobranzasRepositorio;
import bo.aportaya.erp.infraestructura.LibrosRepositorio;
import bo.aportaya.erp.infraestructura.NotasDeCreditoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-104 · la nota de credito de una factura de publicidad (R-CTB-59), con {@code svc_erp} y PostgreSQL real. */
class CU104NotaDeCreditoTest extends EscenarioDeAnulacion {

    /** Vencimientos del rango 2660: ninguna otra prueba los usa, y la primera pagina es la de la cuenta. */
    private static final AtomicInteger ANIO = new AtomicInteger(2660);

    private static final String HECHO =
            "SELECT count(*)::int FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable' AND agregado_id = ?";

    private final NotaDeCreditoDePublicidad notas = new NotaDeCreditoDePublicidad(
            new Datos(dsl),
            new CobranzasRepositorio(),
            new NotasDeCreditoRepositorio(),
            new Outbox("erp"),
            Reloj.delSistema());
    private int anio;
    private UUID factura;
    private UUID cuenta;

    @BeforeEach
    void cuentaDeLaFactura() {
        anio = ANIO.incrementAndGet();
        factura = fixtura.facturaDePublicidad(UUID.randomUUID(), "125.50", "BOB");
        cuenta = conSuRol(() -> cobroCU.abrir(
                new EntradaCuenta(
                        "FACTURA_PUBLICIDAD", factura, null, new BigDecimal("125.50"), "BOB", LocalDate.of(anio, 6, 1)),
                cargador));
    }

    private static <T> T conSuRol(Callable<T> accion) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            try {
                return accion.call();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private NotaDeCreditoDePublicidad.Resultado emitir(UUID ajuste, String monto) {
        return emitir(new Correccion(ajuste, factura, new BigDecimal(monto), Moneda.BOB));
    }

    private NotaDeCreditoDePublicidad.Resultado emitir(Correccion correccion) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return conSuRol(() -> notas.emitir(correccion, sistema));
    }

    private UUID cobrar(String monto) {
        return conSuRol(() -> cobroCU.cobrar(
                        new EntradaCobro(cuenta, new BigDecimal(monto), "TRANSFERENCIA", UUID.randomUUID()), aprobador)
                .cobroId());
    }

    private FilasDeErp.CuentaPorCobrar enLaLista() {
        var desde = new Filtro<>(
                List.<String>of(), Optional.of(LocalDate.of(anio, 6, 2)), Optional.of(UUID.randomUUID()), 1);
        return conSuRol(() -> listadosCU.cuentasPorCobrar(desde, tesoreria))
                .items()
                .get(0);
    }

    private int notasDeLaCuenta() {
        return contar("SELECT count(*)::int FROM erp.nota_de_credito WHERE cuenta_por_cobrar_id = ?", cuenta);
    }

    private void noEntra(String motivo, Correccion correccion) {
        int antes = notasDeLaCuenta();
        assertThatThrownBy(() -> emitir(correccion))
                .isInstanceOf(NotaQueNoEntra.class)
                .hasMessageContaining(motivo)
                .hasMessageNotContaining(correccion.monto().toPlainString());
        assertThat(notasDeLaCuenta()).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dada una cuenta de una factura de publicidad que otra persona aprobó corregir · Cuando llega la corrección · Entonces"
                    + " la cuenta queda ACREDITADA sin saldo, no se toca, y el libro recibe su hecho una vez")
    void bajaElSaldo() {
        UUID ajuste = UUID.randomUUID();
        assertThat(emitir(ajuste, "125.50")).isEqualTo(NotaDeCreditoDePublicidad.Resultado.EMITIDA);
        assertThat(emitir(ajuste, "125.50")).isEqualTo(NotaDeCreditoDePublicidad.Resultado.YA_EMITIDA);

        assertThat(notasDeLaCuenta()).isEqualTo(1);
        var hoy = LocalDate.now(ZoneId.of("America/La_Paz"));
        var libro = conSuRol(() -> new ConsultarLibrosDeErp(new Datos(dsl), new LibrosRepositorio(), 5000)
                .del(false, hoy.getYear(), hoy.getMonthValue(), tesoreria));
        assertThat(libro.renglones())
                .filteredOn(
                        r -> "NOTA_DE_CREDITO".equals(r.clase()) && r.monto().compareTo(new BigDecimal("-125.50")) == 0)
                .as("la nota resta al sumar la columna")
                .isNotEmpty();
        var fila = enLaLista();
        assertThat(fila.cuentaPorCobrarId()).isEqualTo(cuenta);
        assertThat(fila.estado()).isEqualTo("ACREDITADA");
        assertThat(fila.monto().toString()).isEqualTo("125.50");
        assertThat(fila.cobrado().toString()).as("no entro plata").isEqualTo("0.00");
        assertThat(fila.acreditado().toString()).isEqualTo("125.50");
        assertThat(fila.saldoPendiente().toString()).isEqualTo("0.00");
        assertThat(fila.sinAsentar()).as("la cuenta y su nota").isEqualTo(2);
        enlazar("NOTA_DE_CREDITO", ajuste, "NOTA_DE_CREDITO_EMITIDA");
        assertThat(enLaLista().sinAsentar()).isEqualTo(1);
        assertThat(contar(
                        HECHO
                                + """
                         AND payload->>'hecho' = 'NOTA_DE_CREDITO_EMITIDA' AND payload->>'origenTipo' = 'NOTA_DE_CREDITO'
                         AND payload->>'moneda' = 'BOB' AND (payload->>'conceptos') LIKE '%"125.50"%'
                         AND payload->>'documentoTipo' = 'FACTURA_PUBLICIDAD' AND payload->>'documentoId' = ?::text
                        """,
                        ajuste,
                        factura.toString()))
                .isEqualTo(1);
        assertThatThrownBy(() -> cobrar("0.01")).hasMessageContaining("excede el saldo pendiente (0.00)");
    }

    @Test
    @DisplayName("concurrencia: la misma corrección seis veces a la vez deja una sola nota y un solo hecho")
    void aLaVez() throws Exception {
        UUID ajuste = UUID.randomUUID();
        try (var hilos = Executors.newFixedThreadPool(6)) {
            for (var r : hilos.invokeAll(Collections.nCopies(6, () -> emitir(ajuste, "125.50")))) {
                r.get();
            }
        }
        assertThat(notasDeLaCuenta()).isEqualTo(1);
        assertThat(contar(HECHO, ajuste)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una cuenta ya cobrada en parte · Cuando la nota dejaría un saldo a favor · Entonces no entra hasta que"
                    + " Contabilidad decida, y entra si el cobro se anula")
    void saldoAFavor() {
        UUID cobro = cobrar("25.50");
        var correccion = new Correccion(UUID.randomUUID(), factura, new BigDecimal("125.50"), Moneda.BOB);
        noEntra("saldo a favor", correccion);
        assertThat(contar(HECHO, correccion.ajusteId())).isZero();
        assertThat(enLaLista().saldoPendiente().toString()).isEqualTo("100.00");

        anular(Tipo.COBRO, cobro);
        assertThat(emitir(correccion)).isEqualTo(NotaDeCreditoDePublicidad.Resultado.EMITIDA);
        assertThat(enLaLista().estado()).isEqualTo("ACREDITADA");
    }

    @Test
    @DisplayName(
            "cuadre: una nota por parte deja cobrar justo el resto, y lo cobrado no la cuenta como plata que entró")
    void porParte() {
        emitir(UUID.randomUUID(), "25.50");
        assertThat(enLaLista().estado()).isEqualTo("PENDIENTE");
        assertThatThrownBy(() -> cobrar("100.01")).hasMessageContaining("excede el saldo pendiente (100.00)");
        var cobro = conSuRol(() -> cobroCU.cobrar(
                new EntradaCobro(cuenta, new BigDecimal("100.00"), "TRANSFERENCIA", UUID.randomUUID()), aprobador));
        assertThat(cobro.estado()).isEqualTo("COBRADA");
        assertThat(cobro.cobrado()).isEqualByComparingTo("100.00");
        assertThat(cobro.saldoPendiente()).isEqualByComparingTo("0.00");
        assertThat(enLaLista().estado()).isEqualTo("COBRADA");
    }

    @Test
    @DisplayName(
            "rechaza por R-CTB-59: otros datos con el mismo ajuste, otra moneda o una cuenta por anularse no entran; sin cuenta, se reintenta")
    void noEntran() {
        UUID ajuste = UUID.randomUUID();
        noEntra("otra moneda", new Correccion(ajuste, factura, new BigDecimal("125.50"), Moneda.USD));
        pedir(Tipo.CUENTA_POR_COBRAR, cuenta, pide);
        noEntra("por anularse", new Correccion(ajuste, factura, new BigDecimal("125.50"), Moneda.BOB));
        resolver(Tipo.CUENTA_POR_COBRAR, cuenta, Resultado.DESCARTADA, confirma);
        emitir(ajuste, "20.00");
        noEntra("otros datos", new Correccion(ajuste, factura, new BigDecimal("20.01"), Moneda.BOB));

        // Con una nota, la cuenta entera ya no se anula: el libro la restaria dos veces.
        rechaza(3, () -> pedir(Tipo.CUENTA_POR_COBRAR, cuenta, pide));
        // La correccion puede llegar antes que la cuenta: esa si se reintenta.
        assertThatThrownBy(() -> emitir(
                        new Correccion(UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("1.00"), Moneda.BOB)))
                .isExactlyInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("rechaza por R-CTB-59: la base no deja pasar una nota de más, en otra moneda, ni cambiarla o borrarla")
    void laBase() {
        String alta =
                "INSERT INTO erp.nota_de_credito (id, cuenta_por_cobrar_id, monto, moneda, emitida_en) VALUES (gen_random_uuid(), ?, ?, ?, now())";
        assertThat(rechazaLaBase(alta, cuenta, new BigDecimal("125.51"), "BOB")).contains("R-CTB-59");
        assertThat(rechazaLaBase(alta, cuenta, new BigDecimal("1.00"), "USD")).contains("R-CTB-59");
        assertThat(rechazaLaBase(alta, cuenta, new BigDecimal("0.00"), "BOB")).isNotEmpty();
        UUID ajuste = UUID.randomUUID();
        emitir(ajuste, "125.50");
        assertThat(rechazaLaBase("UPDATE erp.nota_de_credito SET monto = 1 WHERE id = ?", ajuste))
                .isNotEmpty();
        assertThat(rechazaLaBase("DELETE FROM erp.nota_de_credito WHERE id = ?", ajuste))
                .isNotEmpty();
    }

    @Test
    @DisplayName(
            "cuadre: una nota que no se informó al libro se informa en la puesta al día, con la fecha en que se emitió")
    void puestaAlDia() {
        UUID ajuste = UUID.randomUUID();
        emitir(ajuste, "125.50");
        dslFixtura.execute("DELETE FROM erp.evento_dominio WHERE agregado_id = ?", ajuste);
        var puesta = new PuestaAlDiaDeEnsayo();

        var pendiente = transaccion.execute(t -> new bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio()
                .sinInformar(dsl, Optional.empty(), 10_000).stream()
                        .filter(p -> p.id().equals(ajuste))
                        .findFirst());
        assertThat(pendiente).isPresent();
        assertThat(pendiente.get().fecha()).contains(LocalDate.now(Reloj.ZONA));
        assertThat(puesta.informar(pendiente.get(), aprobador)).isTrue();
        assertThat(contar(HECHO, ajuste)).isEqualTo(1);
    }
}
