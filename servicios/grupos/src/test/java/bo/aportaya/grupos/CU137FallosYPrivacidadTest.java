package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.ConsultarDetalleDelGrupo;
import bo.aportaya.grupos.aplicacion.OrdenDeCobro;
import bo.aportaya.plataforma.datos.Datos;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-137 · ADR-059 · Lo que no se puede romper: grupos sorteados intactos, {@code transparencia} caida o con una
 * respuesta con hueco (nivel invalido del contrato: el inicio falla limpio y nada cambia), y la privacidad (solo mi
 * calificacion en el detalle, ningun puntaje en los eventos). Postgres real con el rol de produccion. Datos sinteticos.
 */
class CU137FallosYPrivacidadTest extends BaseDeCU137 {

    @Test
    @DisplayName("Dado un grupo sorteado antes de la regla · Cuando se consulta su orden · "
            + "Entonces conserva sus turnos de sorteo intactos")
    void sorteadoAntesConservaSuOrden() {
        UUID grupo = fixtura.grupoConformado(4);
        List<UUID> cupos = fixtura.cuposOcupados(grupo, 4);
        List<UUID> periodos = fixtura.periodos(grupo, 4, new BigDecimal("2000.00"));
        var compromiso = transaccion.execute(e -> sortear.comprometer(grupo, List.of(), Optional.empty(), contexto()));
        transaccion.execute(e -> sortear.revelar(
                compromiso.sorteoId(),
                compromiso.semilla(),
                List.of(),
                periodos,
                new BigDecimal("2000.00"),
                Optional.empty(),
                contexto()));
        List<String> sorteado = ordenDeCobro(grupo);
        UUID integrante = usuarioDelCupo(grupo, 2);

        assertThatThrownBy(() -> iniciarConRolReal(grupo, UUID.randomUUID()))
                .satisfies(e -> assertThat(codigo(e)).isIn("AP-CU69-07", "AP-CU69-17"));
        var detalle =
                transaccion.execute(t -> new ConsultarDetalleDelGrupo(new Datos(dsl)).consultar(grupo, de(integrante)));

        assertThat(ordenDeCobro(grupo))
                .isEqualTo(sorteado)
                .hasSize(cupos.size())
                .allMatch(s -> s.endsWith(":SORTEO"));
        assertThat(contar("SELECT count(*) FROM grupos.calificacion_turno WHERE grupo_id = ?", grupo))
                .isZero();
        assertThat(calificaciones.vecesPreguntado()).isZero();
        assertThat(detalle.ordenDeCobro().criterio()).isEqualTo("SORTEO");
        assertThat(detalle.ordenDeCobro().miCalificacion()).isNull();
    }

    @Test
    @DisplayName("Dado transparencia sin responder · Cuando el organizador inicia el grupo · "
            + "Entonces falla con AP-CU137-01 y el grupo queda sin cambios")
    void transparenciaCaida() {
        UUID grupo = grupoAbierto(4, del1Al(3), Set.of());
        calificaciones.caido();
        Map<String, Object> antes = grupo(grupo);

        assertThatThrownBy(() -> iniciarConRolReal(grupo, UUID.randomUUID()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU137-01"));

        assertThat(grupo(grupo)).isEqualTo(antes).containsEntry("estado", "ABIERTO_A_INSCRIPCION");
        assertThat(contar("SELECT count(*) FROM grupos.turno WHERE grupo_id = ?", grupo))
                .isZero();
        assertThat(contar("SELECT count(*) FROM grupos.periodo WHERE grupo_id = ?", grupo))
                .isZero();
        assertThat(contar("SELECT count(*) FROM grupos.calificacion_turno WHERE grupo_id = ?", grupo))
                .isZero();
        assertThat(contar("SELECT count(*) FROM grupos.historial_estado_grupo WHERE grupo_id = ?", grupo))
                .isZero();
        assertThat(contar("SELECT count(*) FROM grupos.evento_dominio WHERE agregado_id = ?", grupo))
                .isZero();
        assertThat(contar(
                        "SELECT count(*) FROM grupos.cupo WHERE grupo_id = ? AND numero = 4 AND estado = 'LIBRE'",
                        grupo))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un integrante sin calificacion en la respuesta · Cuando se inicia el grupo · "
            + "Entonces falla con AP-CU137-02 y el grupo queda sin cambios")
    void respuestaConHueco() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones.sinResponderA(u.get(2));

        assertThatThrownBy(() -> iniciarConRolReal(grupo, UUID.randomUUID()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU137-02"));

        assertThat(grupo(grupo)).containsEntry("estado", "ABIERTO_A_INSCRIPCION");
        assertThat(contar("SELECT count(*) FROM grupos.turno WHERE grupo_id = ?", grupo))
                .isZero();
        assertThat(contar("SELECT count(*) FROM grupos.calificacion_turno WHERE grupo_id = ?", grupo))
                .isZero();
    }

    @Test
    @DisplayName("Dado un grupo iniciado por calificacion · Cuando un integrante consulta el detalle · "
            + "Entonces ve el orden de todos y solo su propia calificacion")
    void detalleConSoloMiCalificacion() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones
                .conPuntaje(u.get(0), "610.00")
                .conPuntaje(u.get(1), "720.50")
                .conPuntaje(u.get(3), "698.25");
        iniciarConRolReal(grupo, UUID.randomUUID());
        var consulta = new ConsultarDetalleDelGrupo(new Datos(dsl));

        var mio = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consulta.consultar(grupo, de(u.get(3)));
        });
        var sinHistorial = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consulta.consultar(grupo, de(u.get(2)));
        });

        assertThat(mio.ordenDeCobro().criterio()).isEqualTo("CALIFICACION");
        assertThat(mio.ordenDeCobro().asignadoEn()).isNotNull();
        assertThat(mio.integrantes())
                .extracting(ConsultarDetalleDelGrupo.Integrante::turno)
                .containsExactlyInAnyOrder(1, 2, 3, 4);
        var mi = mio.ordenDeCobro().miCalificacion();
        assertThat(mi.turno()).isEqualTo(2);
        assertThat(mi.tieneHistorial()).isTrue();
        assertThat(mi.puntaje()).isEqualByComparingTo("698.25");
        assertThat(mi.factores()).extracting(OrdenDeCobro.Factor::codigo).containsExactly("PUNTUALIDAD");
        // Nada de la calificacion de otro: ni su puntaje en ningun campo del detalle.
        assertThat(mio.toString()).doesNotContain("720.50", "610.00");
        var otro = sinHistorial.ordenDeCobro().miCalificacion();
        assertThat(otro.turno()).isEqualTo(4);
        assertThat(otro.tieneHistorial()).isFalse();
        assertThat(otro.puntaje()).isNull();
        assertThat(otro.factores()).isEmpty();
        assertThat(sinHistorial.toString()).doesNotContain("698.25", "720.50", "610.00");
    }

    @Test
    @DisplayName(
            "rechaza publicar puntajes en los eventos del inicio: grupo_iniciado y turnos_asignados sin calificaciones")
    void rechazaPuntajesEnEventos() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones.conPuntaje(u.get(1), "731.40").conPuntaje(u.get(2), "512.75");
        iniciarConRolReal(grupo, UUID.randomUUID());

        List<String> tipos = dsl.fetch("SELECT tipo FROM grupos.evento_dominio WHERE agregado_id = ?", grupo)
                .map(r -> r.get(0, String.class));
        List<String> cargas = dsl.fetch("SELECT payload::text FROM grupos.evento_dominio WHERE agregado_id = ?", grupo)
                .map(r -> r.get(0, String.class));
        assertThat(tipos).contains("grupos.grupo_iniciado", "grupos.turnos_asignados");
        assertThat(String.join("\n", cargas)).doesNotContain("731.40", "512.75", "puntaje", "PUNTUALIDAD");
    }

    @Test
    @DisplayName("rechaza un segundo inicio con otra clave: el orden ya fijado no se rehace (R-GRP-21)")
    void rechazaOtroInicio() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones.conPuntaje(u.get(0), "800.00");
        iniciarConRolReal(grupo, UUID.randomUUID());
        List<String> antes = ordenDeCobro(grupo);

        assertThatThrownBy(() -> iniciarConRolReal(grupo, UUID.randomUUID()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU69-17"));
        assertThat(ordenDeCobro(grupo)).isEqualTo(antes);
        assertThat(calificaciones.vecesPreguntado()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza un segundo turno con el mismo orden en el grupo: un orden unico por grupo (R-GRP-06)")
    void rechazaOrdenRepetido() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        iniciarConRolReal(grupo, UUID.randomUUID());

        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_grupos");
                    return dsl.execute(
                            """
                            INSERT INTO grupos.turno
                              (grupo_id, periodo_id, cupo_id, orden_asignado, estado, criterio_asignacion,
                               monto_estimado_cobro)
                            SELECT grupo_id, periodo_id, cupo_id, 1, 'PROGRAMADO', 'REPUTACION', 0
                              FROM grupos.turno WHERE grupo_id = ? AND orden_asignado = 2
                            """,
                            grupo);
                }))
                .hasMessageContaining("turno");
        assertThat(contar("SELECT count(*) FROM grupos.turno WHERE grupo_id = ?", grupo))
                .isEqualTo(4);
    }

    @Test
    @DisplayName("rechaza iniciar con transparencia apagada: el cliente REAL recibe conexion rechazada, el inicio falla"
            + " con AP-CU137-01 sin cambios y la misma clave funciona cuando vuelve")
    void rechazaConTransparenciaApagada() throws Exception {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        int puerto;
        try (var socket = new java.net.ServerSocket(0)) {
            puerto = socket.getLocalPort();
        }
        // Nada escucha en ese puerto: es transparencia apagada, no un doble que contesta.
        var apagada = new bo.aportaya.grupos.infraestructura.clientes.CalificacionesPorHttp(
                org.springframework.web.client.RestClient.builder(),
                "http://127.0.0.1:" + puerto,
                bo.aportaya.grupos.infraestructura.clientes.ConfiguracionDeCircuito.porOmision(),
                bo.aportaya.plataforma.web.clientes.CredencialDeServicio.fija("token-de-servicio-grupos"),
                60);
        var conApagada = new bo.aportaya.grupos.aplicacion.CU69IniciarGrupo(
                new Datos(dsl),
                new bo.aportaya.grupos.infraestructura.AdmisionRepositorio(),
                new bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema(),
                new bo.aportaya.plataforma.mensajeria.Outbox("grupos"),
                75,
                transaccion,
                apagada,
                new bo.aportaya.grupos.aplicacion.CU137AsignarOrdenPorCalificacion(
                        new bo.aportaya.plataforma.mensajeria.Outbox("grupos"),
                        new bo.aportaya.grupos.infraestructura.SorteoRepositorio(),
                        bo.aportaya.plataforma.dominio.Ids.seguros()));
        UUID clave = UUID.randomUUID();
        Map<String, Object> antes = grupo(grupo);
        long desde = System.nanoTime();

        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_grupos");
                    return conApagada.iniciar(grupo, clave, de(organizador));
                }))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU137-01"));

        assertThat(java.time.Duration.ofNanos(System.nanoTime() - desde)).isLessThan(java.time.Duration.ofSeconds(5));
        assertThat(grupo(grupo)).isEqualTo(antes);
        assertThat(contar("SELECT count(*) FROM grupos.turno WHERE grupo_id = ?", grupo))
                .isZero();
        assertThat(contar("SELECT count(*) FROM grupos.periodo WHERE grupo_id = ?", grupo))
                .isZero();
        assertThat(contar("SELECT count(*) FROM grupos.evento_dominio WHERE agregado_id = ?", grupo))
                .isZero();
        // Transparencia vuelve: la MISMA clave inicia el grupo una vez, con su orden.
        var otra = iniciarConRolReal(grupo, clave);
        assertThat(otra.estado()).isEqualTo("CONFORMADO");
        assertThat(contar("SELECT count(*) FROM grupos.turno WHERE grupo_id = ?", grupo))
                .isEqualTo(4);
    }
}
