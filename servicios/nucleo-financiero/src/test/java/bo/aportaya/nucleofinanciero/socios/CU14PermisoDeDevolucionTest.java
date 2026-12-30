package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad;
import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.CargoDelReverso;
import bo.aportaya.nucleofinanciero.aplicacion.ContraAsientoDelReverso;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelNegocio.Aviso;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelReverso;
import bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.LiberarDevolucion;
import bo.aportaya.nucleofinanciero.aplicacion.ReversaDirecta;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LiberacionDeDevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudReversoRepositorio;
import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio.Vinculo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 84 en CU-14 y R-BIL-65: de un negocio frenado sale una devolucion solo con un permiso de dos personas. */
class CU14PermisoDeDevolucionTest extends BaseDeRetiroDeSocio {

    private static final String MOTIVO = "Compra sintetica no entregada, se devuelve al comprador";

    private final AtomicReference<Vinculo> vinculo = new AtomicReference<>(Vinculo.AJENA);

    private ContextoSesion pide;
    private ContextoSesion autoriza;
    private ContextoSesion cumple1;
    private ContextoSesion cumple2;

    @BeforeEach
    void personas() {
        pide = ComoElServicio.operador(contextoDe(usuario()));
        autoriza = ComoElServicio.operador(contextoDe(usuario()));
        cumple1 = ComoElServicio.operador(contextoDe(usuario()));
        cumple2 = ComoElServicio.operador(contextoDe(usuario()));
    }

    private CU14ReversarTransaccion reverso(boolean permisoHabilitado) {
        var reversos = new ReversoRepositorio();
        var asientos = new CU24RegistrarAsiento(
                new CuentaContableRepositorio(),
                new AsientoRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
        return new CU14ReversarTransaccion(
                new Datos(dsl),
                reversos,
                new SolicitudReversoRepositorio(),
                new CuentaBilleteraRepositorio(),
                new LibroDeBilletera(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                new CargoDelReverso(
                        reversos,
                        new OrdenRetiroRepositorio(),
                        new CuentaBilleteraRepositorio(),
                        Reloj.delSistema(),
                        new Outbox("nucleo_financiero")),
                new ContraAsientoDelReverso(reversos, asientos, new AsientoRepositorio()),
                bo.aportaya.nucleofinanciero.ReversosDePrueba.cuotaPorQr(),
                new FrenoDelReverso(new LiberacionDeDevolucionRepositorio(), permisoHabilitado));
    }

    private LiberarDevolucion permisos(boolean habilitado) {
        return new LiberarDevolucion(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new LiberacionDeDevolucionRepositorio(),
                new SolicitudReversoRepositorio(),
                new ReversoRepositorio(),
                (negocio, persona) -> vinculo.get(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                bo.aportaya.nucleofinanciero.aplicacion.RastrosDePrueba.delLibro(),
                habilitado);
    }

    /** Una venta liberada al socio y el reverso de esa venta pedido, a la espera de autorizacion. */
    private UUID devolucionPedida() {
        UUID persona = usuario();
        UUID venta = ventaLiberada(persona, billetera(persona, "500.00"), socio, "250.00");
        var cu = reverso(true);
        return transaccion
                .execute(t -> cu.solicitar(
                        new EntradaReverso("rev-" + UUID.randomUUID(), venta, "ERROR_OPERATIVO", MOTIVO),
                        cu.porComprobar(venta, pide),
                        pide))
                .solicitudId();
    }

    private void autorizar(boolean habilitado, UUID solicitud) {
        var cu = reverso(habilitado);
        transaccion.execute(t -> {
            var original = cu.verSolicitud(solicitud, autoriza).transaccionOriginalId();
            return cu.autorizar(solicitud, cu.porComprobar(original, autoriza), autoriza);
        });
    }

    private void frenar() {
        enPublicidad.set(java.util.Optional.of(new Freno(true, 1)));
        frenos().aplicar(new Aviso(UUID.randomUUID(), UUID.randomUUID(), socio, new Freno(true, 1)));
    }

    private int movimientos() {
        return dslFixtura
                .fetchOne("SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera")
                .get(0, Integer.class);
    }

    private static void rechaza(Runnable accion, String codigo) {
        assertThatThrownBy(accion::run).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo(codigo));
    }

    @Test
    @DisplayName(
            "Dado un reverso que sacaría plata de un negocio frenado · Cuando dos personas de Cumplimiento piden y aprueban el permiso y se autoriza el reverso · Entonces sale esa devolución, una sola vez, y el negocio sigue frenado")
    void unaSola() {
        UUID primera = devolucionPedida();
        UUID segunda = devolucionPedida();
        frenar();
        var saldo = saldoDelLibro(cuentaDelSocio);
        int movimientos = movimientos();

        rechaza(() -> autorizar(true, primera), "AP-CU14-15");
        assertThat(movimientos()).isEqualTo(movimientos);

        permisos(true).pedir(primera, MOTIVO, cumple1);
        rechaza(() -> autorizar(true, primera), "AP-CU14-15");
        assertThat(permisos(true).aprobar(primera, cumple2).estado()).isEqualTo("APROBADO");
        assertThat(permisos(true).aprobar(primera, cumple2).estado()).isEqualTo("APROBADO");

        autorizar(true, primera);

        assertThat(saldoDelLibro(cuentaDelSocio))
                .isEqualByComparingTo(saldo.subtract(new java.math.BigDecimal("250.00")));
        assertThat(billetera().saldo().disponible().monto()).as("sigue frenado").isEqualByComparingTo("0.00");
        rechaza(() -> autorizar(true, segunda), "AP-CU14-15");
        rechaza(() -> permisos(true).pedir(primera, MOTIVO, cumple1), "AP-CU14-16");
    }

    @Test
    @DisplayName(
            "Dado el permiso de una sola devolución apagado · Cuando se lo pide, o se autoriza un reverso con un permiso aprobado antes · Entonces no se pide ni se honra y no se mueve nada")
    void apagado() {
        UUID solicitud = devolucionPedida();
        frenar();
        rechaza(() -> permisos(false).pedir(solicitud, MOTIVO, cumple1), "AP-CU14-16");
        permisos(true).pedir(solicitud, MOTIVO, cumple1);
        permisos(true).aprobar(solicitud, cumple2);
        rechaza(() -> autorizar(false, solicitud), "AP-CU14-15");
    }

    @Test
    @DisplayName(
            "Dado un reverso de un negocio frenado · Cuando firma una persona sola, alguien con parte, sin poder saberlo, sin motivo o sin freno · Entonces no hay permiso")
    void noSePuede() {
        UUID solicitud = devolucionPedida();
        rechaza(() -> permisos(true).pedir(solicitud, MOTIVO, cumple1), "AP-CU14-16");
        frenar();
        rechaza(() -> permisos(true).pedir(solicitud, "corto", cumple1), "AP-CU14-16");
        rechaza(() -> permisos(true).aprobar(solicitud, cumple2), "AP-CU14-16");
        vinculo.set(Vinculo.PARTE);
        rechaza(() -> permisos(true).pedir(solicitud, MOTIVO, cumple1), "AP-CU14-17");
        vinculo.set(Vinculo.NO_SE_SABE);
        assertThatThrownBy(() -> permisos(true).pedir(solicitud, MOTIVO, cumple1))
                .isInstanceOf(ServicioNoDisponible.class);
        vinculo.set(Vinculo.AJENA);
        permisos(true).pedir(solicitud, MOTIVO, cumple1);
        rechaza(() -> permisos(true).aprobar(solicitud, cumple1), "AP-CU14-17");
        rechaza(() -> permisos(true).pedir(solicitud, MOTIVO, cumple2), "AP-CU14-16");
    }

    @Test
    @DisplayName(
            "Dado un permiso pedido · Cuando por fuera de la aplicación se lo aprueba quien lo pidió, se edita, se usa sin aprobar o se borra · Entonces la base lo rechaza")
    void laBase() {
        UUID solicitud = devolucionPedida();
        frenar();
        permisos(true).pedir(solicitud, MOTIVO, cumple1);
        for (String cambio : List.of(
                "UPDATE nucleo_financiero.liberacion_de_devolucion SET aprobada_por = pedida_por, aprobada_en = now()",
                "UPDATE nucleo_financiero.liberacion_de_devolucion SET usada_en = now()",
                "UPDATE nucleo_financiero.liberacion_de_devolucion SET motivo = 'otro motivo bien largo y distinto'",
                "DELETE FROM nucleo_financiero.liberacion_de_devolucion")) {
            assertThatThrownBy(() -> dslFixtura.execute(cambio + " WHERE solicitud_reverso_id = ?", solicitud))
                    .as(cambio)
                    .hasMessageContaining("liberacion");
        }
    }

    @Test
    @DisplayName(
            "Dado un permiso aprobado · Cuando una de las dos personas que firmaron pasa a tener parte en el negocio · Entonces no se lo puede gastar y queda sin usar")
    void firmanteConParte() {
        UUID solicitud = devolucionPedida();
        frenar();
        permisos(true).pedir(solicitud, MOTIVO, cumple1);
        permisos(true).aprobar(solicitud, cumple2);
        permisos(true).exigirFirmasAjenas(solicitud, autoriza);

        vinculo.set(Vinculo.PARTE);
        rechaza(() -> permisos(true).exigirFirmasAjenas(solicitud, autoriza), "AP-CU14-17");
        vinculo.set(Vinculo.NO_SE_SABE);
        assertThatThrownBy(() -> permisos(true).exigirFirmasAjenas(solicitud, autoriza))
                .isInstanceOf(ServicioNoDisponible.class);
    }

    /** El camino de la autorizacion por la web: la comprobacion de afuera y recien despues el segundo acto. */
    private void autorizarComoLaWeb(UUID solicitud) {
        var cu = reverso(true);
        var interes = new InteresEnLaBilletera(
                cu,
                new CU14RechazarReverso(
                        new Datos(dsl),
                        new SolicitudReversoRepositorio(),
                        new ReversoRepositorio(),
                        Reloj.delSistema()),
                org.mockito.Mockito.mock(ReversaDirecta.class),
                org.mockito.Mockito.mock(CU17BloquearPorAutoridad.class),
                (negocio, persona) -> new RepresentacionDeSocios.NoRepresenta(),
                (grupo, persona) -> java.util.Optional.of(false),
                frenos(),
                permisos(true));
        transaccion.execute(t -> {
            var pedida = cu.verSolicitud(solicitud, autoriza);
            var ajenos = interes.antesDeAutorizar(
                    solicitud, pedida.transaccionOriginalId(), pedida.solicitadaPor(), autoriza);
            return cu.autorizar(solicitud, ajenos, autoriza);
        });
    }

    @Test
    @DisplayName(
            "Dado un permiso aprobado y un firmante que pasó a tener parte · Cuando se autoriza el reverso · Entonces responde AP-CU14-17, no se mueve plata y el permiso queda sin usar")
    void autorizarConFirmanteConParte() {
        UUID solicitud = devolucionPedida();
        frenar();
        permisos(true).pedir(solicitud, MOTIVO, cumple1);
        permisos(true).aprobar(solicitud, cumple2);
        var saldo = saldoDelLibro(cuentaDelSocio);
        int movimientos = movimientos();

        vinculo.set(Vinculo.PARTE);
        rechaza(() -> autorizarComoLaWeb(solicitud), "AP-CU14-17");

        assertThat(movimientos()).isEqualTo(movimientos);
        assertThat(saldoDelLibro(cuentaDelSocio)).isEqualByComparingTo(saldo);
        vinculo.set(Vinculo.AJENA);
        autorizarComoLaWeb(solicitud);
        assertThat(movimientos()).isGreaterThan(movimientos);
    }

    @Test
    @DisplayName(
            "Dado un reverso de un negocio frenado · Cuando se mira antes de firmar · Entonces se ve el importe, la moneda y a qué billetera vuelve, y la solicitud con permiso no cambia de transacción")
    void seVeLoQueSeFirma() {
        UUID solicitud = devolucionPedida();
        UUID otra = devolucionPedida();
        frenar();
        var antes = permisos(true).ver(solicitud, "10.0.0.7", cumple1);
        assertThat(antes.estado()).isEqualTo("SIN_PEDIR");
        assertThat(antes.monto().monto()).isEqualByComparingTo("250.00");
        assertThat(antes.monto().moneda()).hasToString("BOB");
        assertThat(antes.destinos()).isNotEmpty().allSatisfy(d -> assertThat(d.tipo())
                .isNotBlank());
        permisos(true).pedir(solicitud, MOTIVO, cumple1);
        assertThat(permisos(true).ver(solicitud, "10.0.0.7", cumple2).estado()).isEqualTo("PEDIDO");

        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        UPDATE nucleo_financiero.solicitud_reverso SET transaccion_original_id =
                               (SELECT transaccion_original_id FROM nucleo_financiero.solicitud_reverso WHERE id = ?)
                         WHERE id = ?
                        """,
                        otra,
                        solicitud))
                .hasMessageContaining("R-BIL-65");
    }

    @Test
    @DisplayName("concurrencia · dos consumos a la vez del mismo permiso: uno solo lo gasta")
    void seGastaUnaVez() throws Exception {
        UUID solicitud = devolucionPedida();
        frenar();
        permisos(true).pedir(solicitud, MOTIVO, cumple1);
        permisos(true).aprobar(solicitud, cumple2);
        var repositorio = new LiberacionDeDevolucionRepositorio();
        java.util.concurrent.Callable<Boolean> gastar = () -> transaccion.execute(t -> new Datos(dsl)
                .conContexto(autoriza, d -> repositorio.consumir(d, solicitud, socio, java.time.OffsetDateTime.now())));
        var hilos = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            int gastados = 0;
            for (var f : hilos.invokeAll(List.of(gastar, gastar))) {
                gastados += f.get() ? 1 : 0;
            }
            assertThat(gastados).isEqualTo(1);
        } finally {
            hilos.shutdown();
        }
    }
}
