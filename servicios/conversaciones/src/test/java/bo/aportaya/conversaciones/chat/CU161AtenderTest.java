package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEvento;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionDeSoporte.Novedad;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.dominio.soporte.FiltroDeBandeja;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-161 contra PostgreSQL real. */
class CU161AtenderTest extends BaseDeSoporte {

    @Test
    @DisplayName("Dado un ticket sin asignar · Cuando dos operadores lo toman a la vez"
            + " · Entonces uno lo atiende y el otro recibe 409 AP-CU161-01")
    void dosALaVez() throws Exception {
        UUID t = ticketDe(usuario());
        List<UUID> operadores = List.of(usuario(), usuario());

        var r = CU152LimiteConcurrenteTest.enParalelo(2, i -> () -> atender.tomar(t, como(operadores.get(i))));

        assertThat(r.stream().filter(VistaEnAtencion.class::isInstance)).hasSize(1);
        var perdedor = r.stream().filter(Throwable.class::isInstance).toList();
        assertThat(perdedor).hasSize(1);
        assertThat(codigo((Throwable) perdedor.getFirst())).isEqualTo("AP-CU161-01");
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.evento_ticket WHERE ticket_atencion_id = ? AND tipo = 'TOMADO'",
                        t))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una nota interna en un ticket · Cuando la persona lista sus tickets, el ticket y sus mensajes"
            + " · Entonces la nota no aparece ni cambia nada de lo que ve")
    void laNotaNoSeFiltra() {
        UUID persona = usuario();
        UUID operador = usuario();
        UUID t = tomadoPor(persona, operador);
        var antes = List.of(
                pedir.listar(20, null, como(persona)),
                pedir.ver(t, como(persona)),
                conversar.listar(t, Lado.PERSONA, null, null, 50, IP, como(persona)));
        avisos.clear();
        reloj.avanzar(Duration.ofMinutes(3));

        String secreto = "SOSPECHA-" + UUID.randomUUID();
        UUID idCliente = UUID.randomUUID();
        var nota = atender.anotar(t, idCliente, secreto, como(operador));
        assertThat(atender.anotar(t, idCliente, secreto, como(operador)).id()).isEqualTo(nota.id());
        atender.priorizar(t, "URGENTE", "lo pidio riesgos", como(operador));

        var despues = List.of(
                pedir.listar(20, null, como(persona)),
                pedir.ver(t, como(persona)),
                conversar.listar(t, Lado.PERSONA, null, null, 50, IP, como(persona)));
        assertThat(despues).isEqualTo(antes);
        assertThat(avisos).isNotEmpty().noneMatch(Novedad::visibleParaPersona);
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.evento_dominio WHERE agregado_id = ? AND payload::text LIKE ?",
                        t,
                        "%" + secreto + "%"))
                .as("la nota no viaja en ningun evento")
                .isZero();
        assertThat(bandeja.notas(t, 20, null, IP, como(operador)).elementos())
                .singleElement()
                .satisfies(n -> assertThat(n.texto()).isEqualTo(secreto));
    }

    @Test
    @DisplayName("Dado un operador que abrió un ticket como participante · Cuando busca ese ticket en la bandeja o lo"
            + " abre · Entonces no aparece y recibe 404")
    void elPropioNo() {
        UUID yo = operadorActivo();
        UUID otro = operadorActivo();
        UUID t = ticketDe(yo);

        assertThat(bandeja.listar(TODO, 50, null, como(yo)).elementos())
                .noneMatch(x -> x.comun().id().equals(t));
        List<Runnable> intentos = List.of(
                () -> bandeja.ver(t, IP, como(yo)),
                () -> bandeja.notas(t, 20, null, IP, como(yo)),
                () -> bandeja.historial(t, 20, null, IP, como(yo)),
                () -> conversar.listar(t, Lado.SOPORTE, null, null, 20, IP, como(yo)),
                () -> atender.tomar(t, como(yo)),
                () -> atender.anotar(t, UUID.randomUUID(), "x", como(yo)),
                () -> atender.reasignar(t, otro, "motivo", como(yo)));
        for (var intento : intentos) {
            assertThatThrownBy(intento::run).isInstanceOf(ErroresDelChat.NoEncontrado.class);
        }
        CU160PedirAyudaTest.rechaza(() -> atender.reasignar(t, yo, "que lo vea su duenio", como(otro)), "AP-CU161-04");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE conversaciones.ticket_atencion SET asignado_a = persona_id, estado = 'EN_ATENCION' WHERE id = ?",
                        t))
                .as("R-TKT-04 en la base")
                .hasMessageContaining("ck_ticket_atencion_no_a_si_mismo");
    }

    @Test
    @DisplayName("Dado un operador sin el ticket asignado · Cuando responde · Entonces recibe 409 AP-CU161-02")
    void sinAsignar() {
        UUID duenio = usuario();
        UUID otro = usuario();
        UUID t = tomadoPor(usuario(), duenio);

        CU160PedirAyudaTest.rechaza(() -> escribe(t, Lado.SOPORTE, otro, "hola"), "AP-CU161-02");
        CU160PedirAyudaTest.rechaza(() -> atender.cambiarEstado(t, "RESUELTO", "listo", como(otro)), "AP-CU161-02");
        CU160PedirAyudaTest.rechaza(
                () -> fotos.subir(t, Lado.SOPORTE, new ArchivoSubido(4, CU160PedirAyudaTest.JPEG), como(otro)),
                "AP-CU161-02");
        var m = escribe(t, Lado.SOPORTE, duenio, "ya lo miro");
        assertThat(m.lado()).isEqualTo("SOPORTE");
        assertThat(bandeja.ver(t, IP, como(otro)).primeraRespuestaEn()).isNotNull();
    }

    @Test
    @DisplayName("Rechaza AP-CU161-03: transiciones que el estado no admite; RESUELTO exige mensaje (AP-CU160-02)")
    void transiciones() {
        UUID persona = usuario();
        UUID op = usuario();
        UUID t = ticketDe(persona);
        CU160PedirAyudaTest.rechaza(() -> atender.cambiarEstado(t, "RESUELTO", "x", como(op)), "AP-CU161-03");
        atender.tomar(t, como(op));
        CU160PedirAyudaTest.rechaza(() -> atender.cambiarEstado(t, "CERRADO", null, como(op)), "AP-CU161-03");
        CU160PedirAyudaTest.rechaza(() -> atender.cambiarEstado(t, "RESUELTO", " ", como(op)), "AP-CU160-02");
        atender.cambiarEstado(t, "RESUELTO", "Ya se acreditó.", como(op));
        atender.cambiarEstado(t, "RESUELTO", "Ya se acreditó.", como(op));
        assertThat(conversar
                        .listar(t, Lado.PERSONA, null, null, 50, IP, como(persona))
                        .elementos())
                .as("repetir no manda dos veces el mensaje")
                .hasSize(2);
        CU160PedirAyudaTest.rechaza(() -> atender.priorizar(t, "BAJA", "motivo", como(op)), "AP-CU161-03");

        escribe(t, Lado.PERSONA, persona, "Sigue sin aparecer");
        var reabierto = bandeja.ver(t, IP, como(op));
        assertThat(reabierto.comun().estado()).isEqualTo("EN_ATENCION");
        assertThat(reabierto.comun().resueltoEn()).isNull();

        pedir.cerrar(t, como(persona));
        CU160PedirAyudaTest.rechaza(() -> atender.reasignar(t, operadorActivo(), "motivo", como(op)), "AP-CU161-03");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE conversaciones.ticket_atencion SET estado = 'EN_ATENCION', cerrado_en = NULL WHERE id = ?",
                        t))
                .hasMessageContaining("R-TKT-02");
    }

    @Test
    @DisplayName("Rechaza AP-CU161-04 a quien no usa la bandeja; reasignar deja el historial con alias y motivo")
    void reasignar() {
        UUID a = usuario();
        UUID b = operadorActivo();
        atender.presentarse("Beto", como(b));
        UUID t = tomadoPor(usuario(), a);
        CU160PedirAyudaTest.rechaza(() -> atender.reasignar(t, usuario(), "motivo", como(a)), "AP-CU161-04");

        var v = atender.reasignar(t, b, "es del turno tarde", como(a));

        assertThat(v.operador().alias()).isEqualTo("Beto");
        assertThat(v.comun().estado()).isEqualTo("EN_ATENCION");
        var eventos = bandeja.historial(t, 2, null, IP, como(b));
        VistaEvento ultimo = eventos.elementos().getFirst();
        assertThat(ultimo.tipo()).isEqualTo("REASIGNADO");
        assertThat(ultimo.a()).isEqualTo("Beto");
        assertThat(ultimo.motivo()).isEqualTo("es del turno tarde");
        assertThat(bandeja.historial(t, 2, eventos.proximoCursor(), IP, como(b)).elementos())
                .extracting(VistaEvento::tipo)
                .as("la segunda pagina sigue donde quedo")
                .containsExactly("ABIERTO");
        CU160PedirAyudaTest.rechaza(() -> escribe(t, Lado.SOPORTE, a, "todavia yo"), "AP-CU161-02");
    }

    @Test
    @DisplayName("Rechaza un cursor de otra bandeja; ordena por vencimiento, filtra y pagina sin repetir")
    void bandejaOrdenada() {
        UUID op = usuario();
        List<UUID> mios = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            mios.add(tomadoPor(usuario(), op));
            reloj.avanzar(Duration.ofMinutes(1));
        }
        atender.priorizar(mios.get(3), "URGENTE", "motivo", como(op));
        atender.cambiarEstado(mios.get(0), "ESPERANDO_PERSONA", "¿Tenés el comprobante?", como(op));
        var filtro = new FiltroDeBandeja(List.of(), null, null, "MIOS", false);

        List<UUID> vistos = new ArrayList<>();
        String cursor = null;
        do {
            var p = bandeja.listar(filtro, 2, cursor, como(op));
            p.elementos().forEach(x -> vistos.add(x.comun().id()));
            cursor = p.proximoCursor();
        } while (cursor != null);

        assertThat(vistos).containsExactly(mios.get(3), mios.get(1), mios.get(2), mios.get(4), mios.get(0));
        String deOtra = bandeja.listar(filtro, 2, null, como(op)).proximoCursor();
        assertThatThrownBy(() -> bandeja.listar(TODO, 2, deOtra, como(op)))
                .isInstanceOf(bo.aportaya.conversaciones.dominio.chat.Cursor.Ilegible.class);

        reloj.avanzar(Duration.ofMinutes(31));
        var vencidos = bandeja.listar(new FiltroDeBandeja(List.of(), null, null, "MIOS", true), 20, null, como(op));
        assertThat(vencidos.elementos()).singleElement().satisfies(x -> assertThat(x.vencido())
                .isTrue());
    }

    @Test
    @DisplayName("evento duplicado no aplica: el cierre automatico cierra una vez y respeta al que se reabrio")
    void cierreAutomatico() {
        UUID op = usuario();
        UUID persona = usuario();
        UUID vence = tomadoPor(usuario(), op);
        UUID reabierto = tomadoPor(persona, op);
        atender.cambiarEstado(vence, "RESUELTO", "listo", como(op));
        atender.cambiarEstado(reabierto, "RESUELTO", "listo", como(op));
        mantenimiento.cerrarResueltos();
        assertThat(bandeja.ver(vence, IP, como(op)).comun().estado()).isEqualTo("RESUELTO");

        reloj.avanzar(Duration.ofDays(8));
        escribe(reabierto, Lado.PERSONA, persona, "no quedo");
        mantenimiento.cerrarResueltos();
        mantenimiento.cerrarResueltos();

        assertThat(bandeja.ver(vence, IP, como(op)).comun().estado()).isEqualTo("CERRADO");
        assertThat(bandeja.ver(reabierto, IP, como(op)).comun().estado()).isEqualTo("EN_ATENCION");
        assertThat(bandeja.historial(vence, 1, null, IP, como(op))
                        .elementos()
                        .getFirst()
                        .actor())
                .as("lo hizo el sistema")
                .isNull();
    }

    @Test
    @DisplayName("rls y rastro: svc_conversaciones opera, y cada lectura del hilo por un operador queda registrada")
    void rastro() {
        UUID persona = usuario();
        UUID op = usuario();
        UUID t = tomadoPor(persona, op);
        conversar.listar(t, Lado.SOPORTE, null, null, 20, IP, como(op));
        conversar.listar(t, Lado.PERSONA, null, null, 20, IP, como(persona));
        assertThat(contar(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?",
                        op,
                        persona))
                .isEqualTo(1);
        bandeja.ver(t, IP, como(op));
        bandeja.notas(t, 20, null, IP, como(op));
        bandeja.historial(t, 20, null, IP, como(op));
        assertThat(contar(
                        "SELECT count(DISTINCT justificacion) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?",
                        op,
                        persona))
                .as("hilo, ficha, notas e historial")
                .isEqualTo(4);
        for (String tabla : List.of("mensaje_ticket", "nota_ticket", "evento_ticket")) {
            assertThat(contar(
                            "SELECT (has_table_privilege('svc_conversaciones', ?, 'INSERT') AND NOT has_table_privilege('svc_conversaciones', ?, 'UPDATE') AND NOT has_table_privilege('svc_conversaciones', ?, 'DELETE'))::int",
                            "conversaciones." + tabla,
                            "conversaciones." + tabla,
                            "conversaciones." + tabla))
                    .as(tabla)
                    .isEqualTo(1);
        }
    }
}
