package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.aplicacion.AccesoAConversaciones;
import bo.aportaya.conversaciones.aplicacion.chat.AccesoPorBase;
import bo.aportaya.conversaciones.dominio.puertos.MiembrosDelSocio;
import bo.aportaya.conversaciones.infraestructura.chat.ConversacionRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.MiembrosDelSocioPorReplica;
import bo.aportaya.conversaciones.web.tiempo_real.SocketsEnVivo;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * El negocio le quita el acceso a alguien con el chat abierto: acceso y miembros REALES (la replica
 * {@code miembro_socio_chat} leida con {@code svc_conversaciones}) y socket real. DOBLE DECLARADO: la fila que escribe
 * el consumidor de {@code publicidad.miembro_de_socio_actualizado} (E7) la escribe la fixtura.
 */
class CU155RevocarMiembroEnVivoTest extends BaseDeTiempoReal {

    private static final Duration ESPERA = Duration.ofSeconds(10);
    private static ServidorDeSocket servidor;

    private UUID cliente;
    private UUID miembro;
    private UUID socio;
    private UUID conversacion;

    @TestConfiguration(proxyBeanMethods = false)
    static class AccesoReal {
        @Bean
        @Primary
        MiembrosDelSocio miembrosReales(DSLContext dsl, PlatformTransactionManager tx) {
            return new MiembrosDelSocioPorReplica(dsl, tx);
        }

        @Bean
        @Primary
        AccesoAConversaciones accesoReal(DSLContext dsl, MiembrosDelSocio miembros, PlatformTransactionManager tx) {
            return new AccesoPorBase(dsl, new ConversacionRepositorio(), miembros, tx);
        }
    }

    @BeforeAll
    static void levantar() {
        servidor = ServidorDeSocket.levantar(
                Map.of("aportaya.conversaciones.tiempo-real.revalidar-sesion-cada", "PT1S"), AccesoReal.class);
    }

    @AfterAll
    static void bajar() {
        servidor.close();
    }

    @BeforeEach
    void preparar() {
        cliente = fixtura.usuario();
        miembro = fixtura.usuario();
        socio = UUID.randomUUID();
        fixtura.miembro(socio, miembro, "ATENCION", true);
        conversacion = fixtura.conversacion(cliente, socio, miembro);
    }

    private ClienteDeSocket abierto() throws Exception {
        var c = ClienteDeSocket.conectar(servidor.puerto(), "aportaya.chat.v1");
        String boleto = servidor.bean(bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto.class)
                .emitir(contextoDe(miembro), UUID.randomUUID())
                .boleto();
        c.mandar(Map.of(
                "tipo", "autenticar", "boleto", boleto, "reanudar", List.of(BaseDeSocket.reanudar(conversacion, 0))));
        c.esperar("listo", ESPERA);
        return c;
    }

    private void escribeElCliente(int n) {
        long version = servidor.bean(DoblesDeL1.Envio.class)
                .enviar(cliente, conversacion, BaseDeSocket.mensaje(n))
                .version();
        servidor.bean(SocketsEnVivo.class).alPublicarse(conversacion, version, cliente, socio);
    }

    @Test
    @DisplayName("Rechaza: a quien le quitaron el acceso no le llega el mensaje siguiente y su chat se corta con 4403")
    void revocadoConMensaje() throws Exception {
        try (var c = abierto()) {
            escribeElCliente(1);
            c.esperarVersion(conversacion, 1, ESPERA);
            fixtura.miembro(socio, miembro, "ATENCION", false);
            escribeElCliente(2);
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(4403);
            assertThat(c.aplicados).containsExactly(1L);
        }
    }

    @Test
    @DisplayName("Rechaza: sin mensajes nuevos, el control periodico corta igual al que paso a VENTAS")
    void revocadoEnSilencio() throws Exception {
        try (var c = abierto()) {
            escribeElCliente(1);
            c.esperarVersion(conversacion, 1, ESPERA);
            fixtura.miembro(socio, miembro, "VENTAS", true);
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(4403);
        }
    }

    @Test
    @DisplayName("Reintento: si le devuelven el acceso, vuelve a conectar y recibe lo que se perdio")
    void devuelto() throws Exception {
        fixtura.miembro(socio, miembro, "ATENCION", false);
        escribeElCliente(1);
        fixtura.miembro(socio, miembro, "ADMIN", true);
        try (var c = abierto()) {
            c.esperarVersion(conversacion, 1, ESPERA);
            assertThat(c.aplicados).containsExactly(1L);
            Thread.sleep(1500);
            assertThat(c.cierre)
                    .as("el control periodico no corta a quien atiende")
                    .isNotDone();
        }
    }
}
