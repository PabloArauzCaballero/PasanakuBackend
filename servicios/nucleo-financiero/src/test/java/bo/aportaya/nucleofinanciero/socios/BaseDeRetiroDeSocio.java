package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU40EvaluarLimites;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelNegocio;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.FrenoDeSocioRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LimiteRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU148ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio.EntradaCuenta;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149RetirarSaldoDelSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ConfirmacionDeCuentaDelNegocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ConfirmacionDeRetiroDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/**
 * El armado comun de las pruebas del retiro del socio (CU-149): dobles, casos de uso y una cuenta del negocio lista.
 */
abstract class BaseDeRetiroDeSocio extends BaseDeSocios {

    static final String STEP_UP_VALIDO = "step-up-sintetico-valido-0001";

    RepresentacionDoble representacion;
    DatosDelSocioDoble datosDelSocio;
    CU149RetirarSaldoDelSocio retirosCU;
    CU11RetirarSaldo retiroCU;
    CU148ConsultarBilleteraDeSocio billeteraCU;
    CU149CuentaDelNegocioDeSocio cuentaCU;
    /** Los limites del catalogo que ESTA prueba inserto (H9 de R0 #636): se borran en {@link #limpiarLimites()}. */
    final List<UUID> limitesInsertados = new ArrayList<>();

    /** Lo que contesta publicidad (E7) si se le pregunta por el negocio; vacio = no contesta. */
    final AtomicReference<Optional<Freno>> enPublicidad = new AtomicReference<>(Optional.of(new Freno(false, 0)));

    UUID socio;
    UUID cuentaDelSocio;
    UUID puente;
    ContextoSesion admin;
    ContextoSesion sistema;

    /** Invariante 6 (ADR-022): cierto si el step-up se verifico (y consumio) con una transaccion de base abierta. */
    final AtomicBoolean stepUpConTransaccion = new AtomicBoolean();

    final SegundoFactor segundoFactor = new SegundoFactorDoble(STEP_UP_VALIDO, stepUpConTransaccion);

    @BeforeEach
    void preparar() {
        TARIFA.set(Optional.of(Dinero.cero(Moneda.BOB)));
        cuentaDeSistema("OBLIGACION_ALIADOS");
        cuentaDeSistema("PLATAFORMA_INGRESOS");
        acreditar(cuentaDeSistema("PLATAFORMA_INGRESOS"), new BigDecimal("0.01")); // deja al menos una puente
        puente = dslFixtura
                .fetchOne(
                        """
                    SELECT id FROM nucleo_financiero.cuenta_billetera WHERE tipo = 'PUENTE_CUSTODIA'
                    AND moneda = 'BOB' AND estado = 'ACTIVA' ORDER BY fecha_apertura, id LIMIT 1
                    """)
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
                new SimpleMeterRegistry(),
                new bo.aportaya.nucleofinanciero.infraestructura.MonitoreoDeRetirosPorMonto(),
                // El retiro del socio no asienta aca: sin mapeo a proposito, si lo intentara fallaria.
                new bo.aportaya.nucleofinanciero.aplicacion.AsientoEspejoDeSalida(
                        null, new CuentaBilleteraRepositorio(), null, (logica, moneda) -> Optional.empty()));
        billeteraCU = new CU148ConsultarBilleteraDeSocio(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new AccesoDeSocio(representacion),
                new CuentaBilleteraRepositorio(),
                new BilleteraDeSocioRepositorio(),
                new CuentaDelNegocioRepositorio(),
                new BanderaDeRetirosDeSocio(true),
                new FrenoDeSocioRepositorio(),
                Reloj.delSistema());
        cuentaCU = new CU149CuentaDelNegocioDeSocio(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new AccesoDeSocio(representacion),
                datosDelSocio,
                new ConfirmacionDeCuentaDelNegocio(
                        segundoFactor, new EvidenciaMfaConsumidaRepositorio(), Reloj.delSistema()),
                new CuentaDelNegocioRepositorio(),
                new HuellaDeCuenta("pimienta-sintetica-de-prueba"),
                new RegistroDeIdempotencia(),
                Reloj.delSistema(),
                new bo.aportaya.plataforma.mensajeria.Outbox("nucleo_financiero"),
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
     * vacian. Solo si faltan, y los que inserta los borra al terminar ({@link #limpiarLimites()}): las pruebas de CU-11
     * asumen el catalogo vacio (H9 de R0 #636).
     */
    void limitesDeRetiroEstandar() {
        String[][] filas = {{"OPERACION", "2500.00", null}, {"DIA", "7000.00", "5"}, {"MES", "25000.00", "60"}};
        for (String[] f : filas) {
            if (contar(
                            """
                            SELECT count(*) FROM catalogo.limite_operativo_billetera WHERE concepto = 'RETIRO'
                            AND nivel_debida_diligencia = 'ESTANDAR' AND ventana = ? AND activo
                            """,
                            f[0])
                    == 0) {
                UUID id = UUID.randomUUID();
                dslFixtura.execute(
                        """
                        INSERT INTO catalogo.limite_operativo_billetera
                            (id, concepto, nivel_debida_diligencia, ventana, monto_maximo, cantidad_maxima,
                             moneda, base_normativa, vigente_desde, activo)
                        VALUES (?, 'RETIRO', 'ESTANDAR', ?, ?, ?, 'BOB', 'ASFI 540/2025',
                                current_date - 30, true)
                        """,
                        id,
                        f[0],
                        new BigDecimal(f[1]),
                        f[2] == null ? null : Integer.valueOf(f[2]));
                limitesInsertados.add(id);
            }
        }
    }

    /**
     * Borra los limites que esta prueba inserto y, antes, los consumos que los referencian (FK RESTRICT): solo los de
     * ESOS limites, que solo existen por esta prueba. Es lo que hace {@code FixturaDeBilletera} con CU-11.
     */
    @AfterEach
    void limpiarLimites() {
        for (UUID id : limitesInsertados) {
            dslFixtura.execute("DELETE FROM nucleo_financiero.consumo_limite WHERE limite_id = ?", id);
            dslFixtura.execute("DELETE FROM catalogo.limite_operativo_billetera WHERE id = ?", id);
        }
        limitesInsertados.clear();
    }

    FrenoDelNegocio frenos() {
        return frenosSegun(enPublicidad::get);
    }

    static FrenoDelNegocio frenosSegun(Supplier<Optional<Freno>> publicidad) {
        return new FrenoDelNegocio(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new FrenoDeSocioRepositorio(),
                id -> publicidad.get(),
                Reloj.delSistema());
    }

    CU149RetirarSaldoDelSocio retiros(boolean habilitados) {
        return retiros(habilitados, segundoFactor, true);
    }

    CU149RetirarSaldoDelSocio retiros(boolean habilitados, SegundoFactor factor, boolean exigirLigada) {
        var limites = new CU40EvaluarLimites(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new LimiteRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
        return new CU149RetirarSaldoDelSocio(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new AccesoDeSocio(representacion),
                new BanderaDeRetirosDeSocio(habilitados),
                new ConfirmacionDeRetiroDeSocio(
                        factor,
                        new CuentaBilleteraRepositorio(),
                        new OrdenRetiroRepositorio(),
                        new EvidenciaMfaConsumidaRepositorio(),
                        Reloj.delSistema(),
                        new SimpleMeterRegistry(),
                        exigirLigada),
                frenos(),
                new CuentaBilleteraRepositorio(),
                new CuentaDelNegocioRepositorio(),
                new BilleteraDeSocioRepositorio(),
                new OrdenRetiroRepositorio(),
                retencionCU,
                limites,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                new SimpleMeterRegistry(),
                new BigDecimal("0.00"));
    }

    /** Cuenta del negocio registrada por un operador y verificada por otro (cuatro ojos), enfriamiento cumplido. */
    UUID cuentaLista() {
        var operador = contextoDe(usuario());
        var c = cuentaCU.registrar(
                socio,
                new EntradaCuenta("Banco Sintetico", numeroSintetico(), "Comercial Sintetica S.R.L.", "1020304050"),
                UUID.randomUUID().toString(),
                QuienOpera.OPERADOR,
                "token-sintetico",
                operador);
        cuentaCU.verificar(socio, true, UUID.randomUUID().toString(), contextoDe(usuario()));
        pasoElEnfriamiento(c.id());
        return c.id();
    }

    /** FIXTURA: simula que pasaron las 72 h (el reloj del caso de uso es el del sistema). */
    void pasoElEnfriamiento(UUID instrumento) {
        dslFixtura.execute(
                """
                UPDATE nucleo_financiero.instrumento_fondeo SET bloqueado_hasta = now() - interval '1 minute'
                WHERE id = ?
                """,
                instrumento);
    }

    CU149RetirarSaldoDelSocio.Solicitado retirar(
            CU149RetirarSaldoDelSocio cu, String monto, String evidencia, String clave) {
        // Dice que es otro: estas pruebas piden varios iguales. El aviso lo mira CU149RetiroIgualTest.
        return cu.solicitar(socio, Dinero.de(monto, Moneda.BOB), evidencia, clave, true, admin);
    }

    CU149RetirarSaldoDelSocio.Solicitado retirar(String monto, String clave) {
        return retirar(retirosCU, monto, STEP_UP_VALIDO, clave);
    }

    CU148ConsultarBilleteraDeSocio.Billetera billetera() {
        return billeteraCU.consultar(socio, admin);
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
}
