package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU40EvaluarLimites;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LimiteRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ProveedorDeRetiroLocal;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CuentaDelNegocioDeSocio.EntradaCuenta;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.RetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.BilleteraDeSocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.CuentaDelNegocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.HuellaDeCuenta;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S6.M3 y M5 (CU-149) contra PostgreSQL real: el ADMIN retira el saldo liberado del socio a la cuenta verificada del
 * negocio, sin comision, reusando SolicitudDeRetiro de CU-11. publicidad (representacion y razon social) y el segundo
 * factor son DOBLES (regla 65); el proveedor es {@code ProveedorDeRetiroLocal}, el doble que ya usa CU-11 (rechaza
 * 666.66). Las salidas «ASIENTO», «IDEMPOTENCIA», «CONCURRENCIA», «REVERSA» y «CUADRE» son evidencia de la regla 91.6.
 */
class CU149RetiroDelSocioTest extends BaseDeSocios {

    static final String STEP_UP_VALIDO = "step-up-sintetico-valido-0001";

    RepresentacionDoble representacion;
    DatosDelSocioDoble datosDelSocio;
    RetirosDeSocio retirosCU;
    CU11RetirarSaldo retiroCU;
    ConsultarBilleteraDeSocio billeteraCU;
    CuentaDelNegocioDeSocio cuentaCU;
    UUID socio;
    UUID cuentaDelSocio;
    UUID puente;
    ContextoSesion admin;
    ContextoSesion sistema;

    final SegundoFactor segundoFactor = (usuario, evidencia) -> STEP_UP_VALIDO.equals(evidencia);

    @BeforeEach
    void preparar() {
        TARIFA.set(Optional.of(Dinero.cero(Moneda.BOB)));
        cuentaDeSistema("OBLIGACION_ALIADOS");
        cuentaDeSistema("PLATAFORMA_INGRESOS");
        acreditar(cuentaDeSistema("PLATAFORMA_INGRESOS"), new BigDecimal("0.01")); // deja al menos una puente
        puente = dslFixtura
                .fetchOne("SELECT id FROM nucleo_financiero.cuenta_billetera WHERE tipo = 'PUENTE_CUSTODIA'"
                        + " AND moneda = 'BOB' AND estado = 'ACTIVA' ORDER BY fecha_apertura, id LIMIT 1")
                .get(0, UUID.class);
        limitesDeRetiroEstandar();
        representacion = new RepresentacionDoble();
        datosDelSocio = new DatosDelSocioDoble();
        retirosCU = retiros(true);
        var limites = new CU40EvaluarLimites(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new LimiteRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
        retiroCU = new CU11RetirarSaldo(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new OrdenRetiroRepositorio(),
                retencionCU,
                limites,
                new LibroDeBilletera(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                puente,
                new ProveedorDeRetiroLocal(new BigDecimal("666.66"), new BigDecimal("111.11")),
                new SimpleMeterRegistry(),
                null);
        billeteraCU = new ConsultarBilleteraDeSocio(
                new Datos(dsl),
                new AccesoDeSocio(representacion),
                new CuentaBilleteraRepositorio(),
                new BilleteraDeSocioRepositorio(),
                new BanderaDeRetirosDeSocio(true),
                Reloj.delSistema());
        cuentaCU = new CuentaDelNegocioDeSocio(
                new Datos(dsl),
                new AccesoDeSocio(representacion),
                datosDelSocio,
                new CuentaDelNegocioRepositorio(),
                new HuellaDeCuenta("pimienta-sintetica-de-prueba"),
                new RegistroDeIdempotencia(),
                Reloj.delSistema(),
                Duration.ofHours(72));
        socio = UUID.randomUUID();
        admin = contextoDe(usuario());
        sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        UUID persona = usuario();
        UUID cuentaPersona = billetera(persona, "5000.00");
        ventaLiberada(persona, cuentaPersona, socio, "1000.00");
        cuentaDelSocio = dslFixtura
                .fetchOne("SELECT id FROM nucleo_financiero.cuenta_billetera WHERE socio_comercial_id = ?", socio)
                .get(0, UUID.class);
    }

    /**
     * Los limites de RETIRO para ESTANDAR (A-L2-2: el nivel de la cuenta del socio), copiados de la semilla minima
     * {@code infra/seeders/minimos/03-limites-operativos.json}; la base de prueba no trae catalogo y otras clases lo
     * vacian. Solo si faltan.
     */
    void limitesDeRetiroEstandar() {
        String[][] filas = {{"OPERACION", "2500.00", null}, {"DIA", "7000.00", "5"}, {"MES", "25000.00", "60"}};
        for (String[] f : filas) {
            if (contar(
                            "SELECT count(*) FROM catalogo.limite_operativo_billetera WHERE concepto = 'RETIRO'"
                                    + " AND nivel_debida_diligencia = 'ESTANDAR' AND ventana = ? AND activo",
                            f[0])
                    == 0) {
                dslFixtura.execute(
                        """
                        INSERT INTO catalogo.limite_operativo_billetera
                            (id, concepto, nivel_debida_diligencia, ventana, monto_maximo, cantidad_maxima,
                             moneda, base_normativa, vigente_desde, activo)
                        VALUES (gen_random_uuid(), 'RETIRO', 'ESTANDAR', ?, ?, ?, 'BOB', 'ASFI 540/2025',
                                current_date - 30, true)
                        """,
                        f[0],
                        new BigDecimal(f[1]),
                        f[2] == null ? null : Integer.valueOf(f[2]));
            }
        }
    }

    RetirosDeSocio retiros(boolean habilitados) {
        var limites = new CU40EvaluarLimites(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new LimiteRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
        return new RetirosDeSocio(
                new Datos(dsl),
                new AccesoDeSocio(representacion),
                new BanderaDeRetirosDeSocio(habilitados),
                segundoFactor,
                new CuentaBilleteraRepositorio(),
                new CuentaDelNegocioRepositorio(),
                new BilleteraDeSocioRepositorio(),
                new OrdenRetiroRepositorio(),
                retencionCU,
                limites,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                new SimpleMeterRegistry(),
                new BigDecimal("0.00"),
                new BigDecimal("5000.00"));
    }

    /** Cuenta del negocio registrada por un operador y verificada por otro (cuatro ojos), enfriamiento cumplido. */
    UUID cuentaLista() {
        var operador = contextoDe(usuario());
        var c = transaccion.execute(t -> cuentaCU.registrar(
                socio,
                new EntradaCuenta("Banco Sintetico", numeroSintetico(), "Comercial Sintetica S.R.L.", "1020304050"),
                UUID.randomUUID().toString(),
                QuienOpera.OPERADOR,
                "token-sintetico",
                operador));
        transaccion.execute(
                t -> cuentaCU.verificar(socio, true, UUID.randomUUID().toString(), contextoDe(usuario())));
        pasoElEnfriamiento(c.id());
        return c.id();
    }

    /** FIXTURA: simula que pasaron las 72 h (el reloj del caso de uso es el del sistema). */
    void pasoElEnfriamiento(UUID instrumento) {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.instrumento_fondeo SET bloqueado_hasta = now() - interval '1 minute'"
                        + " WHERE id = ?",
                instrumento);
    }

    RetirosDeSocio.Solicitado retirar(RetirosDeSocio cu, String monto, String evidencia, String clave) {
        return transaccion.execute(t -> cu.solicitar(socio, Dinero.de(monto, Moneda.BOB), evidencia, clave, admin));
    }

    RetirosDeSocio.Solicitado retirar(String monto, String clave) {
        return retirar(retirosCU, monto, STEP_UP_VALIDO, clave);
    }

    ConsultarBilleteraDeSocio.Billetera billetera() {
        return transaccion.execute(t -> billeteraCU.consultar(socio, admin));
    }

    String asiento(UUID transaccionId) {
        var filas = dslFixtura.fetch(
                """
                SELECT m.orden, c.tipo, m.sentido, m.monto
                  FROM nucleo_financiero.movimiento_billetera m
                  JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                 WHERE m.transaccion_id = ? ORDER BY m.orden
                """,
                transaccionId);
        var texto = new StringBuilder();
        BigDecimal debe = BigDecimal.ZERO;
        BigDecimal haber = BigDecimal.ZERO;
        for (var f : filas) {
            BigDecimal monto = f.get(3, BigDecimal.class);
            boolean esDebito = "DEBITO".equals(f.get(2, String.class));
            debe = esDebito ? debe.add(monto) : debe;
            haber = esDebito ? haber : haber.add(monto);
            texto.append(" | ")
                    .append(f.get(0, Integer.class))
                    .append(' ')
                    .append(f.get(1, String.class))
                    .append(esDebito ? " DEBE " : " HABER ")
                    .append(monto.toPlainString());
        }
        assertThat(debe).isEqualByComparingTo(haber);
        return texto + " | SUMA debe=" + debe.toPlainString() + " haber=" + haber.toPlainString();
    }

    String estadoDe(UUID orden) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                .get(0, String.class);
    }

    String estadoRetencion(UUID retencion) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.retencion_saldo WHERE id = ?", retencion)
                .get(0, String.class);
    }

    @Test
    @DisplayName("correcto: retiro sin comision → AUTORIZADA; instruido y confirmado → PAGADA con asiento cuadrado")
    void retiroPagado() {
        UUID destino = cuentaLista();
        var r = retirar("300.00", UUID.randomUUID().toString());

        assertThat(r.salida().estado()).isEqualTo("AUTORIZADA");
        assertThat(r.salida().costoRetiro().monto()).isEqualByComparingTo("0.00");
        assertThat(r.salida().montoNeto().monto()).isEqualByComparingTo("300.00");
        assertThat(r.destinoEnmascarado()).startsWith("****");
        var enCurso = billetera();
        assertThat(enCurso.saldo().disponible().monto()).isEqualByComparingTo("700.00");
        assertThat(enCurso.saldo().enRetiro().monto()).isEqualByComparingTo("300.00");
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT instrumento_destino_id FROM nucleo_financiero.orden_retiro WHERE id = ?",
                                r.salida().ordenRetiroId())
                        .get(0, UUID.class))
                .isEqualTo(destino);

        UUID orden = r.salida().ordenRetiroId();
        transaccion.execute(t -> retiroCU.instruirPago(orden, sistema));
        var pago = transaccion.execute(t -> retiroCU.confirmarPago(orden, sistema));

        assertThat(estadoDe(orden)).isEqualTo("PAGADA");
        assertThat(estadoRetencion(r.salida().retencionId())).isEqualTo("EJECUTADA");
        var despues = billetera();
        assertThat(despues.saldo().disponible().monto()).isEqualByComparingTo("700.00");
        assertThat(despues.saldo().enRetiro().monto()).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(cuentaDelSocio)).isEqualByComparingTo("700.00");
        System.out.println("ASIENTO | retiro del socio PAGADO 300.00 costo 0.00" + asiento(pago.transaccionId()));
        System.out.println("CUADRE | socio: 1000.00 vendido - 300.00 retirado = libro "
                + saldoDelLibro(cuentaDelSocio).toPlainString() + " = billetera disponible "
                + despues.saldo().disponible().monto().toPlainString());
    }

    @Test
    @DisplayName("limite: la misma clave devuelve la misma orden y una sola retencion; otra suma con la clave → 422")
    void idempotente() {
        cuentaLista();
        String clave = UUID.randomUUID().toString();
        var primera = retirar("100.00", clave);
        var segunda = retirar("100.00", clave);

        assertThat(segunda.salida().ordenRetiroId()).isEqualTo(primera.salida().ordenRetiroId());
        int ordenes = contar(
                "SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?", cuentaDelSocio);
        int retenciones = contar(
                "SELECT count(*) FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?"
                        + " AND referencia_tipo = 'ORDEN_RETIRO'",
                cuentaDelSocio);
        assertThat(ordenes).isEqualTo(1);
        assertThat(retenciones).isEqualTo(1);
        assertThatThrownBy(() -> retirar("150.00", clave))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-13"));
        System.out.println("IDEMPOTENCIA | solicitarRetiroDeSocio x2 misma clave -> orden "
                + primera.salida().ordenRetiroId() + " = " + segunda.salida().ordenRetiroId() + " | ordenes="
                + ordenes + " retenciones=" + retenciones + " | disponible="
                + billetera().saldo().disponible().monto().toPlainString());
    }

    @Test
    @DisplayName("limite: dos retiros simultaneos por el total → uno pasa y el otro AP-CU11-01, sin saldo negativo")
    void dosRetirosPorElTotal() throws Exception {
        cuentaLista();
        var largada = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        List<Future<Object>> resultados = new ArrayList<>();
        try {
            for (int i = 0; i < 2; i++) {
                resultados.add(hilos.submit(() -> {
                    largada.await();
                    try {
                        return retirar("1000.00", UUID.randomUUID().toString());
                    } catch (RuntimeException e) {
                        return codigo(e);
                    }
                }));
            }
            largada.countDown();
            List<Object> vistos = new ArrayList<>();
            for (var f : resultados) {
                vistos.add(f.get(60, TimeUnit.SECONDS));
            }
            long ok = vistos.stream()
                    .filter(RetirosDeSocio.Solicitado.class::isInstance)
                    .count();
            assertThat(ok).isEqualTo(1);
            assertThat(vistos).anySatisfy(v -> assertThat(String.valueOf(v)).matches("AP-CU1[13]-01"));
            assertThat(billetera().saldo().disponible().monto()).isEqualByComparingTo("0.00");
            System.out.println("CONCURRENCIA | dos retiros simultaneos de 1000.00 sobre 1000.00 -> aprobados=" + ok
                    + " | el otro="
                    + vistos.stream().filter(String.class::isInstance).toList()
                    + " | disponible="
                    + billetera().saldo().disponible().monto().toPlainString());
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    @DisplayName("reversa: el proveedor rechaza → orden RECHAZADA, retencion LIBERADA y el saldo vuelve entero")
    void proveedorRechaza() {
        cuentaLista();
        var r = retirar("666.66", UUID.randomUUID().toString());
        assertThat(billetera().saldo().disponible().monto()).isEqualByComparingTo("333.34");

        var instruccion =
                transaccion.execute(t -> retiroCU.instruirPago(r.salida().ordenRetiroId(), sistema));

        assertThat(instruccion.estado()).isEqualTo("RECHAZADA");
        assertThat(estadoDe(r.salida().ordenRetiroId())).isEqualTo("RECHAZADA");
        assertThat(estadoRetencion(r.salida().retencionId())).isEqualTo("LIBERADA");
        assertThat(billetera().saldo().disponible().monto()).isEqualByComparingTo("1000.00");
        int asientosDeRetiro = contar(
                "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE origen_id = ?",
                r.salida().ordenRetiroId());
        assertThat(asientosDeRetiro).isZero();
        System.out.println("REVERSA | proveedor rechaza 666.66 -> orden RECHAZADA, retencion LIBERADA, asientos del"
                + " retiro=" + asientosDeRetiro + " (nada que contra-asentar), disponible vuelve a "
                + billetera().saldo().disponible().monto().toPlainString());
    }

    @Test
    @DisplayName("invalido: sin step-up 422 AP-CU11-02; step-up invalido AP-CU11-07; mas que el disponible AP-CU11-01")
    void segundoFactorYSaldo() {
        cuentaLista();
        assertThatThrownBy(() -> retirar(retirosCU, "10.00", null, "a1"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-02"));
        assertThatThrownBy(() -> retirar(retirosCU, "10.00", "jwt-ajeno-o-ya-usado-xxxxx", "a2"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-07"));
        assertThatThrownBy(() -> retirar("1000.01", "a3"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-01"));
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                        cuentaDelSocio))
                .isZero();
    }

    @Test
    @DisplayName("invalido: cuenta sin verificar 409 AP-CU149-03; en enfriamiento 422 AP-CU11-03; sin cuenta 409")
    void cuentaDelNegocioNoHabilitada() {
        assertThatThrownBy(() -> retirar("10.00", "b0"))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU149-03"));

        var operador = contextoDe(usuario());
        transaccion.execute(t -> cuentaCU.registrar(
                socio,
                new EntradaCuenta("Banco Sintetico", numeroSintetico(), "Comercial Sintetica S.R.L.", "1020304050"),
                UUID.randomUUID().toString(),
                QuienOpera.OPERADOR,
                "token-sintetico",
                operador));
        assertThatThrownBy(() -> retirar("10.00", "b1"))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU149-03"));

        transaccion.execute(
                t -> cuentaCU.verificar(socio, true, UUID.randomUUID().toString(), contextoDe(usuario())));
        assertThatThrownBy(() -> retirar("10.00", "b2"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-03"));
    }

    @Test
    @DisplayName("rol y bandera: VENTAS 403 AP-CU149-02; bandera apagada 409 AP-CU149-01 sin consultar a publicidad")
    void rolYBandera() {
        cuentaLista();
        representacion.veredicto.set(new Representa(RolDelSocio.VENTAS, "ACTIVO"));
        assertThatThrownBy(() -> retirar("10.00", "c1"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-02"));

        representacion.veredicto.set(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
        int antes = representacion.consultas.get();
        assertThatThrownBy(() -> retirar(retiros(false), "10.00", STEP_UP_VALIDO, "c2"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-01"));
        assertThat(representacion.consultas.get()).isEqualTo(antes);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?",
                        cuentaDelSocio))
                .isZero();
    }

    @Test
    @DisplayName("M5 · listar: del mas nuevo al mas viejo, cursor estable; VENTAS ve; ATENCION 403 AP-CU148-01")
    void listar() {
        cuentaLista();
        for (int i = 1; i <= 3; i++) {
            retirar(i + "0.00", UUID.randomUUID().toString());
        }
        representacion.veredicto.set(new Representa(RolDelSocio.VENTAS, "ACTIVO"));
        var p1 = transaccion.execute(t -> retirosCU.listar(socio, 2, Optional.empty(), admin));
        var p2 = transaccion.execute(t -> retirosCU.listar(socio, 2, p1.proximoCursor(), admin));

        assertThat(p1.items()).hasSize(2);
        assertThat(p2.items()).hasSize(1);
        assertThat(p2.proximoCursor()).isEmpty();
        assertThat(p1.items().get(0).monto()).isEqualByComparingTo("30.00");
        assertThat(p2.items().get(0).monto()).isEqualByComparingTo("10.00");
        assertThat(p1.items().get(0).destinoEnmascarado().orElseThrow()).startsWith("****");
        assertThat(p1.items().get(0).costo()).isEqualByComparingTo("0.00");

        representacion.veredicto.set(new Representa(RolDelSocio.ATENCION, "ACTIVO"));
        assertThatThrownBy(() -> transaccion.execute(t -> retirosCU.listar(socio, 2, Optional.empty(), admin)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU148-01"));
    }
}
