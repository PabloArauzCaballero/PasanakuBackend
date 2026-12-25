package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import bo.aportaya.identidad.aplicacion.CU09RecuperarConAyuda;
import bo.aportaya.identidad.web.generado.modelo.RecuperacionAsistida;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09 §4b · quien pide y la duena, contra PostgreSQL real y con el rol {@code svc_identidad}. Los dobles estan en {@link BaseDeRecuperacionAsistida}. */
class CU09RecuperacionAsistidaTest extends BaseDeRecuperacionAsistida {

    @Test
    @DisplayName(
            "Dada una persona que perdió el teléfono y el correo · Cuando confirma un correo nuevo, manda sus fotos, una persona verifica, otra aprueba y pasa la espera · Entonces elige su clave con el código del correo nuevo · Y ese correo queda como el de su cuenta")
    void elRecorridoEntero() {
        Persona duenia = persona();
        Pedido p = enRevision(duenia);
        assertThat(ayuda.consultar(p.id(), p.credencial(), origen()).estado()).isEqualTo("EN_REVISION");

        assertThat(verificar(p.id(), ana).getEstado()).isEqualTo(RecuperacionAsistida.EstadoEnum.VERIFICADA);
        assertThat(ayuda.consultar(p.id(), p.credencial(), origen()).estado())
                .as("los pasos del equipo no se cuentan afuera")
                .isEqualTo("EN_REVISION");
        aprobar(p.id(), beto);
        assertThat(ayuda.consultar(p.id(), p.credencial(), origen()).estado()).isEqualTo("EN_ESPERA");
        assertThat(avisosDeEspera(duenia.id())).isEqualTo(1);

        avanzar(ESPERA.minusSeconds(1));
        rechaza("AP-CU09-15", () -> ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen()));
        avanzar(Duration.ofSeconds(1));
        var codigo = ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen());
        assertThat(correo.ultimo().destino()).isEqualTo(p.correoNuevo());
        assertThat(correoDe(duenia.id())).as("nada cambia antes de confirmar").isEqualTo(duenia.correo());

        assertThat(confirmar(codigo.pedidoId(), correo.ultimo().codigo(), CLAVE_NUEVA)
                        .exito())
                .isTrue();
        assertThat(hasheador.coincide(CLAVE_NUEVA.toCharArray(), hashDe(duenia.id())))
                .isTrue();
        assertThat(correoDe(duenia.id())).isEqualTo(p.correoNuevo());
        assertThat(ayuda.consultar(p.id(), p.credencial(), origen()).estado()).isEqualTo("COMPLETADA");

        // El telefono de antes puede ser el perdido: vuelve a ser conocido recien cuando ella ingresa.
        avanzar(Duration.ofHours(2));
        int mandados = correo.enviados.size();
        pedirCodigo(duenia.telefono(), CONOCIDO);
        assertThat(correo.enviados).hasSize(mandados);
    }

    @Test
    @DisplayName(
            "Dada una cuenta que no existe · Cuando alguien pide recuperarla y manda las fotos · Entonces ve lo mismo que con una que existe · Y el equipo no recibe nada")
    void cuentaInexistente() {
        Persona duenia = persona();
        Pedido real = enRevision(duenia);
        Pedido nada = enRevision(TelefonosDePrueba.unico());
        assertThat(ayuda.consultar(nada.id(), nada.credencial(), origen()))
                .isEqualTo(ayuda.consultar(real.id(), real.credencial(), origen()));
        assertThat(ids()).contains(real.id()).doesNotContain(nada.id());
        rechaza("AP-CU09-11", () -> verificar(nada.id(), ana));
    }

    @Test
    @DisplayName(
            "Dada una dueña que recibió el aviso de una recuperación que no pidió · Cuando la frena desde su cuenta · Entonces el código ya emitido no sirve · Y su clave y su correo no cambian")
    void laDuenaFrena() {
        Persona duenia = persona();
        Pedido p = aprobado(duenia);
        assertThat(enEspera(duenia)).isPresent();
        avanzar(ESPERA);
        var codigo = ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen());

        assertThat(frenar(duenia)).isEqualTo(1);
        assertThat(frenar(duenia)).as("repetirlo no hace nada").isZero();
        assertThat(confirmar(codigo.pedidoId(), correo.ultimo().codigo(), CLAVE_NUEVA)
                        .exito())
                .isFalse();
        rechaza("AP-CU09-15", () -> ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen()));
        assertThat(correoDe(duenia.id())).isEqualTo(duenia.correo());
        assertThat(hasheador.coincide(CLAVE_VIEJA.toCharArray(), hashDe(duenia.id())))
                .isTrue();
    }

    @Test
    @DisplayName("rls: otra persona no frena ni ve en espera la recuperacion ajena, ni lee el expediente")
    void loAjenoNoSeToca() {
        Persona duenia = persona();
        Persona otra = persona();
        aprobado(duenia);
        assertThat(enEspera(otra)).isEmpty();
        assertThat(frenar(otra)).isZero();
        int visibles = servicio.execute(t -> new Datos(dsl)
                .conContexto(
                        como(duenia.id()),
                        d -> d.fetchCount(org.jooq.impl.DSL.table("identidad.recuperacion_asistida"))));
        assertThat(visibles).as("la duena tampoco lee quien la reviso").isZero();
    }

    @Test
    @DisplayName("rechaza · la credencial de otro pedido, un codigo errado tres veces y las fotos incompletas")
    void loQueNoCorresponde() {
        Persona duenia = persona();
        Pedido p = correoConfirmado(duenia.telefono());
        Pedido q = correoConfirmado(duenia.telefono());
        rechaza("AP-CU09-15", () -> ayuda.consultar(p.id(), q.credencial(), origen()));
        rechaza("AP-CU09-15", () -> ayuda.consultar(UUID.randomUUID(), p.credencial(), origen()));
        ayuda.subirFoto(p.id(), p.credencial(), "SELFIE", foto(), origen());
        rechaza("AP-CU09-16", () -> ayuda.enviar(p.id(), p.credencial(), origen()));

        UUID tercero = UUID.randomUUID();
        ayuda.solicitar(
                new CU09RecuperarConAyuda.Solicitud(
                        tercero, duenia.telefono(), "nuevo-" + tercero + "@ejemplo.test", false),
                origen());
        String bueno = correo.ultimo().codigo();
        for (int i = 0; i < 3; i++) {
            assertThat(ayuda.confirmarCorreo(tercero, otroQue(bueno), origen())).isEmpty();
        }
        assertThat(ayuda.confirmarCorreo(tercero, bueno, origen())).isEmpty();
    }

    @Test
    @DisplayName("rechaza · despues de mandarlo a revision las fotos no se cambian")
    void lasFotosQuedanFijas() {
        Pedido p = enRevision(persona());
        rechaza("AP-CU09-15", () -> ayuda.subirFoto(p.id(), p.credencial(), "SELFIE", foto(), origen()));
        assertThat(ayuda.enviar(p.id(), p.credencial(), origen()).estado()).isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName("rechaza · mas de tres pedidos por dia al mismo correo no mandan otro codigo, con la misma respuesta")
    void topePorCorreo() {
        Persona duenia = persona();
        String destino = "mismo-" + UUID.randomUUID() + "@ejemplo.test";
        for (int i = 0; i < 5; i++) {
            var r = ayuda.solicitar(
                    new CU09RecuperarConAyuda.Solicitud(UUID.randomUUID(), duenia.telefono(), destino, false),
                    origen());
            assertThat(r.vigenciaSegundos()).isEqualTo(900);
        }
        assertThat(correo.enviados.stream().filter(e -> e.destino().equals(destino)))
                .hasSize(3);
    }

    @Test
    @DisplayName("rechaza · lo que nadie siguio en siete dias vence y sus fotos se dan de baja")
    void vence() {
        Pedido p = enRevision(persona());
        avanzar(Duration.ofDays(7).plusSeconds(1));
        servicio.execute(t -> freno.vencer(new Traza(UUID.randomUUID().toString())));
        assertThat(ayuda.consultar(p.id(), p.credencial(), origen()).estado()).isEqualTo("VENCIDA");
        rechaza("AP-CU09-12", () -> verificar(p.id(), ana));
        verify(almacen, org.mockito.Mockito.atLeast(3)).marcarDeBaja(any(), any());
    }
}
