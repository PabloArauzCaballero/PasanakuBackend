package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU03AvisoDePep;
import bo.aportaya.cumplimiento.aplicacion.CU03AvisoDePep.Desenlace;
import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep.EntradaDeclaracion;
import bo.aportaya.cumplimiento.consumo.ConsumidorDeVerificacionesPepKafka;
import bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio;
import bo.aportaya.cumplimiento.infraestructura.MonitoreoLftRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-03 2a (E7) · el aviso de kyc sobre una persona expuesta politicamente llega a la bandeja de alertas, con el rol real del
 * servicio y contra el pacto {@code kyc-cumplimiento-verificacion-requiere-cumplimiento.json}. Datos sinteticos.
 */
class CU03AvisoDePepTest extends EscenarioDeConcurrenciaPep {

    private ConsumidorDeVerificacionesPepKafka consumidor;

    @BeforeEach
    void armarConsumidor() {
        // La fila de la semilla 08 (aplicar.sql no siembra), idempotente.
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.regla_monitoreo_lft (codigo, tipologia, descripcion, expresion, ventana_evaluacion,
                    umbral_monto, umbral_cantidad, severidad, accion_automatica, fuente_normativa, activa, vigente_desde)
                VALUES ('PEP_NO_DECLARADA', 'Persona expuesta sin declarar', 'Prueba', '{"tipo": "aviso_de_identidad"}'::jsonb,
                    '1 dia', 0, 1, 'ALTA', 'SOLO_ALERTAR', 'GAFI, Recomendacion 12', TRUE, now()),
                       ('PEP_SIN_CONFIRMAR', 'Persona expuesta sin declarar', 'Prueba', '{"tipo": "aviso_de_identidad"}'::jsonb,
                    '1 dia', 0, 1, 'ALTA', 'SOLO_ALERTAR', 'GAFI, Recomendacion 12', TRUE, now())
                ON CONFLICT (codigo) DO NOTHING
                """);
        consumidor = new ConsumidorDeVerificacionesPepKafka(new CU03AvisoDePep(
                new Datos(dsl), new DeclaracionPepRepositorio(), new MonitoreoLftRepositorio(), Reloj.delSistema()));
    }

    @Test
    @DisplayName(
            "Dado un usuario que no declaró ser PEP · Cuando la verificación de identidad avisa que lo es · Entonces queda una alerta abierta en la bandeja de Cumplimiento, sin tocar su calificación")
    void levantaLaAlerta() throws Exception {
        UUID persona = contexto().usuarioId();
        assertThat(recibir(UUID.randomUUID(), cuerpo(persona))).isEqualTo(Desenlace.ALERTA_LEVANTADA);
        assertThat(alertas(persona)).isEqualTo("PEP_NO_DECLARADA/ABIERTA/ALTA");
        assertThat(uno(
                        "SELECT count(*)::text FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ?",
                        persona))
                .isEqualTo("0");
    }

    @Test
    @DisplayName("evento duplicado: el mismo aviso dos veces, o dos avisos de la misma persona, dejan una sola alerta")
    void duplicados() throws Exception {
        UUID persona = contexto().usuarioId();
        UUID evento = UUID.randomUUID();
        recibir(evento, cuerpo(persona));
        assertThat(recibir(evento, cuerpo(persona))).isEqualTo(Desenlace.REPETIDO);
        assertThat(recibir(UUID.randomUUID(), cuerpo(persona))).isEqualTo(Desenlace.YA_HABIA_ALERTA);
        assertThat(alertas(persona)).isEqualTo("PEP_NO_DECLARADA/ABIERTA/ALTA");
    }

    @Test
    @DisplayName(
            "rechaza duplicar el trabajo: quien ya declaró ser PEP tiene su diligencia reforzada en curso y no se levanta otra alerta")
    void yaDeclarado() throws Exception {
        ContextoSesion persona = contexto();
        comoServicio(() -> pepCU.ejecutar(
                new EntradaDeclaracion(
                        persona.usuarioId(),
                        true,
                        Optional.of("NACIONAL"),
                        Optional.of("Cargo de prueba"),
                        Optional.of("Institucion de prueba"),
                        List.of()),
                persona));
        assertThat(recibir(UUID.randomUUID(), cuerpo(persona.usuarioId()))).isEqualTo(Desenlace.YA_DECLARADO);
        assertThat(alertas(persona.usuarioId())).isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza dar por confirmado un indicio: la alerta queda como sin confirmar, y si después se confirma se suma la otra; al revés no")
    void sinConfirmar() throws Exception {
        UUID persona = contexto().usuarioId();
        String indicio = cuerpo(persona).replace("\"PEP\"", "\"PEP_SIN_CONFIRMAR\"");
        assertThat(recibir(UUID.randomUUID(), indicio)).isEqualTo(Desenlace.ALERTA_LEVANTADA);
        assertThat(alertas(persona)).isEqualTo("PEP_SIN_CONFIRMAR/ABIERTA/ALTA");
        assertThat(recibir(UUID.randomUUID(), cuerpo(persona))).isEqualTo(Desenlace.ALERTA_LEVANTADA);
        assertThat(alertas(persona)).contains("PEP_NO_DECLARADA/ABIERTA/ALTA");
        UUID otra = contexto().usuarioId();
        recibir(UUID.randomUUID(), cuerpo(otra));
        assertThat(recibir(UUID.randomUUID(), indicio.replace(persona.toString(), otra.toString())))
                .isEqualTo(Desenlace.YA_HABIA_ALERTA);
    }

    @Test
    @DisplayName("rechaza un aviso fuera del contrato sin marcarlo como consumido: ilegible, otro motivo o sin persona")
    void invalidos() throws Exception {
        UUID evento = UUID.randomUUID();
        UUID persona = contexto().usuarioId();
        for (String malo : List.of(
                "no es json",
                cuerpo(persona).replace("PEP", "OTRA_COSA"),
                cuerpo(persona).replace(persona.toString(), "x"))) {
            assertThatThrownBy(() -> recibir(evento, malo)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(alertas(persona)).isEmpty();
        assertThat(recibir(evento, cuerpo(persona))).isEqualTo(Desenlace.ALERTA_LEVANTADA);
    }

    @Test
    @DisplayName("concurrencia: dos avisos distintos de la misma persona a la vez levantan una sola alerta")
    void aLaVez() throws Exception {
        UUID persona = contexto().usuarioId();
        String cuerpo = cuerpo(persona);
        var largada = new java.util.concurrent.CyclicBarrier(2);
        List<Future<Desenlace>> dos = java.util.stream.Stream.of(UUID.randomUUID(), UUID.randomUUID())
                .map(evento -> hilos.submit(() -> {
                    largada.await();
                    return recibir(evento, cuerpo);
                }))
                .toList();
        assertThat(List.of(dos.get(0).get(), dos.get(1).get()))
                .containsExactlyInAnyOrder(Desenlace.ALERTA_LEVANTADA, Desenlace.YA_HABIA_ALERTA);
        assertThat(alertas(persona)).isEqualTo("PEP_NO_DECLARADA/ABIERTA/ALTA");
    }

    private Desenlace recibir(UUID evento, String cuerpo) {
        return comoServicio(() -> consumidor.procesar(evento, UUID.randomUUID(), cuerpo));
    }

    /** El ejemplo del pacto, para esta persona. */
    private static String cuerpo(UUID persona) throws IOException {
        String archivo = "contratos/pactos/kyc-cumplimiento-verificacion-requiere-cumplimiento.json";
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        JsonNode pacto = new ObjectMapper().readTree(p.resolve(archivo).toFile());
        ObjectNode ejemplo = pacto.get("ejemplo").deepCopy();
        return ejemplo.put("usuarioId", persona.toString()).toString();
    }

    private static String alertas(UUID persona) {
        return uno(
                "SELECT coalesce(string_agg(r.codigo || '/' || a.estado || '/' || a.severidad, ','), '') FROM cumplimiento.alerta_monitoreo_lft a JOIN cumplimiento.regla_monitoreo_lft r ON r.id = a.regla_monitoreo_id WHERE a.usuario_id = ?",
                persona);
    }

    private static String uno(String sql, Object valor) {
        return dslFixtura.fetchOne(sql, valor).get(0, String.class);
    }
}
