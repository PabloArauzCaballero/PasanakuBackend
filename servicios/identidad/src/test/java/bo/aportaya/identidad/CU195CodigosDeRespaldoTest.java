package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-195 · Codigos de respaldo: un solo uso, solo su hash en la base, y nunca para el step-up. */
class CU195CodigosDeRespaldoTest extends BaseDeAccesoDeOperador {

    @Test
    @DisplayName(
            "Dado un operador que activa su autenticador · Cuando confirma el primer código · Entonces recibe diez códigos de respaldo distintos · Y la base solo guarda su hash")
    void seEntreganUnaVez() {
        UUID usuario = operadorSinAutenticador("+59176195001");
        List<String> codigosDeLaPersona = activar(usuario).respaldos();

        assertThat(codigosDeLaPersona).hasSize(10).doesNotHaveDuplicates();
        assertThat(disponibles(usuario)).isEqualTo(10);
        List<String> guardados = siembra.fetch(
                        "SELECT secreto_cifrado FROM identidad.factor_mfa WHERE usuario_id = ? AND tipo = 'RESPALDO'",
                        usuario)
                .map(f -> f.get(0, String.class));
        assertThat(guardados).allMatch(g -> g.matches("hmac:v1:[0-9a-f]{64}"));
        String eventos = String.valueOf(siembra.fetchValue(
                "SELECT string_agg(payload::text, ' ') FROM identidad.evento_dominio WHERE agregado_id = ?", usuario));
        assertThat(codigosDeLaPersona).noneMatch(eventos::contains);
    }

    @Test
    @DisplayName(
            "Dado un operador sin su teléfono · Cuando ingresa con un código de respaldo · Entonces entra y se avisa al dueño · Y el mismo código no sirve otra vez")
    void entraUnaVezConCadaCodigo() {
        UUID usuario = operadorSinAutenticador("+59176195002");
        String codigo = activar(usuario).respaldos().get(0);

        // Como lo copia una persona: en minusculas y con espacios.
        assertThat(ingresar(usuario, CLAVE, null, codigo.toLowerCase().replace('-', ' '))
                        .sesionId())
                .isPresent();
        assertThat(disponibles(usuario)).isEqualTo(9);
        assertThat(avisosDe(usuario, "RESPALDO_USADO")).isEqualTo(1);

        assertThat(codigoDe(ingresar(usuario, CLAVE, null, codigo))).isEqualTo("AP-CU04-04");
        assertThat(sesionesVivasDe(usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado el mismo código de respaldo presentado a la vez varias veces · Cuando compiten · Entonces uno solo entra")
    void carreraDeUnMismoCodigo() {
        UUID usuario = operadorSinAutenticador("+59176195003");
        String codigo = activar(usuario).respaldos().get(0);

        var intentos = IntStream.range(0, 4)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> ingresar(usuario, CLAVE, null, codigo)))
                .toList();
        long entraron = intentos.stream()
                .map(CompletableFuture::join)
                .filter(r -> r.sesionId().isPresent())
                .count();

        assertThat(entraron).isEqualTo(1);
        assertThat(sesionesVivasDe(usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un código de respaldo · Cuando lo presenta otra persona o se usa como código del autenticador en un paso sensible · Entonces se rechaza y no se gasta")
    void noSirveFueraDeSuLugar() {
        UUID dueno = operadorSinAutenticador("+59176195004");
        String codigo = activar(dueno).respaldos().get(0);
        UUID otro = operadorSinAutenticador("+59176195005");
        activar(otro);

        assertThat(codigoDe(ingresar(otro, CLAVE, null, codigo))).isEqualTo("AP-CU04-04");
        assertThat(comoServicio(() -> desafio.validar(dueno, "TOTP", codigo))).isFalse();
        assertThat(disponibles(dueno)).isEqualTo(10);
    }

    @Test
    @DisplayName(
            "Dado un operador que perdió su teléfono y entró con un código de respaldo · Cuando presenta otro código para cambiar el autenticador · Entonces se rechaza, no se gasta y sigue con el mismo · Y con su autenticador puede cambiarlo y los códigos viejos dejan de servir")
    void conRespaldoNoCambiaDeAutenticador() {
        UUID usuario = operadorSinAutenticador("+59176195006");
        var activado = activar(usuario);
        List<String> viejos = activado.respaldos();
        ingresar(usuario, CLAVE, null, viejos.get(0));

        // Con la clave y la hoja de codigos nadie pone SU telefono: eso es CU-196, con otra persona y su espera.
        assertThat(rechazoDe(() -> comoServicio(() -> rotar.iniciar(viejos.get(1), comoOperador(usuario)))))
                .isEqualTo("AP-CU04-04");
        assertThat(disponibles(usuario)).isEqualTo(9);
        assertThat(factorConfirmadoDe(usuario)).isEqualTo(1);

        pasaElTiempo(usuario);
        var nuevo = comoServicio(() -> rotar.iniciar(totp(activado.semilla()), comoOperador(usuario)));
        var hecho = comoServicio(
                () -> enrolar.confirmar(nuevo.factorId(), totp(nuevo.semillaBase32()), comoOperador(usuario)));

        assertThat(hecho.codigosDeRespaldo()).hasSize(10).doesNotContainAnyElementsOf(viejos);
        assertThat(factorConfirmadoDe(usuario)).isEqualTo(1);
        assertThat(codigoDe(ingresar(usuario, CLAVE, null, viejos.get(2)))).isEqualTo("AP-CU04-04");
    }

    @Test
    @DisplayName(
            "Dado un operador con su autenticador · Cuando pide códigos de respaldo nuevos con un código vigente · Entonces recibe otros diez y los anteriores dejan de servir · Y con un código de respaldo no puede pedirlos")
    void regenera() {
        UUID usuario = operadorSinAutenticador("+59176195007");
        var activado = activar(usuario);
        assertThat(rechazoDe(() -> comoServicio(() ->
                        regenerar.ejecutar(activado.respaldos().get(0), comoOperador(usuario), "127.0.0.1", "prueba"))))
                .isEqualTo("AP-CU04-04");
        assertThat(disponibles(usuario)).isEqualTo(10);

        pasaElTiempo(usuario);
        List<String> nuevos = comoServicio(
                () -> regenerar.ejecutar(totp(activado.semilla()), comoOperador(usuario), "127.0.0.1", "prueba"));

        assertThat(nuevos).hasSize(10).doesNotContainAnyElementsOf(activado.respaldos());
        assertThat(disponibles(usuario)).isEqualTo(10);
        assertThat(avisosDe(usuario, "RESPALDO_REGENERADO")).isEqualTo(1);
        assertThat(codigoDe(ingresar(usuario, CLAVE, null, activado.respaldos().get(1))))
                .isEqualTo("AP-CU04-04");
        assertThat(ingresar(usuario, CLAVE, null, nuevos.get(0)).sesionId()).isPresent();
    }

    private int disponibles(UUID usuario) {
        return comoServicio(() -> regenerar.disponibles(comoOperador(usuario)));
    }
}
