package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.dominio.LigaduraDeRetiro;
import bo.aportaya.identidad.dominio.RepartoDeCorreos;
import bo.aportaya.identidad.infraestructura.ProteccionDeVerificacionCorreo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;

/** Condicion 158 · confirmar una operacion con el codigo por correo, con la aplicacion, la base y cinco conexiones reales. */
@TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=5")
class CodigoDeConfirmacionRepositorioTest extends BaseDeCorreoDelAlta {

    @TestBean
    private RepartoDeCorreos reparto;

    static RepartoDeCorreos reparto() {
        return PiezasDeOperador.reparto(5, 5, 5, 12, 5, 3, 5);
    }

    @Autowired
    private CU04StepUp stepUp;

    @Autowired
    private ProteccionDeVerificacionCorreo proteccion;

    private final List<String> codigos = new CopyOnWriteArrayList<>();
    private final List<UUID> gente = new ArrayList<>();

    @BeforeEach
    void preparar() {
        dsl.execute("DELETE FROM identidad.envio_de_correo");
        PoliticaDeSegundoFactor.sembrar(dsl);
        doAnswer(i -> codigos.add(i.getArgument(1)))
                .when(correo)
                .enviarCodigoParaConfirmar(any(), any(), any(), eq("TRANSFERENCIA"));
    }

    @AfterEach
    void bajas() {
        gente.forEach(id -> dsl.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE id = ?", id));
    }

    /** Una persona aprobada que confirma con el codigo de su correo. */
    private ContextoSesion persona() {
        var fixtura = new FixturaDeIdentidad(dsl);
        String telefono = TelefonosDePrueba.unico();
        UUID id = fixtura.usuario(telefono);
        gente.add(id);
        String direccion = "c" + telefono.substring(4) + "@ejemplo.test";
        fixtura.correoConfirmadoEnAlta(id, direccion, proteccion.huellaDestino(direccion));
        fixtura.factor(id, "CORREO", true, true);
        return ContextoSesion.de(id, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    /** Una operacion distinta cada vez. */
    private static LigaduraDeRetiro operacion() {
        return LigaduraDeRetiro.de(
                        "TRANSFERENCIA",
                        UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(),
                        "10.00",
                        "BOB",
                        UUID.randomUUID().toString())
                .orElseThrow();
    }

    private CU04StepUp.Desafio abrir(ContextoSesion ctx, LigaduraDeRetiro operacion) {
        return stepUp.abrir("TRANSFERENCIA", Optional.empty(), Optional.of(operacion), ctx);
    }

    private static ErrorDeNegocio rechazoDe(Runnable acto) {
        try {
            acto.run();
        } catch (ErrorDeNegocio rechazo) {
            return rechazo;
        }
        throw new AssertionError("tenia que rechazar");
    }

    private void pasaUnMinuto(ContextoSesion ctx) {
        dsl.execute(
                "UPDATE identidad.token_verificacion SET enviado_en = enviado_en - interval '61 seconds' WHERE usuario_id = ? AND proposito = 'SEGUNDO_FACTOR'",
                ctx.usuarioId());
    }

    @Test
    @DisplayName(
            "correcto · el codigo confirma; pedir otro antes del minuto abre con el mismo, y errarlo no manda otro")
    void elRecorrido() {
        var ana = persona();
        var operacion = operacion();
        abrir(ana, operacion);
        var otra = abrir(ana, operacion);
        assertThat(codigos).hasSize(1);
        assertThat(stepUp.verificar(otra.id(), codigos.get(0), ana)).isNotNull();

        var tercera = abrir(ana, operacion);
        assertThat(codigos).as("bien usado, no hace esperar").hasSize(2);
        assertThat(rechazoDe(() -> stepUp.verificar(tercera.id(), "000000", ana))
                        .codigo()
                        .valor())
                .isEqualTo("AP-CU04-04");
        var rechazo = rechazoDe(() -> abrir(ana, operacion));
        assertThat(rechazo.codigo().valor()).isEqualTo("AP-CU04-17");
        assertThat(Instant.parse((String) rechazo.detalle().get("desde")))
                .isBetween(Instant.now(), Instant.now().plusSeconds(60));
        assertThat(codigos).hasSize(2);
    }

    @Test
    @DisplayName(
            "limite · al llegar al tope se dice que no se hizo nada y desde cuando; el codigo vigente sigue sirviendo")
    void elTope() {
        var ana = persona();
        var operacion = operacion();
        for (int i = 0; i < 3; i++) {
            abrir(ana, operacion);
            pasaUnMinuto(ana);
        }
        assertThat(codigos).hasSize(3);
        var conElVigente = abrir(ana, operacion);
        assertThat(codigos).as("en el tope no sale otro").hasSize(3);
        assertThat(stepUp.verificar(conElVigente.id(), codigos.get(2), ana)).isNotNull();

        var rechazo = rechazoDe(() -> abrir(ana, operacion));
        assertThat(rechazo.codigo().valor()).isEqualTo("AP-CU04-17");
        assertThat(rechazo.getMessage()).contains("Todavia no se hizo nada").contains("autenticador");
        assertThat(Instant.parse((String) rechazo.detalle().get("desde")))
                .isAfter(Instant.now().plus(Duration.ofHours(23)));
    }

    @Test
    @DisplayName(
            "compensa · si el proveedor no lo acepta se dice que no salio, no gasta y se puede repetir en el momento")
    void elProveedorCaido() {
        var ana = persona();
        var operacion = operacion();
        doThrow(new IllegalStateException("caido"))
                .when(correo)
                .enviarCodigoParaConfirmar(any(), any(), any(), eq("TRANSFERENCIA"));
        for (int i = 0; i < 5; i++) {
            assertThat(rechazoDe(() -> abrir(ana, operacion)).codigo().valor()).isEqualTo("AP-CU04-17");
        }
        doAnswer(i -> codigos.add(i.getArgument(1)))
                .when(correo)
                .enviarCodigoParaConfirmar(any(), any(), any(), eq("TRANSFERENCIA"));
        assertThat(abrir(ana, operacion)).isNotNull();
        assertThat(codigos).hasSize(1);
    }

    @Test
    @DisplayName(
            "concurrencia · con cinco conexiones, doce personas confirman a la vez y nadie se traba; la misma persona dos veces recibe un correo")
    void aLaVez() throws Exception {
        List<Callable<Boolean>> pedidos = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            var alguien = persona();
            pedidos.add(() -> abrir(alguien, operacion()) != null);
        }
        var repetida = persona();
        var operacion = operacion();
        pedidos.add(() -> abrir(repetida, operacion) != null);
        pedidos.add(() -> abrir(repetida, operacion) != null);
        long antes = System.nanoTime();
        try (var hilos = Executors.newFixedThreadPool(12)) {
            for (var hecho : hilos.invokeAll(pedidos)) {
                assertThat(hecho.get()).isTrue();
            }
        }
        assertThat(Duration.ofNanos(System.nanoTime() - antes)).isLessThan(Duration.ofSeconds(10));
        assertThat(codigos).hasSize(11);
    }
}
