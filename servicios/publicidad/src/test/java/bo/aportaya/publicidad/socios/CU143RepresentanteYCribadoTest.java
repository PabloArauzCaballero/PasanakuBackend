package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.ConsumidorDeCribadosKafka;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S1.M3 y M4 · representante legal (identidad.consultarNivelKyc) y cribado (cumplimiento.cribarContraparte +
 * consumo de cumplimiento.cribado_resuelto) contra PostgreSQL real; identidad y cumplimiento son los dobles declarados
 * de {@link DoblesDeSocios} en sus tres niveles. R-UIF-14 (quien resuelve la coincidencia y cuando) es de cumplimiento:
 * publicidad solo acepta del evento un resultado del contrato (CONFIRMADA o DESCARTADA) y nunca resuelve el cribado.
 */
class CU143RepresentanteYCribadoTest extends BaseDeSocios {

    UUID abrir(UUID operador) {
        return cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
    }

    @Test
    @DisplayName(
            "rechaza un representante sin KYC aprobado (409 AP-CU143-04) y uno inexistente (404); con KYC queda designado")
    void representante() {
        UUID operador = usuario();
        UUID socio = abrir(operador);
        UUID basico = usuario();
        identidad.niveles.put(basico, "BASICO");
        assertThatThrownBy(() -> designar(socio, basico, sesionDe(operador)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(409);
                    assertThat(x.codigo()).isEqualTo("AP-CU143-04");
                });
        assertThatThrownBy(() -> designar(socio, UUID.randomUUID(), sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        UUID intermedio = usuario();
        identidad.niveles.put(intermedio, "INTERMEDIO"); // limite: el escalon de abajo ya no alcanza
        assertThatThrownBy(() -> designar(socio, intermedio, sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU143-04"));
        UUID justo = usuario();
        identidad.niveles.put(justo, "COMPLETO");
        var vista = designar(socio, justo, sesionDe(operador));
        assertThat(vista.ficha().representanteLegalId()).isEqualTo(justo);
        assertThat(vista.ficha().kycAprobado()).isTrue();
        assertThat(vista.faltantes()).doesNotContain("REPRESENTANTE_LEGAL", "KYC_REPRESENTANTE");
    }

    @Test
    @DisplayName("rechaza designar con identidad caída: 503 AP-CU143-08 y el expediente no cambia")
    void identidadCaida() {
        UUID operador = usuario();
        UUID socio = abrir(operador);
        identidad.caida = true;
        assertThatThrownBy(() -> designar(socio, usuario(), sesionDe(operador)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(503);
                    assertThat(x.codigo()).isEqualTo("AP-CU143-08");
                });
        assertThat(uno("SELECT representante_legal_id FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo("null");
    }

    @Test
    @DisplayName(
            "rechaza pedir el cribado sin representante (409 AP-CU143-05) y con cumplimiento caído (503, nada cambia)")
    void cribadoSinRepresentanteOCaido() {
        UUID operador = usuario();
        UUID socio = abrir(operador);
        assertThatThrownBy(() -> cribar(socio, UUID.randomUUID().toString(), sesionDe(operador)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.codigo()).isEqualTo("AP-CU143-05");
                    assertThat(x.detalle()).containsKey("faltantes");
                });
        UUID rep = usuario();
        identidad.niveles.put(rep, "COMPLETO");
        designar(socio, rep, sesionDe(operador));
        cumplimiento.caida = true;
        assertThatThrownBy(() -> cribar(socio, UUID.randomUUID().toString(), sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(503));
        assertThat(uno("SELECT cribado_id FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?", socio))
                .isEqualTo("null");
    }

    @Test
    @DisplayName(
            "reintento: el cribado con COINCIDENCIA_POTENCIAL deja el expediente OBSERVADO y la misma clave no criba dos veces")
    void coincidenciaPotencial() {
        UUID operador = usuario();
        UUID socio = abrir(operador);
        UUID rep = usuario();
        identidad.niveles.put(rep, "COMPLETO");
        designar(socio, rep, sesionDe(operador));
        cumplimiento.resultado = "COINCIDENCIA_POTENCIAL";
        String clave = UUID.randomUUID().toString();
        var una = cribar(socio, clave, sesionDe(operador));
        var otra = cribar(socio, clave, sesionDe(operador));
        assertThat(una.ficha().estado()).isEqualTo("OBSERVADO");
        assertThat(otra.ficha().cribadoId()).isEqualTo(una.ficha().cribadoId());
        assertThat(una.faltantes()).contains("CRIBADO");
        assertThat(cumplimiento.porClave).hasSize(1);
    }

    @Test
    @DisplayName(
            "concurrencia R1-641 #1 (orden secuencial): si el representante cambia mientras cumplimiento criba, el cribado de A no se guarda (409) y B no se aprueba sin cribar")
    void representanteCambiaDuranteElCribado() {
        UUID operador = usuario();
        UUID socio = abrir(operador);
        UUID a = usuario();
        UUID b = usuario();
        identidad.niveles.put(a, "COMPLETO");
        identidad.niveles.put(b, "COMPLETO");
        designar(socio, a, sesionDe(operador));
        cumplimiento.durante = () -> designar(socio, b, sesionDe(operador));
        assertThatThrownBy(() -> cribar(socio, UUID.randomUUID().toString(), sesionDe(operador)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(409);
                    assertThat(x.codigo()).isEqualTo("AP-CU143-05");
                    assertThat(x.detalle()).containsEntry("faltantes", java.util.List.of("CRIBADO"));
                });
        assertThat(uno("SELECT cribado_id FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?", socio))
                .isEqualTo("null");
        assertThat(uno("SELECT representante_legal_id FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo(b.toString());
        cumplimiento.durante = () -> {};
        var ok = cribar(socio, UUID.randomUUID().toString(), sesionDe(operador)); // de nuevo, ya de B
        assertThat(ok.ficha().cribadoId()).isNotNull();
        assertThat(ok.faltantes()).doesNotContain("CRIBADO");
        System.out.println("CARRERA | cribado de A descartado (409), re-cribado de B guardado");
    }

    @Test
    @DisplayName(
            "concurrencia R2-641 #1: con designarRepresentante(B) en vuelo (sin confirmar), guardarCribado de A espera, relee y no escribe (0 filas)")
    void cribadoConDesignacionEnVuelo() throws Exception {
        UUID operador = usuario();
        UUID socio = abrir(operador);
        UUID a = usuario();
        UUID b = usuario();
        identidad.niveles.put(a, "COMPLETO");
        identidad.niveles.put(b, "COMPLETO");
        designar(socio, a, sesionDe(operador));
        var c = bo.aportaya.plataforma.pruebas.BaseDePrueba.contenedor();
        var enVuelo = java.sql.DriverManager.getConnection(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        enVuelo.setAutoCommit(false);
        var hilo = java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            // Sesion 1: la designacion de B corre su SQL real y queda SIN confirmar, con las filas bloqueadas.
            expedientesRepo.designarRepresentante(
                    org.jooq.impl.DSL.using(enVuelo, org.jooq.SQLDialect.POSTGRES),
                    socio,
                    b,
                    true,
                    java.time.OffsetDateTime.now());
            // Sesion 2 (otra conexion): el guardado del cribado de A; arranca con la instantanea que aun ve a A.
            var guardado = hilo.submit(() -> tx.en(
                    sesionDe(operador),
                    d -> expedientesRepo.guardarCribado(
                            d,
                            socio,
                            a,
                            UUID.randomUUID(),
                            "SIN_COINCIDENCIA",
                            false,
                            java.time.OffsetDateTime.now())));
            // Se confirma la sesion 1 recien cuando la base muestra a la 2 esperando el bloqueo (condicion, no tiempo).
            while (contar(
                            """
                            SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'
                            AND query LIKE 'UPDATE publicidad.expediente_kyb_socio%SET cribado_id%'
                            """)
                    < 1) {
                if (guardado.isDone()) {
                    break;
                }
                Thread.onSpinWait();
            }
            enVuelo.commit();
            assertThat(guardado.get(30, java.util.concurrent.TimeUnit.SECONDS)).isZero();
        } finally {
            enVuelo.close();
            hilo.shutdown();
        }
        assertThat(uno("SELECT representante_legal_id FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo(b.toString());
        assertThat(uno("SELECT cribado_id FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?", socio))
                .isEqualTo("null");
        System.out.println(
                "CONCURRENCIA | guardarCribado(A) con designarRepresentante(B) en vuelo -> 0 filas, cribado_id NULL");
    }

    @Test
    @DisplayName("evento duplicado: cribado_resuelto DESCARTADA vuelve el expediente a EN_REVISION una sola vez")
    void eventoDuplicado() {
        UUID operador = usuario();
        UUID socio = abrir(operador);
        UUID rep = usuario();
        identidad.niveles.put(rep, "COMPLETO");
        designar(socio, rep, sesionDe(operador));
        cumplimiento.resultado = "COINCIDENCIA_POTENCIAL";
        UUID cribadoId = cribar(socio, UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .cribadoId();
        var consumidor =
                new ConsumidorDeCribadosKafka(datos, controlesRepo, frenoRepo, transacciones, Reloj.delSistema());
        UUID evento = UUID.randomUUID();
        String cuerpo =
                "{\"cribadoId\":\"" + cribadoId + "\",\"referenciaId\":\"" + socio + "\",\"resultado\":\"DESCARTADA\"}";
        boolean primero = consumidor.procesar(evento, UUID.randomUUID(), cuerpo);
        boolean segundo = consumidor.procesar(evento, UUID.randomUUID(), cuerpo);
        assertThat(primero).isTrue();
        assertThat(segundo).isFalse();
        assertThat(uno("SELECT estado FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?", socio))
                .isEqualTo("EN_REVISION");
        assertThat(contar("SELECT count(*) FROM publicidad.evento_consumido WHERE id_evento = ?", evento))
                .isEqualTo(1);
        System.out.println("IDEMPOTENCIA | cribado_resuelto x2 mismo event_id -> " + primero + " / " + segundo);
    }

    @Test
    @DisplayName("rechaza un cribado_resuelto con un resultado fuera del contrato (R-UIF-14 lo resuelve cumplimiento)")
    void eventoInvalido() {
        var consumidor =
                new ConsumidorDeCribadosKafka(datos, controlesRepo, frenoRepo, transacciones, Reloj.delSistema());
        assertThatThrownBy(() -> consumidor.procesar(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "{\"cribadoId\":\"" + UUID.randomUUID() + "\",\"resultado\":\"SIN_COINCIDENCIA\"}"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), "{no es json"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName(
            "rechaza aprobar con el cribado de un representante anterior: designar a otro invalida el cribado (409 AP-CU143-05 con CRIBADO, R0-641 #1)")
    void cambiarRepresentanteInvalidaElCribado() {
        UUID abre = usuario();
        UUID socio = expedienteCompleto(abre);
        UUID otro = usuario();
        identidad.niveles.put(otro, "COMPLETO");
        designar(socio, otro, sesionDe(abre));
        assertThat(uno(
                        """
                        SELECT coalesce(cribado_id::text, '-') || '|' || coalesce(resultado_cribado, '-') || '|' || estado
                        FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?
                        """,
                        socio))
                .isEqualTo("-|-|EN_REVISION");
        assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(usuario())))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(409);
                    assertThat(x.codigo()).isEqualTo("AP-CU143-05");
                    assertThat(x.detalle().get("faltantes")).isEqualTo(java.util.List.of("CRIBADO"));
                });
        // Con el cribado del representante vigente se vuelve a poder aprobar; re-designar al MISMO no lo invalida.
        cribar(socio, UUID.randomUUID().toString(), sesionDe(abre));
        designar(socio, otro, sesionDe(abre));
        assertThat(resolver(socio, "APROBAR", null, sesionDe(usuario())).ficha().estado())
                .isEqualTo("APROBADO");
    }

    @Test
    @DisplayName(
            "rechaza que un cribado limpio nuevo levante la observación del operador: sigue OBSERVADO con su motivo (R0-641 #4)")
    void cribadoNoPisaLaObservacionDelOperador() {
        UUID abre = usuario();
        UUID socio = expedienteCompleto(abre);
        resolver(socio, "OBSERVAR", "Falta aclarar el domicilio", sesionDe(usuario()));
        cribar(socio, UUID.randomUUID().toString(), sesionDe(abre));
        assertThat(uno(
                        """
                        SELECT estado || '|' || motivo_decision || '|' || resultado_cribado
                        FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?
                        """,
                        socio))
                .isEqualTo("OBSERVADO|Falta aclarar el domicilio|SIN_COINCIDENCIA");
    }
}
