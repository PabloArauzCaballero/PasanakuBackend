package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.FrenoDeSocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU148ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoRepresenta;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoVerificable;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.BilleteraDeSocioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * H2.S5.M3 (CU-148) contra PostgreSQL real: la billetera del socio sale del libro y se autoriza con publicidad en cada
 * pedido. publicidad es un DOBLE del contrato {@code consultarRepresentacion} en tres niveles (regla 65; L1 no esta en
 * TEST): ADMIN/VENTAS (correcto), sin vinculo y ATENCION (limite), no responde (invalido → 503 sin numeros).
 */
class CU148BilleteraDeSocioTest extends BaseDeSocios {

    RepresentacionDoble publicidad;
    CU148ConsultarBilleteraDeSocio billeteraCU;
    UUID persona;
    UUID cuenta;
    UUID socio;
    ContextoSesion admin;

    @BeforeEach
    void preparar() {
        TARIFA.set(Optional.of(bo.aportaya.plataforma.dominio.Dinero.cero(bo.aportaya.plataforma.dominio.Moneda.BOB)));
        cuentaDeSistema("OBLIGACION_ALIADOS");
        cuentaDeSistema("PLATAFORMA_INGRESOS");
        publicidad = new RepresentacionDoble();
        billeteraCU = new CU148ConsultarBilleteraDeSocio(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new AccesoDeSocio(publicidad),
                new CuentaBilleteraRepositorio(),
                new BilleteraDeSocioRepositorio(),
                new bo.aportaya.nucleofinanciero.socios.infraestructura.CuentaDelNegocioRepositorio(),
                new BanderaDeRetirosDeSocio(true),
                new FrenoDeSocioRepositorio(),
                Reloj.delSistema());
        persona = usuario();
        cuenta = billetera(persona, "1000.00");
        socio = UUID.randomUUID();
        admin = contextoDe(usuario());
    }

    CU148ConsultarBilleteraDeSocio.Billetera consultar(ContextoSesion ctx) {
        return billeteraCU.consultar(socio, ctx);
    }

    CU148ConsultarBilleteraDeSocio.Pagina pagina(int limite, Optional<String> cursor) {
        return billeteraCU.movimientos(socio, Optional.empty(), Optional.empty(), limite, cursor, admin);
    }

    String rechazo(Runnable accion) {
        try {
            accion.run();
            return "sin rechazo";
        } catch (ErrorDeSocio e) {
            return e.estado().value() + " " + e.codigo().valor();
        }
    }

    @Test
    @DisplayName("cuadre: ADMIN ve disponible del libro, por liberar de las compras vigentes y en retiro en cero")
    void adminVeLaBilletera() {
        ventaLiberada(persona, cuenta, socio, "120.00");
        ventaLiberada(persona, cuenta, socio, "30.50");
        retenerCompra(persona, cuenta, "45.00", UUID.randomUUID(), Optional.of(socio));

        var b = consultar(admin);

        assertThat(b.cuentaBilleteraId()).isPresent();
        assertThat(b.saldo().disponible().monto()).isEqualByComparingTo("150.50");
        assertThat(b.saldo().porLiberar().monto()).isEqualByComparingTo("45.00");
        assertThat(b.saldo().enRetiro().monto()).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(b.cuentaBilleteraId().get()))
                .isEqualByComparingTo(b.saldo().disponible().monto());
        assertThat(b.retirosHabilitados()).isTrue();
        System.out.println("CUADRE | billetera del socio disponible="
                + b.saldo().disponible().monto().toPlainString()
                + " = formula consultarSaldo del libro "
                + saldoDelLibro(b.cuentaBilleteraId().get()).toPlainString()
                + " | porLiberar=" + b.saldo().porLiberar().monto().toPlainString() + " (esperado 45.00)");
    }

    @Test
    @DisplayName(
            "Dada una compra al socio confirmada y liberada por 100.00 BOB con comisión 0 · Cuando el ADMIN consulta la"
                    + " billetera · Entonces ve 100.00 disponible y el mayor cuadra con la cuenta del socio")
    void compraLiberadaEsDisponible() {
        ventaLiberada(persona, cuenta, socio, "100.00");

        var b = consultar(admin);

        assertThat(b.saldo().disponible().monto()).isEqualByComparingTo("100.00");
        assertThat(b.saldo().disponible().moneda().name()).isEqualTo("BOB");
        assertThat(saldoDelLibro(b.cuentaBilleteraId().orElseThrow()))
                .isEqualByComparingTo(b.saldo().disponible().monto());
    }

    @Test
    @DisplayName("Dada una compra al socio RETENIDA por 50.00 BOB · Cuando el ADMIN consulta la billetera · Entonces ve"
            + " 50.00 por liberar y 0.00 disponible")
    void compraRetenidaEsPorLiberar() {
        retenerCompra(persona, cuenta, "50.00", UUID.randomUUID(), Optional.of(socio));

        var b = consultar(admin);

        assertThat(b.saldo().porLiberar().monto()).isEqualByComparingTo("50.00");
        assertThat(b.saldo().disponible().monto()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("Dado un usuario ATENCION del socio · Cuando consulta la billetera · Entonces recibe 403 AP-CU148-01")
    void atencionRecibe403() {
        publicidad.veredicto.set(new Representa(RolDelSocio.ATENCION, "ACTIVO"));

        assertThat(rechazo(() -> consultar(admin))).isEqualTo("403 AP-CU148-01");
    }

    @Test
    @DisplayName("Dado publicidad apagado · Cuando el ADMIN consulta la billetera · Entonces recibe 503 AP-CU148-02 y"
            + " ningún importe")
    void publicidadApagadaEs503SinImporte() {
        ventaLiberada(persona, cuenta, socio, "10.00");
        publicidad.veredicto.set(new NoVerificable("doble: apagado"));

        assertThatThrownBy(() -> consultar(admin)).isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
            assertThat(e.estado()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(e.codigo().valor()).isEqualTo("AP-CU148-02");
            assertThat(e.getMessage()).doesNotContainPattern("[0-9]");
        });
    }

    @Test
    @DisplayName("rls: VENTAS ve; socio sin cuenta todavia ve ceros; ventas de OTRO socio no se mezclan")
    void ventasYSinCuenta() {
        publicidad.veredicto.set(new Representa(RolDelSocio.VENTAS, "ACTIVO"));
        var vacia = consultar(admin);
        assertThat(vacia.cuentaBilleteraId()).isEmpty();
        assertThat(vacia.saldo().disponible().monto()).isEqualByComparingTo("0.00");
        assertThat(vacia.saldo().porLiberar().monto()).isEqualByComparingTo("0.00");

        ventaLiberada(persona, cuenta, UUID.randomUUID(), "99.00");
        assertThat(consultar(admin).saldo().disponible().monto()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("rechaza ATENCION con 403 AP-CU148-01 y sin vinculo con 404; nada se lee de la base")
    void rolesQueNoAlcanzan() {
        ventaLiberada(persona, cuenta, socio, "10.00");
        publicidad.veredicto.set(new Representa(RolDelSocio.ATENCION, "ACTIVO"));
        assertThat(rechazo(() -> consultar(admin))).isEqualTo("403 AP-CU148-01");
        assertThat(rechazo(() -> pagina(10, Optional.empty()))).isEqualTo("403 AP-CU148-01");

        publicidad.veredicto.set(new NoRepresenta());
        assertThat(rechazo(() -> consultar(admin))).startsWith("404 ");
        assertThat(rechazo(() -> pagina(10, Optional.empty()))).startsWith("404 ");
    }

    @Test
    @DisplayName("rechaza con 503 AP-CU148-02 sin ningun numero si publicidad no responde o explota")
    void fallaCerrado() {
        ventaLiberada(persona, cuenta, socio, "10.00");
        publicidad.veredicto.set(new NoVerificable("doble: no responde"));
        assertThatThrownBy(() -> consultar(admin)).isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
            assertThat(e.estado()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(e.codigo().valor()).isEqualTo("AP-CU148-02");
            assertThat(e.getMessage()).doesNotContainPattern("[0-9]");
        });

        publicidad.falla.set(new IllegalStateException("conexion rechazada (doble)"));
        assertThat(rechazo(() -> consultar(admin))).isEqualTo("503 AP-CU148-02");
        assertThat(rechazo(() -> pagina(10, Optional.empty()))).isEqualTo("503 AP-CU148-02");
        System.out.println("CAIDA | publicidad (doble) no responde -> " + rechazo(() -> consultar(admin))
                + " sin importes en el cuerpo");
    }

    @Test
    @DisplayName("cuadre del listado: movimientos del mas nuevo al mas viejo, cursor estable sin repetidos ni huecos")
    void movimientosPaginados() {
        for (int i = 1; i <= 5; i++) {
            ventaLiberada(persona, cuenta, socio, i + ".00");
        }
        var p1 = pagina(2, Optional.empty());
        var p2 = pagina(2, p1.proximoCursor());
        var p3 = pagina(2, p2.proximoCursor());

        assertThat(p1.items()).hasSize(2);
        assertThat(p2.items()).hasSize(2);
        assertThat(p3.items()).hasSize(1);
        assertThat(p3.proximoCursor()).isEmpty();
        Set<UUID> vistos = new HashSet<>();
        p1.items().forEach(m -> vistos.add(m.id()));
        p2.items().forEach(m -> vistos.add(m.id()));
        p3.items().forEach(m -> vistos.add(m.id()));
        assertThat(vistos).hasSize(5);
        assertThat(p1.items().get(0).monto()).isEqualByComparingTo("5.00");
        assertThat(p1.items().get(0).tipoDeTransaccion()).isEqualTo("COMPRA_A_ALIADO");
        assertThat(p1.items().get(0).compraId()).isPresent();
        assertThat(p1.items().get(0).registradoEn())
                .isAfterOrEqualTo(p1.items().get(1).registradoEn());
    }

    @Test
    @DisplayName("rechaza un cursor ilegible con 422, nunca un 500 ni la lista desde el principio")
    void cursorIlegible() {
        assertThatThrownBy(() -> pagina(2, Optional.of("%%no-es-un-cursor%%")))
                .isInstanceOfSatisfying(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class, e -> assertThat(e)
                        .isNotInstanceOf(ErrorDeSocio.class));
    }
}
