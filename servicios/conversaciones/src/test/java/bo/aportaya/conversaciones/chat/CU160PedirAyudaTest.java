package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160PedirAyuda.Pedido;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-160 contra PostgreSQL real. */
class CU160PedirAyudaTest extends BaseDeSoporte {

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0};

    static void rechaza(ThrowingCallable acto, String codigo) {
        assertThatThrownBy(acto).satisfies(e -> assertThat(codigo(e)).isEqualTo(codigo));
    }

    @Test
    @DisplayName("Dado un participante que pidió ayuda · Cuando la app reintenta con el mismo idCliente"
            + " · Entonces hay un solo ticket y un solo primer mensaje")
    void reintentoDeApertura() {
        UUID persona = usuario();
        Pedido p = pedido();

        var primero = pedir.abrir(p, como(persona));
        var segundo = pedir.abrir(p, como(persona));

        assertThat(segundo.id()).isEqualTo(primero.id());
        assertThat(primero.repetido()).isFalse();
        assertThat(segundo.repetido()).isTrue();
        assertThat(primero.codigo()).matches("SOP-[2-9A-HJ-NP-TV-Z]{8}");
        assertThat(contar("SELECT count(*) FROM conversaciones.ticket_atencion WHERE persona_id = ?", persona))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.mensaje_ticket WHERE ticket_atencion_id = ?",
                        primero.id()))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM conversaciones.evento_dominio WHERE agregado_id = ?", primero.id()))
                .as("un solo evento al outbox")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dado el ticket de una persona · Cuando otra persona pide el ticket, sus mensajes o su adjunto"
            + " · Entonces recibe 404")
    void ajeno() {
        UUID persona = usuario();
        UUID otra = usuario();
        UUID t = ticketDe(persona);
        UUID foto = fotos.subir(t, Lado.PERSONA, new ArchivoSubido(4, JPEG), como(persona))
                .id();
        conversar.escribir(t, Lado.PERSONA, UUID.randomUUID(), null, foto, como(persona));

        List<Supplier<Object>> intentos = List.of(
                () -> pedir.ver(t, como(otra)),
                () -> pedir.cerrar(t, como(otra)),
                () -> conversar.listar(t, Lado.PERSONA, null, null, 20, IP, como(otra)),
                () -> escribe(t, Lado.PERSONA, otra, "hola"),
                () -> fotos.ver(t, foto, Lado.PERSONA, IP, como(otra)),
                () -> fotos.subir(t, Lado.PERSONA, new ArchivoSubido(4, JPEG), como(otra)));
        for (var intento : intentos) {
            assertThatThrownBy(intento::get).isInstanceOf(ErroresDelChat.NoEncontrado.class);
        }
        assertThatThrownBy(() -> conversar.leer(t, Lado.PERSONA, 1, como(otra)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThat(pedir.listar(20, null, como(otra)).elementos()).isEmpty();
        var vista = fotos.ver(t, foto, Lado.PERSONA, IP, como(persona));
        assertThat(vista.datos()).hasBinaryContent(JPEG);
        assertThat(vista.tipo()).as("el detectado al subir, no el del almacen").isEqualTo("image/jpeg");
        almacen.caer();
        rechaza(() -> fotos.ver(t, foto, Lado.PERSONA, IP, como(persona)), "AP-CU160-07");
    }

    @Test
    @DisplayName("Dado un ticket que espera la respuesta de la persona · Cuando la persona escribe"
            + " · Entonces vuelve a EN_ATENCION y el vencimiento se corre lo que duró la espera")
    void vuelveDeLaEspera() {
        UUID persona = usuario();
        UUID operador = usuario();
        UUID t = tomadoPor(persona, operador);
        var antes = bandeja.ver(t, IP, como(operador)).venceResolucionEn();
        atender.cambiarEstado(t, "ESPERANDO_PERSONA", "¿Tenés el comprobante?", como(operador));
        assertThat(bandeja.ver(t, IP, como(operador)).proximoVencimientoEn())
                .as("en pausa")
                .isNull();

        reloj.avanzar(Duration.ofHours(1));
        escribe(t, Lado.PERSONA, persona, "Sí, acá está");

        var despues = bandeja.ver(t, IP, como(operador));
        assertThat(despues.comun().estado()).isEqualTo("EN_ATENCION");
        assertThat(Duration.between(antes, despues.venceResolucionEn())).isEqualTo(Duration.ofHours(1));
    }

    @Test
    @DisplayName(
            "Dado un ticket abierto desde un movimiento · Cuando su servicio dueño no confirma que es de la persona"
                    + " · Entonces se abre igual y el operador lo ve sin verificar")
    void operacionAdjunta() {
        UUID persona = usuario();
        UUID operador = usuario();
        UUID suya = UUID.randomUUID();
        suyas.add(suya);
        assertThat(verificada(persona, operador, new VistasDeSoporte.Referencia("MOVIMIENTO", suya)))
                .isTrue();
        assertThat(verificada(persona, operador, new VistasDeSoporte.Referencia("MOVIMIENTO", UUID.randomUUID())))
                .isFalse();
        assertThat(verificada(persona, operador, null)).as("sin operacion").isNull();
    }

    private Boolean verificada(UUID persona, UUID operador, VistasDeSoporte.Referencia ref) {
        var t = pedir.abrir(new Pedido(UUID.randomUUID(), "PAGOS", "asunto", "texto", ref), como(persona));
        return bandeja.ver(t.id(), IP, como(operador)).referenciaVerificada();
    }

    @Test
    @DisplayName("rls: el horario se consulta con el rol del servicio, y dice si ahora se atiende")
    void horario() {
        assertThat(pedir.atencion().abiertoAhora()).as("lunes 9:00").isTrue();
        reloj.avanzar(Duration.ofHours(12));
        assertThat(pedir.atencion().abiertoAhora()).as("lunes 21:00").isFalse();
    }

    @Test
    @DisplayName("Dado un ticket cerrado · Cuando la persona escribe · Entonces recibe 409 AP-CU160-03")
    void cerrado() {
        UUID persona = usuario();
        UUID t = ticketDe(persona);
        pedir.cerrar(t, como(persona));
        pedir.cerrar(t, como(persona));

        rechaza(() -> escribe(t, Lado.PERSONA, persona, "¿siguen ahí?"), "AP-CU160-03");
        rechaza(() -> fotos.subir(t, Lado.PERSONA, new ArchivoSubido(4, JPEG), como(persona)), "AP-CU160-03");
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.evento_ticket WHERE ticket_atencion_id = ? AND tipo = 'ESTADO'",
                        t))
                .as("cerrar dos veces deja una sola fila")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Rechaza: vacio AP-CU160-02, tope de tickets AP-CU160-01, limite por minuto AP-CU160-04")
    void topes() {
        UUID persona = usuario();
        rechaza(
                () -> pedir.abrir(new Pedido(UUID.randomUUID(), "OTRO", "   ", "algo", null), como(persona)),
                "AP-CU160-02");
        UUID t = ticketDe(persona);
        rechaza(() -> escribe(t, Lado.PERSONA, persona, "  "), "AP-CU160-02");
        ticketDe(persona);
        ticketDe(persona);
        rechaza(() -> ticketDe(persona), "AP-CU160-01");
        escribe(t, Lado.PERSONA, persona, "cuarto mensaje");
        escribe(t, Lado.PERSONA, persona, "quinto mensaje");
        rechaza(() -> escribe(t, Lado.PERSONA, persona, "sexto en el mismo minuto"), "AP-CU160-04");
        reloj.avanzar(Duration.ofSeconds(61));
        assertThat(escribe(t, Lado.PERSONA, persona, "ya puede").secuencia()).isEqualTo(4);
    }

    @Test
    @DisplayName("Rechaza: un archivo que no es foto AP-CU160-05, un adjunto usado o ajeno AP-CU160-06,"
            + " sin almacen AP-CU160-07 y un idCliente de otro ticket AP-CU160-08")
    void adjuntosEIdentificadores() {
        UUID persona = usuario();
        UUID t = ticketDe(persona);
        UUID otro = ticketDe(persona);
        byte[] exe = {'M', 'Z', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        rechaza(() -> fotos.subir(t, Lado.PERSONA, new ArchivoSubido(12, exe), como(persona)), "AP-CU160-05");
        byte[] audio = {'O', 'g', 'g', 'S', 0, 0, 0, 0, 0, 0, 0, 0};
        rechaza(() -> fotos.subir(t, Lado.PERSONA, new ArchivoSubido(12, audio), como(persona)), "AP-CU160-05");
        UUID foto = fotos.subir(t, Lado.PERSONA, new ArchivoSubido(4, JPEG), como(persona))
                .id();
        rechaza(
                () -> conversar.escribir(otro, Lado.PERSONA, UUID.randomUUID(), null, foto, como(persona)),
                "AP-CU160-06");
        UUID idCliente = UUID.randomUUID();
        var m = conversar.escribir(t, Lado.PERSONA, idCliente, null, foto, como(persona));
        assertThat(m.adjunto().tipoDetectado()).isEqualTo("image/jpeg");
        assertThat(conversar
                        .escribir(t, Lado.PERSONA, idCliente, null, foto, como(persona))
                        .id())
                .as("el reintento es el mismo mensaje")
                .isEqualTo(m.id());
        rechaza(() -> conversar.escribir(t, Lado.PERSONA, UUID.randomUUID(), null, foto, como(persona)), "AP-CU160-06");
        rechaza(() -> conversar.escribir(otro, Lado.PERSONA, idCliente, "x", null, como(persona)), "AP-CU160-08");
        almacen.caer();
        rechaza(() -> fotos.subir(t, Lado.PERSONA, new ArchivoSubido(4, JPEG), como(persona)), "AP-CU160-07");
    }

    @Test
    @DisplayName("Rechaza R-TKT-01 y R-TKT-03: la base no deja editar el hilo ni escribir por otro")
    void laBaseSostieneElHilo() {
        UUID persona = usuario();
        UUID t = ticketDe(persona);
        for (String borrar : List.of(
                "DELETE FROM conversaciones.mensaje_ticket WHERE ticket_atencion_id = ?",
                "DELETE FROM conversaciones.evento_ticket WHERE ticket_atencion_id = ?")) {
            assertThatThrownBy(() -> dslFixtura.execute(borrar, t)).as(borrar).hasMessageContaining("append-only");
        }
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO conversaciones.mensaje_ticket (ticket_atencion_id, secuencia, autor_id, lado,
                        id_cliente, texto, enviado_en) VALUES (?, 2, ?, 'PERSONA', gen_random_uuid(), 'x', now())""",
                        t,
                        usuario()))
                .hasMessageContaining("R-TKT-03");
    }
}
