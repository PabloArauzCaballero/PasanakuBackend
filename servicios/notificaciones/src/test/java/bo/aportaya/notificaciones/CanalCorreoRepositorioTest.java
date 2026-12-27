package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisoDeAccesoDeOperador;
import bo.aportaya.notificaciones.aplicacion.AvisoDeAccesoDeOperador.Aviso;
import bo.aportaya.notificaciones.aplicacion.VincularCorreo;
import bo.aportaya.notificaciones.aplicacion.VincularCorreo.Contacto;
import bo.aportaya.notificaciones.aplicacion.VincularCorreo.Resultado;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.infraestructura.CanalCorreoRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio.CanalDestino;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CifradoDeContacto;
import bo.aportaya.plataforma.dominio.CifradoDeContacto.Cifrado;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El correo confirmado como canal, contra PostgreSQL con {@code svc_notificaciones}. Lo que se afirma es lo que ve CU-80. */
class CanalCorreoRepositorioTest extends BaseDeCanalPush {

    private static final String LLAVE = "1:llave-de-contacto-solo-para-pruebas-01";
    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-12-25T12:00:00Z");

    private VincularCorreo vincular;

    @BeforeEach
    void armarVinculo() {
        vincular = new VincularCorreo(new Datos(comoServicio), new CanalCorreoRepositorio(), LLAVE, "1");
    }

    @Test
    @DisplayName(
            "el correo confirmado pasa a ser el canal; el mismo mensaje dos veces o varias replicas dejan uno solo")
    void vinculaUnaVez() throws Exception {
        UUID usuario = fixtura.usuario();
        UUID evento = UUID.randomUUID();
        Callable<Object> entrega = () -> registrar(evento, usuario, casilla(usuario), AHORA);

        var resultados = enParalelo(4, i -> entrega);

        assertThat(resultados).containsOnlyOnce(Resultado.VINCULADO).contains(Resultado.DUPLICADO);
        assertThat(casillaQueVeCu80(usuario)).isEqualTo(casilla(usuario));
        assertThat(registrar(UUID.randomUUID(), usuario, casilla(usuario), AHORA.plusHours(1)))
                .isEqualTo(Resultado.VINCULADO);
        assertThat(filasDeCorreo(usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName("al cambiar el correo la casilla vieja deja de ser canal, y un mensaje atrasado no la revive")
    void cambiaDeCasilla() {
        UUID usuario = fixtura.usuario();
        registrar(UUID.randomUUID(), usuario, casilla(usuario), AHORA);

        assertThat(registrar(UUID.randomUUID(), usuario, "", AHORA.plusHours(1)))
                .isEqualTo(Resultado.DESVINCULADO);
        assertThat(casillaQueVeCu80(usuario)).isNull();

        registrar(UUID.randomUUID(), usuario, "nueva-" + casilla(usuario), AHORA.plusHours(2));
        assertThat(casillaQueVeCu80(usuario)).isEqualTo("nueva-" + casilla(usuario));
        assertThat(registrar(UUID.randomUUID(), usuario, casilla(usuario), AHORA))
                .isEqualTo(Resultado.ATRASADO);
        assertThat(casillaQueVeCu80(usuario)).isEqualTo("nueva-" + casilla(usuario));
    }

    @Test
    @DisplayName("quien pidio no recibir correos sigue sin recibirlos, con la misma casilla o con otra")
    void respetaElPedido() {
        UUID usuario = fixtura.usuario();
        registrar(UUID.randomUUID(), usuario, casilla(usuario), AHORA);
        dslFixtura.execute(
                "UPDATE notificaciones.canal_vinculado SET estado = 'BLOQUEADO_POR_USUARIO' WHERE usuario_id = ? AND tipo = 'CORREO'",
                usuario);

        registrar(UUID.randomUUID(), usuario, casilla(usuario), AHORA.plusHours(1));
        assertThat(casillaQueVeCu80(usuario)).isNull();
        registrar(UUID.randomUUID(), usuario, "nueva-" + casilla(usuario), AHORA.plusHours(2));
        assertThat(casillaQueVeCu80(usuario)).isNull();
    }

    @Test
    @DisplayName(
            "una casilla que era de otra cuenta pasa a quien la confirmo, sin heredar el pedido de la otra persona")
    void casillaDeOtraCuenta() {
        UUID antes = fixtura.usuario();
        UUID ahora = fixtura.usuario();
        String compartida = casilla(antes);
        registrar(UUID.randomUUID(), antes, compartida, AHORA);
        dslFixtura.execute(
                "UPDATE notificaciones.canal_vinculado SET estado = 'BLOQUEADO_POR_USUARIO', opt_out_en = now(), motivo_opt_out = 'x' WHERE usuario_id = ? AND tipo = 'CORREO'",
                antes);

        registrar(UUID.randomUUID(), ahora, compartida, AHORA.plusHours(1));

        assertThat(casillaQueVeCu80(antes)).isNull();
        assertThat(casillaQueVeCu80(ahora)).isEqualTo(compartida);
    }

    @Test
    @DisplayName(
            "un correo cifrado para otra persona o con otra llave se rechaza, sin mostrarlo y sin consumir el mensaje")
    void rechazaLoAjeno() {
        UUID usuario = fixtura.usuario();
        UUID otra = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        var llaves = new CifradoDeContacto(LLAVE, "1");
        var otraLlave = new CifradoDeContacto("1:otra-llave-de-al-menos-32-caracteres-x", "1");
        for (Cifrado cifrado : List.of(
                llaves.cifrar(otra, casilla(usuario)),
                otraLlave.cifrar(usuario, casilla(usuario)),
                new Cifrado(9, llaves.cifrar(usuario, casilla(usuario)).texto()))) {
            assertThatThrownBy(() -> tx.execute(e -> vincular.registrar(
                            evento, new Contacto(usuario, Optional.of(cifrado), AHORA, UUID.randomUUID()))))
                    .message()
                    .doesNotContain("@");
        }
        assertThat(casillaQueVeCu80(usuario)).isNull();
        assertThat(registrar(evento, usuario, casilla(usuario), AHORA)).isEqualTo(Resultado.VINCULADO);
    }

    @Test
    @DisplayName("un aviso que se suprimio antes de registrar el correo no sale despues; solo salen los nuevos")
    void loSuprimidoNoRevive() throws Exception {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.exists(raiz.resolve("sql/aplicar.sql"))) {
            raiz = raiz.getParent();
        }
        dslFixtura.execute(Files.readString(raiz.resolve("sql/60_semillas/15-eventos-y-plantillas.sql")));
        UUID usuario = fixtura.usuario();
        var avisos = new AvisoDeAccesoDeOperador(
                new Datos(comoServicio),
                new NotificacionRepositorio(),
                despachoCU,
                bo.aportaya.plataforma.dominio.Reloj.delSistema());
        var aviso = new Aviso("ROL_ASIGNADO", usuario, List.of(usuario), UUID.randomUUID());
        UUID viejo = UUID.randomUUID();
        tx.execute(e -> avisos.registrar(viejo, aviso));

        registrar(UUID.randomUUID(), usuario, casilla(usuario), AHORA);
        assertThat(tx.<Object>execute(e -> avisos.registrar(viejo, aviso)))
                .as("aunque Kafka lo vuelva a entregar")
                .isEqualTo(AvisoDeAccesoDeOperador.Resultado.DUPLICADO);

        assertThat(enviosDe(usuario)).isZero();
    }

    private int enviosDe(UUID usuario) {
        return contar(
                "SELECT count(*) FROM notificaciones.envio_notificacion e JOIN notificaciones.notificacion n ON n.id = e.notificacion_id WHERE n.usuario_id = ?",
                usuario);
    }

    private Resultado registrar(UUID evento, UUID usuario, String correo, OffsetDateTime desde) {
        Optional<Cifrado> cifrado = correo.isEmpty()
                ? Optional.empty()
                : Optional.of(new CifradoDeContacto(LLAVE, "1").cifrar(usuario, correo));
        return tx.execute(e -> vincular.registrar(evento, new Contacto(usuario, cifrado, desde, UUID.randomUUID())));
    }

    private static String casilla(UUID usuario) {
        return usuario + "@correo.example";
    }

    private String casillaQueVeCu80(UUID usuario) {
        return tx.execute(e -> new Datos(comoServicio)
                .conContexto(contextoDe(usuario).comoSistema(), d -> emisor.canalVerificado(d, usuario, Canal.CORREO))
                .map(CanalDestino::identificador)
                .orElse(null));
    }

    private int filasDeCorreo(UUID usuario) {
        return contar(
                "SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id = ? AND tipo = 'CORREO'",
                usuario);
    }
}
