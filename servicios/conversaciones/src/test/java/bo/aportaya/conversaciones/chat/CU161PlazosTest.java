package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.dominio.soporte.FiltroDeBandeja;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-161 · los plazos no se esconden ni se pierden. PAGOS nace ALTA: 2 h para responder y 8 h para resolver. */
class CU161PlazosTest extends BaseDeSoporte {

    @Test
    @DisplayName("Dado un ticket tomado al que nadie le respondió · Cuando el operador lo pone a esperar sin escribirle"
            + " · Entonces recibe 422 AP-CU160-02 y el vencimiento sigue corriendo")
    void esperarSinHaberRespondido() {
        UUID persona = usuario();
        UUID op = usuario();
        UUID t = tomadoPor(persona, op);
        var vence = ficha(t, op).proximoVencimientoEn();

        CU160PedirAyudaTest.rechaza(() -> esperar(t, null, op), "AP-CU160-02");
        CU160PedirAyudaTest.rechaza(() -> esperar(t, "  ", op), "AP-CU160-02");
        assertThat(ficha(t, op).comun().estado()).isEqualTo("EN_ATENCION");
        assertThat(ficha(t, op).proximoVencimientoEn()).isEqualTo(vence);

        reloj.avanzar(Duration.ofHours(3));
        var vencidos = new FiltroDeBandeja(List.of(), null, null, "MIOS", true);
        assertThat(bandeja.listar(vencidos, 20, null, como(op)).elementos()).hasSize(1);
    }

    @Test
    @DisplayName("Dado un operador que ya respondió · Cuando la persona vuelve a escribir"
            + " · Entonces para ponerlo a esperar tiene que contestarle de nuevo")
    void esperarDespuesDeResponder() {
        UUID persona = usuario();
        UUID op = usuario();
        UUID t = tomadoPor(persona, op);
        escribe(t, Lado.SOPORTE, op, "¿Tenés el comprobante?");
        esperar(t, null, op);
        assertThat(ficha(t, op).proximoVencimientoEn()).as("en pausa").isNull();
        assertThat(ficha(t, op).primeraRespuestaEn()).isNotNull();

        escribe(t, Lado.PERSONA, persona, "Acá está");
        CU160PedirAyudaTest.rechaza(() -> esperar(t, null, op), "AP-CU160-02");
        esperar(t, "Falta la fecha: ¿me la pasás?", op);
        assertThat(ficha(t, op).comun().estado()).isEqualTo("ESPERANDO_PERSONA");
    }

    @Test
    @DisplayName("Dado un ticket que estuvo en pausa · Cuando cambia la prioridad para arriba o para abajo"
            + " · Entonces el tiempo de la pausa se conserva")
    void prioridadConPausa() {
        UUID persona = usuario();
        UUID op = usuario();
        UUID t = tomadoPor(persona, op);
        OffsetDateTime apertura = ficha(t, op).comun().abiertoEn();
        esperar(t, "¿Tenés el comprobante?", op);
        reloj.avanzar(Duration.ofHours(3));
        escribe(t, Lado.PERSONA, persona, "Sí");

        // 4 h de URGENTE + 3 h de pausa desde las 9:00: hoy a las 16:00. Recalcular desde la apertura daria las 13:00.
        assertThat(priorizar(t, "URGENTE", op).venceResolucionEn()).isEqualTo(apertura.plusHours(7));
        // 20 h de MEDIA + 3 h: 9,5 h hoy, 10 h manana y 3,5 h pasado desde las 8:30.
        assertThat(priorizar(t, "MEDIA", op).venceResolucionEn())
                .isEqualTo(apertura.plusDays(2).plusHours(3));
        assertThat(priorizar(t, "ALTA", op).venceResolucionEn())
                .as("ida y vuelta: 8 h + 3 h")
                .isEqualTo(apertura.plusDays(1).plusHours(1));
    }

    @Test
    @DisplayName("Dado un ticket reabierto · Cuando cambia la prioridad"
            + " · Entonces el plazo cuenta desde la reapertura y no nace vencido")
    void prioridadReabierto() {
        UUID persona = usuario();
        UUID op = usuario();
        UUID t = tomadoPor(persona, op);
        atender.cambiarEstado(t, "RESUELTO", "Ya se acreditó.", como(op));
        reloj.avanzar(Duration.ofDays(2));
        escribe(t, Lado.PERSONA, persona, "Sigue sin aparecer");
        OffsetDateTime reapertura = ficha(t, op).comun().abiertoEn().plusDays(2);

        var urgente = priorizar(t, "URGENTE", op);
        assertThat(urgente.venceResolucionEn()).isEqualTo(reapertura.plusHours(4));
        assertThat(urgente.vencido()).isFalse();
        assertThat(priorizar(t, "ALTA", op).venceResolucionEn()).isEqualTo(reapertura.plusHours(8));
    }

    @Test
    @DisplayName("Dado un ticket sin responder · Cuando sube la prioridad"
            + " · Entonces se adelantan los dos vencimientos y no se regala lo ya consumido")
    void prioridadSinResponder() {
        UUID op = usuario();
        UUID t = tomadoPor(usuario(), op);
        OffsetDateTime apertura = ficha(t, op).comun().abiertoEn();
        reloj.avanzar(Duration.ofHours(1));

        var v = priorizar(t, "URGENTE", op);

        assertThat(v.proximoVencimientoEn()).isEqualTo(apertura.plusMinutes(30));
        assertThat(v.venceResolucionEn()).isEqualTo(apertura.plusHours(4));
        assertThat(v.vencido()).isTrue();
    }

    @Test
    @DisplayName("Dado un ticket que pasó su plazo · Cuando corre el control de vencidos"
            + " · Entonces el equipo recibe un solo aviso por ese vencimiento")
    void vencidoSeAvisaUnaVez() {
        UUID op = usuario();
        UUID persona = usuario();
        UUID t = tomadoPor(persona, op);
        UUID enPausa = tomadoPor(usuario(), op);
        esperar(enPausa, "¿Tenés el comprobante?", op);
        mantenimiento.avisarVencidos();
        assertThat(avisosDe("ticket_vencido", t)).as("todavia en plazo").isZero();

        reloj.avanzar(Duration.ofHours(3));
        mantenimiento.avisarVencidos();
        mantenimiento.avisarVencidos();
        assertThat(avisosDe("ticket_vencido", t)).isEqualTo(1);
        assertThat(avisosDe("ticket_vencido", enPausa)).isZero();

        escribe(t, Lado.SOPORTE, op, "Perdón la demora");
        mantenimiento.avisarVencidos();
        assertThat(avisosDe("ticket_vencido", t)).as("el nuevo plazo no vencio").isEqualTo(1);
        reloj.avanzar(Duration.ofDays(2));
        mantenimiento.avisarVencidos();
        assertThat(avisosDe("ticket_vencido", t)).as("vencio el de resolucion").isEqualTo(2);
    }

    @Test
    @DisplayName("Dado un ticket que nadie tomó · Cuando pasa su plazo y ya corrió el control de vencidos"
            + " · Entonces la bandeja lo muestra vencido")
    void elVencidoSinTomarSeVeEnLaBandeja() {
        UUID op = usuario();
        UUID t = ticketDe(usuario());
        var sinTomarVencidos = new FiltroDeBandeja(List.of(), null, null, "SIN_ASIGNAR", true);
        assertThat(bandeja.listar(sinTomarVencidos, 100, null, como(op)).elementos())
                .as("todavia en plazo")
                .noneMatch(v -> v.comun().id().equals(t));

        reloj.avanzar(Duration.ofHours(3));
        mantenimiento.avisarVencidos();
        assertThat(bandeja.listar(sinTomarVencidos, 100, null, como(op)).elementos())
                .filteredOn(v -> v.comun().id().equals(t))
                .singleElement()
                .satisfies(v -> assertThat(v.vencido()).isTrue());
    }

    @Test
    @DisplayName("Dado un ticket atendido · Cuando soporte escribe y cuando escribe la persona"
            + " · Entonces solo lo de soporte le avisa a la persona, sin el texto")
    void respondido() {
        UUID op = usuario();
        UUID persona = usuario();
        UUID t = tomadoPor(persona, op);
        String texto = "RESPUESTA-" + UUID.randomUUID();
        escribe(t, Lado.PERSONA, persona, "¿hola?");
        assertThat(avisosDe("ticket_respondido", t)).isZero();
        escribe(t, Lado.SOPORTE, op, texto);
        atender.cambiarEstado(t, "RESUELTO", texto, como(op));
        assertThat(avisosDe("ticket_respondido", t)).isEqualTo(2);
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.evento_dominio WHERE agregado_id = ? AND payload::text LIKE ?",
                        t,
                        "%" + texto + "%"))
                .isZero();
    }

    private int avisosDe(String tipo, UUID ticket) {
        return contar(
                "SELECT count(*) FROM conversaciones.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                "conversaciones." + tipo,
                ticket);
    }

    @Test
    @DisplayName("concurrencia: una foto y un texto de la misma persona a la vez no se bloquean entre si")
    void fotoYTextoALaVez() throws Exception {
        for (int vuelta = 0; vuelta < 25; vuelta++) {
            UUID persona = usuario();
            UUID t = ticketDe(persona);
            var r = CU152LimiteConcurrenteTest.enParalelo(
                    4,
                    i -> i % 2 == 0
                            ? (Callable<Object>) () -> escribe(t, Lado.PERSONA, persona, "hola")
                            : () -> fotos.subir(
                                    t, Lado.PERSONA, new ArchivoSubido(4, CU160PedirAyudaTest.JPEG), como(persona)));
            assertThat(r).as("vuelta " + vuelta).noneMatch(Throwable.class::isInstance);
        }
    }

    private VistaEnAtencion ficha(UUID t, UUID op) {
        return bandeja.ver(t, IP, como(op));
    }

    private VistaEnAtencion esperar(UUID t, String mensaje, UUID op) {
        return atender.cambiarEstado(t, "ESPERANDO_PERSONA", mensaje, como(op));
    }

    private VistaEnAtencion priorizar(UUID t, String prioridad, UUID op) {
        return atender.priorizar(t, prioridad, "motivo", como(op));
    }
}
