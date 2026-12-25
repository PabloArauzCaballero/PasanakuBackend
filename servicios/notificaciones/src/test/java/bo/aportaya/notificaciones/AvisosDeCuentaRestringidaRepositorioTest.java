package bo.aportaya.notificaciones;

import static bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta.COMPLETO;
import static bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta.NINGUNO;
import static bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta.RESTRINGIDO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Resultado;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Debido proceso con la cuenta restringida: guardar el aviso en una bandeja que no puede abrir no prueba que se entero. */
class AvisosDeCuentaRestringidaRepositorioTest extends BaseDeCuentaRestringida {

    @Test
    @DisplayName(
            "restringida: guardar en la bandeja no deja constancia; sale al aceptarse el push y el plazo es desde ahi")
    void saleAlAceptarse() {
        UUID persona = personaConTelefono();
        UUID expediente = UUID.randomUUID();
        restringir(persona, RESTRINGIDO, MIERCOLES.minusSeconds(60));

        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.AVISADO_SIN_CONSTANCIA);
        assertThat(bandeja(persona)).hasSize(1);
        assertThat(constancias(expediente)).isEmpty();

        hora = MIERCOLES.plus(Duration.ofDays(1));
        aceptaElPush(persona);
        // Aceptado el jueves 12: cinco dias habiles, hasta el jueves 19 a las 23:59:59.
        String esperada = "DESCARGO_HABILITADO 2026-11-12T19:00:00Z 2026-11-20T03:59:59Z";
        assertThat(constancias(expediente)).containsExactly(esperada);

        // garantia lo publica de nuevo: a la persona ya le llego y sigue en fecha. Se repite la misma constancia.
        hora = hora.plus(Duration.ofDays(1));
        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.YA_AVISADO);
        assertThat(bandeja(persona)).hasSize(1);
        assertThat(constancias(expediente)).containsExactly(esperada, esperada);
    }

    @Test
    @DisplayName("restringida y sin correo ni telefono: nunca hay constancia, y pedirlo de nuevo no la inventa")
    void nadaLeLlega() {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        restringir(persona, RESTRINGIDO, MIERCOLES.minusSeconds(60));

        declarado(expediente, persona);
        hora = MIERCOLES.plus(Duration.ofDays(1));
        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.AVISADO_SIN_CONSTANCIA);

        assertThat(constancias(expediente)).isEmpty();
    }

    @Test
    @DisplayName(
            "bloqueada por seguridad: ningun aviso con plazo ni constancia; al recuperar el acceso, aviso nuevo y plazo entero")
    void bloqueada() {
        UUID persona = personaConTelefono();
        UUID expediente = UUID.randomUUID();
        restringir(persona, NINGUNO, MIERCOLES.minusSeconds(60));

        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.SIN_ACCESO);
        assertThat(bandeja(persona)).isEmpty();
        assertThat(enviosPorPush(persona)).isZero();

        // El pedido de garantia llega antes que el cambio de identidad: falla para que Kafka lo repita, y despues sale.
        hora = MIERCOLES.plus(Duration.ofDays(1));
        assertThatThrownBy(() -> recuperado(expediente, persona, hora)).isInstanceOf(IllegalStateException.class);
        assertThat(bandeja(persona)).isEmpty();
        restringir(persona, COMPLETO, hora);
        assertThat(recuperado(expediente, persona, hora)).isEqualTo(Resultado.AVISADO);
        assertThat(bandeja(persona)).hasSize(1);
        assertThat(constancias(expediente))
                .containsExactly("DESCARGO_HABILITADO 2026-11-12T19:00:00Z 2026-11-20T03:59:59Z");
    }

    @Test
    @DisplayName("la vuelven a bloquear antes de que llegue el pedido de avisarle: no se le avisa ningun plazo")
    void bloqueadaOtraVez() {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        restringir(persona, COMPLETO, MIERCOLES);
        restringir(persona, NINGUNO, MIERCOLES.plusSeconds(60));

        assertThat(recuperado(expediente, persona, MIERCOLES)).isEqualTo(Resultado.SIN_ACCESO);
        assertThat(constancias(expediente)).isEmpty();
    }

    @Test
    @DisplayName("se bloquea con el aviso en camino: aunque el proveedor lo acepte no hay constancia")
    void bloqueadaConElAvisoEnCamino() {
        UUID persona = personaConTelefono();
        UUID expediente = UUID.randomUUID();
        restringir(persona, RESTRINGIDO, MIERCOLES.minusSeconds(60));
        declarado(expediente, persona);

        restringir(persona, NINGUNO, MIERCOLES);
        aceptaElPush(persona);

        assertThat(constancias(expediente)).isEmpty();
    }

    @Test
    @DisplayName("se bloquea con el plazo corriendo: al volver hay aviso nuevo aunque la fecha anterior siga vigente")
    void recuperaConLaFechaVigente() {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.AVISADO);

        restringir(persona, NINGUNO, MIERCOLES.plusSeconds(60));
        hora = MIERCOLES.plus(Duration.ofDays(1));
        restringir(persona, COMPLETO, hora);
        assertThat(recuperado(expediente, persona, hora)).isEqualTo(Resultado.AVISADO);

        assertThat(bandeja(persona)).hasSize(2);
        assertThat(constancias(expediente)).hasSize(2).last().asString().endsWith("2026-11-20T03:59:59Z");
    }

    @Test
    @DisplayName("sin restriccion la constancia sale al guardar, y aceptar el push no la repite")
    void sinRestriccion() {
        UUID persona = personaConTelefono();
        UUID expediente = UUID.randomUUID();

        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.AVISADO);
        aceptaElPush(persona);

        assertThat(constancias(expediente)).hasSize(1);
    }

    @Test
    @DisplayName("limite: gana lo mas nuevo; un evento repetido o atrasado no cambia nada")
    void ganaLoMasNuevo() {
        UUID persona = fixtura.usuario();
        assertThat(restringir(persona, RESTRINGIDO, MIERCOLES)).isTrue();
        assertThat(restringir(persona, RESTRINGIDO, MIERCOLES)).isFalse();
        assertThat(restringir(persona, COMPLETO, MIERCOLES.plusSeconds(10))).isTrue();
        assertThat(restringir(persona, RESTRINGIDO, MIERCOLES.plusSeconds(5))).isFalse();

        UUID expediente = UUID.randomUUID();
        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.AVISADO);
    }
}
