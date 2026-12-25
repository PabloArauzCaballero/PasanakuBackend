package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.RepartoDeCorreos;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Motivo;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos.Lugar;
import bo.aportaya.identidad.infraestructura.CodigosDeDesafioEnBase;
import bo.aportaya.identidad.infraestructura.CupoDeCorreosEnBase;
import bo.aportaya.identidad.infraestructura.DesafioLocal;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.plataforma.datos.Datos;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.ResourceAccessException;

/** Condicion 158 · el contador comun de los correos de identidad, contra PostgreSQL real y con el rol REAL del servicio. */
class CupoDeCorreosRepositorioTest extends BaseDeAccesoDeOperador {

    /** alta 10 · recuperacion 2 · ingreso 8 · interno 4 = 24; por persona 5, por red 7. */
    private static final RepartoDeCorreos CHICO = new RepartoDeCorreos(10, 2, 8, 4, 5, 7, 80);

    private final AtomicReference<Instant> hora = new AtomicReference<>(Instant.now());

    @Override
    protected RepartoDeCorreos reparto() {
        return CHICO;
    }

    @BeforeEach
    void vaciar() {
        dsl.execute("DELETE FROM identidad.envio_de_correo");
    }

    private GestorComoServicio gestor() {
        return new GestorComoServicio(transaccion.getTransactionManager(), dsl);
    }

    private CupoDeCorreosEnBase replica() {
        return PiezasDeOperador.cupo(new Datos(dsl), gestor(), hora::get, CHICO);
    }

    private Lugar alta(CupoDeCorreosEnBase cupo, String ip) {
        return new TransactionTemplate(gestor()).execute(t -> cupo.pedir(dsl, Parte.ALTA, null, ip));
    }

    private Lugar recuperar(UUID usuario) {
        return new TransactionTemplate(gestor()).execute(t -> replica().pedir(dsl, Parte.RECUPERACION, usuario, null));
    }

    private void agotarLoDeLosDemas() {
        for (int i = 0; i < 40; i++) {
            alta(replica(), "198.51.100." + i);
            recuperar(persona());
            replica().paraIngresar(persona());
        }
        assertThat(contar("SELECT count(*) FROM identidad.envio_de_correo")).isEqualTo(10 + 2 + 8);
    }

    private final List<UUID> creadas = new ArrayList<>();

    private UUID persona() {
        UUID id = fixtura.usuario(TelefonosDePrueba.unico());
        creadas.add(id);
        return id;
    }

    /** El tope del piloto es de toda la corrida (AP-CU01-14): lo que esta clase crea se da de baja al terminar. */
    @AfterEach
    void liberarElPiloto() {
        creadas.forEach(id -> dsl.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE id = ?", id));
    }

    @Test
    @DisplayName(
            "correcto · con el alta y todo lo demas en su tope, el codigo de ingreso del personal y su invitacion salen")
    void loReservadoSiempreSale() {
        UUID operador = operadorSinAutenticador(TelefonosDePrueba.unico());
        UUID nuevo = operadorConClaveInutilizable(TelefonosDePrueba.unico());
        agotarLoDeLosDemas();
        assertThat(alta(replica(), "203.0.113.9").motivo()).isEqualTo(Motivo.PARTE);

        ingresar(operador, CLAVE, null, null);
        assertThat(codigos.enviados).as("el codigo de ingreso del personal").hasSize(1);
        emitirComoServicio(nuevo, AlcanceDeCuenta.ALTA);
        assertThat(correo.enlaces).as("la invitacion").hasSize(1);
    }

    @Test
    @DisplayName("limite · una sola cuenta del personal no agota lo reservado")
    void unaCuentaNoAgotaLoReservado() {
        UUID uno = operadorSinAutenticador(TelefonosDePrueba.unico());
        UUID otro = operadorSinAutenticador(TelefonosDePrueba.unico());
        int suyos = 0;
        for (int i = 0; i < 20; i++) {
            suyos += replica().paraIngresar(uno).hay() ? 1 : 0;
        }
        assertThat(suyos).isEqualTo(CHICO.porPersona());
        assertThat(replica().paraIngresar(uno).motivo()).isEqualTo(Motivo.PERSONA);
        assertThat(replica().paraIngresar(otro).hay()).isTrue();
    }

    @Test
    @DisplayName(
            "concurrencia · dos replicas a la vez, con altas y personal mezclados, no se pasan ni de la parte ni del total")
    void dosReplicasNoSePasan() throws Exception {
        List<UUID> personal = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            personal.add(operadorSinAutenticador(TelefonosDePrueba.unico()));
        }
        var replicas = List.of(replica(), replica());
        List<Callable<Lugar>> pedidos = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            int n = i;
            pedidos.add(() -> alta(replicas.get(n % 2), "198.51.100." + n));
            pedidos.add(() -> replicas.get(n % 2).paraIngresar(personal.get(n)));
        }
        int salieron = 0;
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (var futuro : hilos.invokeAll(pedidos)) {
                salieron += futuro.get().hay() ? 1 : 0;
            }
        }
        assertThat(salieron).isEqualTo(CHICO.total());
        assertThat(contar("SELECT count(*) FROM identidad.envio_de_correo")).isEqualTo(CHICO.total());
        assertThat(contar("SELECT count(*) FROM identidad.envio_de_correo WHERE parte = 'ALTA'"))
                .isLessThanOrEqualTo(CHICO.alta());
    }

    @Test
    @DisplayName("limite · son 24 horas corridas: el cambio de dia en La Paz no abre otro cupo y a las 24 horas si")
    void laVentanaSeCorre() {
        Instant antesDeMedianoche = Instant.parse("2026-12-26T03:59:00Z");
        hora.set(antesDeMedianoche);
        for (int i = 0; i < CHICO.alta(); i++) {
            assertThat(alta(replica(), "198.51.100." + i).hay()).isTrue();
        }
        hora.set(antesDeMedianoche.plus(Duration.ofMinutes(2)));
        var lleno = alta(replica(), "203.0.113.1");
        assertThat(lleno.motivo()).isEqualTo(Motivo.PARTE);
        assertThat(lleno.desde().toInstant()).isEqualTo(antesDeMedianoche.plus(Duration.ofHours(24)));

        hora.set(antesDeMedianoche.plus(Duration.ofHours(24)).minusSeconds(1));
        assertThat(alta(replica(), "203.0.113.1").hay()).isFalse();
        hora.set(antesDeMedianoche.plus(Duration.ofHours(24)));
        assertThat(alta(replica(), "203.0.113.1").hay()).isTrue();
    }

    @Test
    @DisplayName("limite · la red es la IP en IPv4 y el /64 en IPv6; ninguna queda escrita")
    void laRed() {
        for (int i = 0; i < CHICO.porRed(); i++) {
            assertThat(alta(replica(), "2001:db8:1:2::" + (i + 1)).hay()).isTrue();
        }
        assertThat(alta(replica(), "2001:db8:1:2:ffff::9").motivo()).isEqualTo(Motivo.RED);
        assertThat(alta(replica(), "2001:db8:1:3::1").hay()).isTrue();
        assertThat(alta(replica(), "198.51.100.1").hay()).isTrue();
        assertThat(dsl.fetch("SELECT * FROM identidad.envio_de_correo").toString())
                .doesNotContain("2001:db8")
                .doesNotContain("198.51.100");
    }

    @Test
    @DisplayName(
            "compensa · un correo que no salio devuelve el lugar una vez; si el proveedor no contesto a tiempo, no")
    void loQueNoSalioVuelve() {
        UUID ana = persona();
        for (int i = 0; i < 30; i++) {
            replica().devolver(replica().paraIngresar(ana).reserva(), new IllegalStateException("rechazado"));
        }
        assertThat(replica().paraIngresar(ana).hay()).isTrue();

        UUID beto = persona();
        for (int i = 0; i < CHICO.porPersona(); i++) {
            replica()
                    .devolver(
                            replica().paraIngresar(beto).reserva(),
                            new ResourceAccessException("sin respuesta", new SocketTimeoutException("lectura")));
        }
        assertThat(replica().paraIngresar(beto).motivo()).isEqualTo(Motivo.PERSONA);
    }

    @Test
    @DisplayName("limite · 50 pedidos seguidos con la clave buena mandan un codigo, y ese sigue sirviendo")
    void cincuentaPedidosUnCorreo() {
        UUID ana = persona();
        var salidas = new CorreoEnMemoria();
        var factor = new DesafioLocal(
                salidas,
                new CodigosDeDesafioEnBase(dsl, new SecretoDeInvitacion(PiezasDeOperador.PEPPER)),
                replica(),
                hora::get);
        for (int i = 0; i < 50; i++) {
            comoServicio(() -> factor.emitir(ana, "CORREO", "ana@ejemplo.test"));
        }
        assertThat(salidas.enviados).hasSize(1);
        assertThat(comoServicio(() -> factor.entregaPorCorreoConfirmada(ana))).isTrue();

        // Pasado el minuto sale otro, y con el tope de la persona gastado el ultimo codigo no se pierde.
        for (int i = 0; i < 20; i++) {
            hora.updateAndGet(h -> h.plusSeconds(61));
            comoServicio(() -> factor.emitir(ana, "CORREO", "ana@ejemplo.test"));
        }
        assertThat(salidas.enviados).hasSize(CHICO.porPersona());
        hora.updateAndGet(h -> h.minus(Duration.ofMinutes(12)));
        assertThat(comoServicio(
                        () -> factor.validar(ana, "CORREO", salidas.ultimo().codigo())))
                .isTrue();

        // Usado el codigo, el siguiente no espera el minuto.
        UUID beto = persona();
        comoServicio(() -> factor.emitir(beto, "CORREO", "beto@ejemplo.test"));
        comoServicio(() -> factor.validar(beto, "CORREO", "000000"));
        int antes = salidas.enviados.size();
        comoServicio(() -> factor.emitir(beto, "CORREO", "beto@ejemplo.test"));
        assertThat(salidas.enviados).hasSize(antes + 1);
    }
}
