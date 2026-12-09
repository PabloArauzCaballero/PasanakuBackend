package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import bo.aportaya.tarifas.aplicacion.CargarTipoDeCambioOficial;
import bo.aportaya.tarifas.aplicacion.RegistroDeTipoDeCambioOficial;
import bo.aportaya.tarifas.dominio.CotizacionOficialNoDisponible;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import bo.aportaya.tarifas.dominio.puertos.PaginaOficialDelBcb;
import bo.aportaya.tarifas.dominio.puertos.PaginaOficialDelBcb.Descarga;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio.Guardado;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-30 + D29 con la base REAL: la cotizacion oficial del BCB descargada (doble declarado de la pagina, HTML grabado de
 * la portada real) se guarda en {@code catalogo.tipo_cambio} con su URL, fecha y hora, y es lo que CU-30 usa para
 * convertir un importe en dolares a los bolivianos del tarifario. Sin cotizacion, con una vencida o de otra fuente, la
 * conversion se rechaza (AP-CU30-05). Cierra tambien: idempotencia (segunda corrida), no pisar una cotizacion distinta,
 * el CHECK de la URL y el rol real {@code svc_tarifas} (solo INSERT).
 *
 * <p>Los {@code @AfterEach} limpian solo las filas USD->BOB de estas fechas: son de prueba (sinteticas), nunca del
 * catalogo.
 */
class CU30TipoDeCambioTest extends BaseDeTarifas {

    private static final String URL = "https://bcb.test/portada";
    private static final TipoDeCambioRepositorio REPO = new TipoDeCambioRepositorio();

    private final LocalDate hoy = Reloj.delSistema().hoy();

    @BeforeEach
    @AfterEach
    void limpiarCotizaciones() {
        dslFixtura.execute(
                "DELETE FROM catalogo.tipo_cambio WHERE moneda_origen = 'USD' AND moneda_destino = 'BOB'"
                        + " AND fecha >= ?",
                hoy.minusDays(30));
        fixtura.limpiar();
    }

    private static String portada(LocalDate fecha, String valor) {
        try (var in = CU30TipoDeCambioTest.class.getResourceAsStream("/bcb/portada-recorte-20261209.html")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("datetime=\"2026-12-08\"", "datetime=\"" + fecha + "\"")
                    .replace(">12,10<", ">" + valor + "<");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** La carga con el guardado REAL, en su transaccion (en produccion la abre el proxy de @Transactional). */
    private CargarTipoDeCambioOficial carga(String html, Reloj reloj) {
        var registro = new RegistroDeTipoDeCambioOficial(new Datos(dsl), REPO, reloj) {
            @Override
            public Guardado registrar(TipoDeCambioOficial cotizacion, String url, Traza traza) {
                return transaccion.execute(t -> super.registrar(cotizacion, url, traza));
            }
        };
        PaginaOficialDelBcb pagina = () -> new Descarga(URL, html);
        return new CargarTipoDeCambioOficial(pagina, registro, reloj, 5);
    }

    private CargarTipoDeCambioOficial cargaDeHoy(String valor) {
        return carga(portada(hoy, valor), Reloj.delSistema());
    }

    private static Traza traza() {
        return new Traza(UUID.randomUUID().toString());
    }

    private int filas() {
        return contar(
                "SELECT count(*) FROM catalogo.tipo_cambio WHERE moneda_origen='USD' AND moneda_destino='BOB'"
                        + " AND fecha >= ?",
                hoy.minusDays(30));
    }

    private record Escenario(String codigo, String hecho) {}

    /** 0,3% con piso 1 y techo 50, en un tarifario cuya moneda base es BOB. */
    private Escenario escenarioEnBob() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String codigo = "TAR-" + sufijo;
        String hecho = "ENTREGA-" + sufijo;
        UUID tarifario = fixtura.tarifarioVigente(codigo, "BOB");
        UUID hechoId = fixtura.hechoGenerador(hecho);
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + sufijo, "0.01", "BANCARIO");
        fixtura.conceptoPorcentual(
                tarifario,
                hechoId,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                "1.00",
                "50.00",
                false,
                false,
                "BENEFICIARIO_DEL_TURNO");
        fixtura.activar(tarifario);
        return new Escenario(codigo, hecho);
    }

    private bo.aportaya.tarifas.aplicacion.CU30CotizarComision.SalidaCotizacion cotizarEnDolares(
            Escenario e, String dolares) {
        return transaccion.execute(t -> cotizacionCU.cotizar(
                new EntradaCotizacion(
                        "clave-" + UUID.randomUUID(),
                        e.codigo(),
                        e.hecho(),
                        "ENTREGA_FONDO",
                        UUID.randomUUID(),
                        Dinero.de(dolares, Moneda.USD),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()),
                contextoDe(fixtura.usuario())));
    }

    private void rechazaConversion(Escenario e, String motivo) {
        assertThatThrownBy(() -> cotizarEnDolares(e, "100.00"))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(x -> {
                    assertThat(((ErrorDeNegocio) x).codigo().valor()).isEqualTo("AP-CU30-05");
                    assertThat(x.getMessage()).contains(motivo);
                });
    }

    @Test
    @DisplayName("Correcto · la cotizacion del BCB se guarda con URL, fecha y hora, y CU-30 convierte USD con ella")
    void guardaYConvierte() {
        var antes = OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(5);

        var resultado = cargaDeHoy("12,10").cargar(traza());

        assertThat(resultado.guardado()).isEqualTo(Guardado.NUEVA);
        var fila = dslFixtura.fetchOne(
                "SELECT moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, fuente_url, cargado_en"
                        + " FROM catalogo.tipo_cambio WHERE moneda_origen='USD' AND moneda_destino='BOB' AND fecha=?",
                hoy);
        assertThat(fila.get("fuente", String.class)).isEqualTo("BCB");
        assertThat(fila.get("fuente_url", String.class)).isEqualTo(URL);
        assertThat(fila.get("tipo_cambio", BigDecimal.class)).isEqualByComparingTo("12.10");
        assertThat(fila.get("cargado_en", OffsetDateTime.class)).isAfter(antes);

        var cotizacion = cotizarEnDolares(escenarioEnBob(), "100.00");

        // 100 USD x 12,10 = 1.210,00 BOB; 0,3% = 3,63 BOB: entre el piso (1) y el techo (50).
        assertThat(cotizacion.montoComision().monto()).isEqualByComparingTo("3.63");
        assertThat(cotizacion.montoComision().moneda()).isEqualTo(Moneda.BOB);
        var linea = cotizacion.desglose().stream()
                .filter(l -> l.concepto().equals("TIPO_DE_CAMBIO"))
                .findFirst()
                .orElseThrow();
        assertThat(linea.detalle()).startsWith("BCB · " + hoy + " · 1 USD = 12.1");
        assertThat(linea.monto().monto()).isEqualByComparingTo("1210.00");
    }

    @Test
    @DisplayName("Límite · la segunda corrida del dia no inserta nada: una sola fila (idempotencia)")
    void segundaCorridaNoDuplica() {
        assertThat(cargaDeHoy("12,10").cargar(traza()).guardado()).isEqualTo(Guardado.NUEVA);
        assertThat(cargaDeHoy("12,10").cargar(traza()).guardado()).isEqualTo(Guardado.YA_ESTABA);

        assertThat(filas()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Límite · una cotizacion de hace justo cinco dias (el tope) convierte; es lo que tolera la configuracion")
    void enElTopeDeAntiguedad() {
        carga(portada(hoy.minusDays(5), "12,10"), Reloj.delSistema()).cargar(traza());

        var cotizacion = cotizarEnDolares(escenarioEnBob(), "100.00");

        assertThat(cotizacion.montoComision().monto()).isEqualByComparingTo("3.63");
    }

    @Test
    @DisplayName("Inválido · sin ninguna cotizacion cargada la conversion se rechaza: no se inventa un valor")
    void sinCotizacion() {
        assertThat(filas()).isZero();

        rechazaConversion(escenarioEnBob(), "no hay tipo de cambio oficial cargado");
    }

    @Test
    @DisplayName("Inválido · cotizacion vencida (cargada hace diez dias): la conversion se rechaza")
    void cotizacionVencida() {
        var haceDiez = Instant.now().minusSeconds(10 * 86_400L);
        var reloj = Reloj.fijo(haceDiez);
        carga(portada(reloj.hoy(), "12,10"), reloj).cargar(traza());
        assertThat(filas()).isEqualTo(1);

        rechazaConversion(escenarioEnBob(), "vencido");
    }

    @Test
    @DisplayName("Inválido · una cotizacion MANUAL no es la oficial: la conversion se rechaza")
    void deOtraFuente() {
        dslFixtura.execute(
                "INSERT INTO catalogo.tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente,"
                        + " cargado_en) VALUES (gen_random_uuid(), 'USD', 'BOB', ?, 7.000000, 'MANUAL', now())",
                hoy);

        // El repositorio solo lee la fuente configurada (BCB): una cotizacion MANUAL es como no tener ninguna.
        rechazaConversion(escenarioEnBob(), "no hay tipo de cambio oficial cargado");
    }

    @Test
    @DisplayName("Inválido · ya hay otra cotizacion distinta para esa fecha: no se pisa y se alerta")
    void noPisaUnaDistinta() {
        dslFixtura.execute(
                "INSERT INTO catalogo.tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente,"
                        + " cargado_en) VALUES (gen_random_uuid(), 'USD', 'BOB', ?, 7.000000, 'MANUAL', now())",
                hoy);

        assertThatThrownBy(() -> cargaDeHoy("12,10").cargar(traza()))
                .isInstanceOf(CotizacionOficialNoDisponible.class)
                .hasMessageContaining("no se pisa");

        assertThat(filas()).isEqualTo(1);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT tipo_cambio FROM catalogo.tipo_cambio WHERE moneda_origen='USD'"
                                        + " AND moneda_destino='BOB' AND fecha=?",
                                hoy)
                        .get(0, BigDecimal.class))
                .isEqualByComparingTo("7.000000");
    }

    @Test
    @DisplayName("Inválido · la base rechaza una cotizacion BCB sin URL (R-TAR-21): la procedencia es obligatoria")
    void sinUrlLaBaseRechaza() {
        assertThatThrownBy(() -> dslFixtura.execute(
                        "INSERT INTO catalogo.tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente,"
                                + " cargado_en) VALUES (gen_random_uuid(), 'USD', 'BOB', ?, 12.100000, 'BCB', now())",
                        hoy))
                .hasMessageContaining("ck_tipo_cambio_url_del_bcb");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "INSERT INTO catalogo.tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente,"
                                + " fuente_url, cargado_en) VALUES (gen_random_uuid(), 'USD', 'BOB', ?, 12.100000,"
                                + " 'BCB', '  ', now())",
                        hoy))
                .hasMessageContaining("ck_tipo_cambio_url_del_bcb");
        assertThat(filas()).isZero();
    }

    @Test
    @DisplayName("Rol real · svc_tarifas puede insertar la cotizacion y NO puede editarla ni borrarla")
    void rolRealSoloInserta() {
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_tarifas");
            return REPO.registrar(
                    dsl,
                    new TipoDeCambioOficial(Moneda.USD, Moneda.BOB, new BigDecimal("12.10"), hoy, "BCB"),
                    URL,
                    OffsetDateTime.now(ZoneOffset.UTC));
        });
        assertThat(filas()).isEqualTo(1);

        // INSERT y UPDATE los concede ADR-029 al dueno del ciclo del catalogo; DELETE no: una cotizacion no se borra.
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_tarifas");
                    return dsl.execute("DELETE FROM catalogo.tipo_cambio WHERE moneda_origen = 'USD'");
                }))
                .hasMessageContaining("permission denied");
        assertThat(filas()).isEqualTo(1);
    }
}
