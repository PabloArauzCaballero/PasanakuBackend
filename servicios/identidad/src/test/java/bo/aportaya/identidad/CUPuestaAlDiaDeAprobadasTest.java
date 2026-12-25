package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.PuestaAlDiaDeAprobadas;
import bo.aportaya.identidad.aplicacion.PuestaAlDiaDeAprobadas.Resumen;
import bo.aportaya.identidad.aplicacion.PuestaAlDiaPorArranque;
import bo.aportaya.identidad.dominio.puertos.AprobadasEnKyc;
import bo.aportaya.identidad.infraestructura.CuentasPorActivarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * La puesta al dia de las cuentas que quedaron en revision con la identidad aprobada, contra PostgreSQL real y con el rol
 * real del servicio ({@code svc_identidad}). kyc es un doble en memoria (su contrato lo fija
 * {@code AprobadasVigentesPactoContratoTest}). Datos sinteticos.
 */
class CUPuestaAlDiaDeAprobadasTest {

    private static DSLContext dueno;
    private static FixturaDeIdentidad fixtura;
    private static Datos datos;
    private static TransactionTemplate transaccion;
    private static UUID revisor;
    private static UUID politica;

    private final Map<UUID, AprobadasEnKyc.Aprobada> enKyc = new HashMap<>();
    private final List<Integer> pedidos = new ArrayList<>();
    private boolean kycCaido;

    @BeforeAll
    static void armar() {
        dueno = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        fixtura = new FixturaDeIdentidad(dueno);
        var fuente = ComoElServicio.conRol("svc_identidad");
        datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        dueno.execute(
                """
                INSERT INTO identidad.rol (codigo, nombre, ambito, es_sistema)
                VALUES ('PARTICIPANTE', 'Participante de grupo', 'GRUPO', TRUE)
                ON CONFLICT (codigo) DO NOTHING
                """);
        revisor = cuenta("ACTIVO");
        politica = UUID.randomUUID();
        dueno.execute(
                """
                INSERT INTO identidad.politica_medida_cuenta
                    (id, version, plazo_descargo_dias_habiles, plazo_apelacion_dias_habiles, prescribe_en_meses,
                     duracion_maxima_suspension_dias, fuente, vigente_desde)
                VALUES (?, 'puesta-al-dia', 5, 5, 6, 30, 'sintetica', now())
                """,
                politica);
    }

    /** Cada prueba mide solo sus cuentas: las que otra clase dejo en revision en la misma base se apartan. */
    @BeforeEach
    void sinOtrasEnRevision() {
        dueno.execute(
                "UPDATE identidad.usuario SET estado = 'BAJA_VOLUNTARIA' WHERE estado = 'PENDIENTE_VERIFICACION'");
    }

    private static UUID cuenta(String estado) {
        UUID id = fixtura.usuario(TelefonosDePrueba.unico());
        dueno.execute("UPDATE identidad.usuario SET estado = ?, nivel_kyc = 'NINGUNO' WHERE id = ?", estado, id);
        return id;
    }

    private UUID aprobadaEnKyc(String estado) {
        UUID id = cuenta(estado);
        enKyc.put(id, new AprobadasEnKyc.Aprobada(id, UUID.randomUUID(), "INTERMEDIO", revisor));
        return id;
    }

    private static void medida(UUID usuario, String estado) {
        dueno.execute(
                """
                INSERT INTO identidad.expediente_medida_cuenta
                    (usuario_id, politica_medida_cuenta_id, causal, medida, motivo, estado, estado_cuenta_previo,
                     propuesta_por, propuesta_en, prescribe_en, clave_idempotencia)
                VALUES (?, ?, 'CUENTA_COMPROMETIDA', 'SUSPENSION_TEMPORAL', 'Motivo sintetico de la prueba', ?,
                        'PENDIENTE_VERIFICACION', ?, now(), now() + interval '6 months', ?)
                """,
                usuario,
                politica,
                estado,
                revisor,
                UUID.randomUUID().toString());
    }

    private PuestaAlDiaDeAprobadas puestaAlDia() {
        return new PuestaAlDiaDeAprobadas(
                datos, transaccion, new CuentasPorActivarRepositorio(), this::kyc, Reloj.delSistema());
    }

    private List<AprobadasEnKyc.Aprobada> kyc(Collection<UUID> ids) {
        if (kycCaido) {
            throw new IllegalStateException("kyc no responde");
        }
        pedidos.add(ids.size());
        return ids.stream().filter(enKyc::containsKey).map(enKyc::get).toList();
    }

    private static String cuentaDe(UUID usuario) {
        return dueno.fetchValue("SELECT estado || '/' || nivel_kyc FROM identidad.usuario WHERE id = ?", usuario)
                .toString();
    }

    private static int participantes(UUID usuario) {
        return dueno.fetchCount(
                DSL.table("identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id"),
                DSL.condition("a.usuario_id = ? AND r.codigo = 'PARTICIPANTE'", usuario));
    }

    private static int rastros(UUID usuario) {
        return dueno.fetchCount(
                DSL.table("comun.bitacora_evento"),
                DSL.condition("entidad = 'usuario' AND entidad_id = ? AND accion = 'CAMBIO_ESTADO'", usuario));
    }

    @Test
    @DisplayName("solo contar: dice cuantas hay y cuantas confirma kyc, y no cambia nada")
    void soloContar() {
        UUID aprobada = aprobadaEnKyc("PENDIENTE_VERIFICACION");
        cuenta("PENDIENTE_VERIFICACION");

        assertThat(puestaAlDia().ejecutar(false)).isEqualTo(new Resumen(2, 1, 0));

        assertThat(cuentaDe(aprobada)).isEqualTo("PENDIENTE_VERIFICACION/NINGUNO");
        assertThat(participantes(aprobada)).isZero();
        assertThat(rastros(aprobada)).isZero();
    }

    @Test
    @DisplayName("aplicar: activa solo la que kyc confirma, con rol, nivel y rastro; la segunda corrida no hace nada")
    void aplicarYRepetir() {
        UUID aprobada = aprobadaEnKyc("PENDIENTE_VERIFICACION");
        UUID sinAprobar = cuenta("PENDIENTE_VERIFICACION");

        assertThat(puestaAlDia().ejecutar(true)).isEqualTo(new Resumen(2, 1, 1));
        assertThat(puestaAlDia().ejecutar(true)).isEqualTo(new Resumen(1, 0, 0));

        assertThat(cuentaDe(aprobada)).isEqualTo("ACTIVO/INTERMEDIO");
        assertThat(participantes(aprobada)).isEqualTo(1);
        assertThat(rastros(aprobada)).isEqualTo(1);
        assertThat(cuentaDe(sinAprobar)).isEqualTo("PENDIENTE_VERIFICACION/NINGUNO");
        assertThat(participantes(sinAprobar)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza: suspendida, bloqueada, de baja, incompleta o con una medida en curso no se toca aunque kyc la apruebe")
    void noTocaLasDemas() {
        Map<UUID, String> intactas = new HashMap<>();
        for (String estado : List.of(
                "SUSPENDIDO",
                "BLOQUEADO_SEGURIDAD",
                "BAJA_VOLUNTARIA",
                "BAJA_LABORAL",
                "ELIMINADO",
                "INCOMPLETO_KYC")) {
            intactas.put(aprobadaEnKyc(estado), estado);
        }
        UUID conMedida = aprobadaEnKyc("PENDIENTE_VERIFICACION");
        medida(conMedida, "PROPUESTA");
        intactas.put(conMedida, "PENDIENTE_VERIFICACION");
        UUID medidaTerminada = aprobadaEnKyc("PENDIENTE_VERIFICACION");
        medida(medidaTerminada, "DESESTIMADA");

        assertThat(puestaAlDia().ejecutar(true)).isEqualTo(new Resumen(1, 1, 1));

        intactas.forEach((id, estado) -> {
            assertThat(cuentaDe(id)).as(estado).isEqualTo(estado + "/NINGUNO");
            assertThat(participantes(id)).as(estado).isZero();
        });
        assertThat(cuentaDe(medidaTerminada)).isEqualTo("ACTIVO/INTERMEDIO");
    }

    @Test
    @DisplayName("rechaza: si la suspenden entre la consulta a kyc y la escritura, no se activa")
    void suspendidaEnElMedio() {
        UUID aprobada = aprobadaEnKyc("PENDIENTE_VERIFICACION");
        AprobadasEnKyc conSuspension = ids -> {
            dueno.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", aprobada);
            return kyc(ids);
        };

        var resumen = new PuestaAlDiaDeAprobadas(
                        datos, transaccion, new CuentasPorActivarRepositorio(), conSuspension, Reloj.delSistema())
                .ejecutar(true);

        assertThat(resumen).isEqualTo(new Resumen(1, 1, 0));
        assertThat(cuentaDe(aprobada)).isEqualTo("SUSPENDIDO/NINGUNO");
        assertThat(participantes(aprobada)).isZero();
        assertThat(rastros(aprobada)).isZero();
    }

    @Test
    @DisplayName("limite: con mas de una pagina las recorre todas, sin pasar de 100 por consulta")
    void masDeUnaPagina() {
        for (int n = 0; n < 101; n++) {
            aprobadaEnKyc("PENDIENTE_VERIFICACION");
        }

        assertThat(puestaAlDia().ejecutar(true)).isEqualTo(new Resumen(101, 101, 101));
        assertThat(pedidos).containsExactly(100, 1);
    }

    @Test
    @DisplayName(
            "rechaza: kyc caido corta sin activar a nadie, y una fila que no se pidio o con un nivel raro se ignora")
    void kycCaidoORaro() {
        UUID pedida = aprobadaEnKyc("PENDIENTE_VERIFICACION");
        UUID noPedida = cuenta("SUSPENDIDO");
        kycCaido = true;
        assertThatThrownBy(() -> puestaAlDia().ejecutar(true)).isInstanceOf(IllegalStateException.class);
        assertThat(cuentaDe(pedida)).isEqualTo("PENDIENTE_VERIFICACION/NINGUNO");

        AprobadasEnKyc raro = ids -> List.of(
                new AprobadasEnKyc.Aprobada(noPedida, UUID.randomUUID(), "INTERMEDIO", revisor),
                new AprobadasEnKyc.Aprobada(pedida, UUID.randomUUID(), "OTRO", revisor));
        var resumen = new PuestaAlDiaDeAprobadas(
                        datos, transaccion, new CuentasPorActivarRepositorio(), raro, Reloj.delSistema())
                .ejecutar(true);

        assertThat(resumen).isEqualTo(new Resumen(1, 0, 0));
        assertThat(cuentaDe(pedida)).isEqualTo("PENDIENTE_VERIFICACION/NINGUNO");
    }

    @Test
    @DisplayName("al arrancar: CONTAR no escribe y APLICAR activa")
    void alArrancar() {
        UUID aprobada = aprobadaEnKyc("PENDIENTE_VERIFICACION");

        new PuestaAlDiaPorArranque(puestaAlDia(), PuestaAlDiaPorArranque.Modo.CONTAR, false, null).run(null);
        assertThat(cuentaDe(aprobada)).isEqualTo("PENDIENTE_VERIFICACION/NINGUNO");

        new PuestaAlDiaPorArranque(puestaAlDia(), PuestaAlDiaPorArranque.Modo.APLICAR, false, null).run(null);
        assertThat(cuentaDe(aprobada)).isEqualTo("ACTIVO/INTERMEDIO");
    }
}
