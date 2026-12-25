package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.PedirSustitucion;
import bo.aportaya.grupos.aplicacion.SustituirAdministrador;
import bo.aportaya.grupos.aplicacion.SustituirAdministrador.Entrada;
import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import bo.aportaya.grupos.dominio.SustitucionDeAdministrador;
import bo.aportaya.grupos.infraestructura.SolicitudDeSustitucionRepositorio;
import bo.aportaya.grupos.infraestructura.SustitucionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-68 · R-GRP-23: al administrador de un grupo lo cambian dos personas. Todo corre como {@code svc_grupos}. */
class CU68SustitucionDosPersonasTest extends BaseDeCU68 {

    private final Datos datos = new Datos(dsl);
    private PedirSustitucion pedidos;
    private SustituirAdministrador sustitucion;
    private UUID grupo;
    private UUID saliente;
    private UUID entrante;
    private UUID entranteUsuario;
    private UUID tercero;
    private ContextoSesion quien;
    private ContextoSesion otra;

    @BeforeEach
    void preparar() {
        var solicitudes = new SolicitudDeSustitucionRepositorio();
        pedidos = new PedirSustitucion(datos, new SustitucionRepositorio(), solicitudes, Reloj.delSistema());
        sustitucion = new SustituirAdministrador(
                datos, new SustitucionRepositorio(), solicitudes, new Outbox("grupos"), Reloj.delSistema());
        grupo = grupoSinCuposLibres();
        var ids = dslFixtura
                .fetch("SELECT id FROM grupos.participante WHERE grupo_id=? ORDER BY id", grupo)
                .getValues("id", UUID.class);
        saliente = ids.get(0);
        entrante = ids.get(1);
        tercero = ids.get(2);
        entranteUsuario = usuarioDe(entrante);
        dslFixtura.execute("UPDATE grupos.participante SET es_organizador=true WHERE id=?", saliente);
        quien = delPersonal(fixtura.usuario());
        otra = delPersonal(fixtura.usuario());
    }

    private static UUID usuarioDe(UUID participante) {
        return dslFixtura
                .fetchOne("SELECT usuario_id FROM grupos.participante WHERE id=?", participante)
                .get(0, UUID.class);
    }

    private static ContextoSesion delPersonal(UUID id) {
        return ContextoSesion.de(id, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private PedidoDeSustitucion pedir(UUID clave, UUID nuevo, ContextoSesion ctx) {
        return transaccion.execute(tx -> pedidos.dejar(new Entrada(grupo, nuevo, clave, "No responde al grupo"), ctx));
    }

    private PedidoDeSustitucion pedido() {
        return pedir(UUID.randomUUID(), entranteUsuario, quien);
    }

    private SustitucionDeAdministrador aprobar(UUID pedido, ContextoSesion ctx) {
        return transaccion.execute(tx -> sustitucion.aprobar(grupo, pedido, ctx));
    }

    private void rechazaCon(String codigo, Runnable intento) {
        assertThatThrownBy(intento::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    private UUID administrador() {
        return dslFixtura
                .fetchOne("SELECT id FROM grupos.participante WHERE grupo_id=? AND es_organizador", grupo)
                .get(0, UUID.class);
    }

    private int sustituciones() {
        return contar("SELECT count(*)::int FROM grupos.sustitucion_administrador WHERE grupo_id=?", grupo);
    }

    @Test
    @DisplayName(
            "Dado un pedido de cambiar al administrador · Cuando lo quiere aprobar quien lo pidió · Entonces AP-CU68-18 y el grupo sigue con el mismo administrador")
    void laMismaPersonaNo() {
        var pedido = pedido();

        rechazaCon("AP-CU68-18", () -> aprobar(pedido.id(), quien));

        assertThat(administrador()).isEqualTo(saliente);
        assertThat(sustituciones()).isZero();
    }

    @Test
    @DisplayName(
            "Dado un pedido de cambiar al administrador · Cuando lo aprueba otra persona · Entonces cambia una sola vez y queda escrito quién lo pidió y quién lo aprobó")
    void otraPersonaSi() {
        var pedido = pedido();
        assertThat(administrador()).isEqualTo(saliente);

        var hecha = aprobar(pedido.id(), otra);
        var repetida = aprobar(pedido.id(), otra);

        assertThat(repetida).isEqualTo(hecha);
        assertThat(administrador()).isEqualTo(entrante);
        assertThat(sustituciones()).isEqualTo(1);
        assertThat(hecha.actorId()).isEqualTo(otra.usuarioId());
        assertThat(pedido.solicitadaPor()).isEqualTo(quien.usuarioId());
    }

    @Test
    @DisplayName(
            "Dado un pedido cuyo administrador saliente ya no administra · Cuando otra persona lo quiere aprobar · Entonces AP-CU68-19 y no cambia nada")
    void pedidoViejo() {
        var viejo = pedido();
        var nuevo = pedir(UUID.randomUUID(), usuarioDe(tercero), quien);
        aprobar(nuevo.id(), otra);

        rechazaCon("AP-CU68-19", () -> aprobar(viejo.id(), otra));

        assertThat(administrador()).isEqualTo(tercero);
        assertThat(sustituciones()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza aprobar uno que no existe, el de otro grupo o el que ya aprobó otra persona (AP-CU68-19)")
    void noPendiente() {
        var pedido = pedido();
        rechazaCon("AP-CU68-19", () -> aprobar(UUID.randomUUID(), otra));
        rechazaCon(
                "AP-CU68-19",
                () -> transaccion.execute(tx -> sustitucion.aprobar(UUID.randomUUID(), pedido.id(), otra)));

        aprobar(pedido.id(), otra);
        rechazaCon("AP-CU68-19", () -> aprobar(pedido.id(), delPersonal(fixtura.usuario())));
    }

    @Test
    @DisplayName("rechaza que lo apruebe quien quedaría administrando (AP-CU68-13)")
    void elEntranteNoAprueba() {
        var pedido = pedido();

        rechazaCon("AP-CU68-13", () -> aprobar(pedido.id(), delPersonal(entranteUsuario)));

        assertThat(administrador()).isEqualTo(saliente);
    }

    @Test
    @DisplayName("rechaza pedir, ver y aprobar a quien no es del equipo (AP-CU68-08)")
    void soloElEquipo() {
        var pedido = pedido();
        var deAfuera = ContextoSesion.de(
                usuarioDe(saliente), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));

        rechazaCon("AP-CU68-08", () -> pedir(UUID.randomUUID(), entranteUsuario, deAfuera));
        rechazaCon("AP-CU68-08", () -> transaccion.execute(tx -> pedidos.pendientes(grupo, deAfuera)));
        rechazaCon("AP-CU68-08", () -> aprobar(pedido.id(), deAfuera));
    }

    @Test
    @DisplayName(
            "reintento: pedir con la misma clave devuelve el mismo pedido; otra persona u otro entrante, AP-CU68-09")
    void mismaClave() {
        UUID clave = UUID.randomUUID();
        var primero = pedir(clave, entranteUsuario, quien);

        assertThat(pedir(clave, entranteUsuario, quien)).isEqualTo(primero);
        rechazaCon("AP-CU68-09", () -> pedir(clave, entranteUsuario, otra));
        rechazaCon("AP-CU68-09", () -> pedir(clave, usuarioDe(tercero), quien));
    }

    @Test
    void laListaDejaDeMostrarLoAplicadoYLoQueYaNoSirve() {
        var uno = pedido();
        var dos = pedir(UUID.randomUUID(), usuarioDe(tercero), quien);
        assertThat(pendientes()).containsExactlyInAnyOrder(uno.id(), dos.id());

        aprobar(uno.id(), otra);

        assertThat(pendientes()).isEmpty();
    }

    private List<UUID> pendientes() {
        return transaccion.execute(tx -> pedidos.pendientes(grupo, otra)).stream()
                .map(PedidoDeSustitucion::id)
                .toList();
    }

    @Test
    @DisplayName("concurrencia: cuatro aprobaciones a la vez cambian al administrador una sola vez")
    void aLaVez() throws Exception {
        var pedido = pedido();
        Callable<UUID> intento = () -> aprobar(pedido.id(), otra).id();
        try (var hilos = Executors.newFixedThreadPool(4)) {
            var ids = new java.util.HashSet<UUID>();
            for (var f : hilos.invokeAll(List.of(intento, intento, intento, intento))) {
                ids.add(f.get());
            }
            assertThat(ids).hasSize(1);
        }
        assertThat(sustituciones()).isEqualTo(1);
    }

    /** En orden: sin pedido, por quien lo pidió, por quien queda, y para otra persona que la pedida. */
    @ParameterizedTest
    @ValueSource(strings = {"SIN_PEDIDO", "MISMA_PERSONA", "ENTRANTE", "OTRO_ENTRANTE"})
    @DisplayName("rechaza por R-GRP-23 tambien directo en la base, con el rol del servicio")
    void laBaseTampoco(String caso) {
        var pedido = pedido();
        UUID clave = caso.equals("SIN_PEDIDO") ? UUID.randomUUID() : pedido.id();
        UUID entra = caso.equals("OTRO_ENTRANTE") ? tercero : entrante;
        UUID actor =
                switch (caso) {
                    case "MISMA_PERSONA" -> quien.usuarioId();
                    case "ENTRANTE" -> entranteUsuario;
                    default -> otra.usuarioId();
                };

        assertThatThrownBy(() -> insertarDirecto(clave, entra, actor)).hasStackTraceContaining("R-GRP-23");
        assertThat(sustituciones()).isZero();
    }

    /** El control de la prueba de arriba: la misma insercion, con lo que se pidio y otra persona, si entra. */
    @Test
    void laMismaInsercionConDosPersonasEntra() {
        insertarDirecto(pedido().id(), entrante, otra.usuarioId());
        assertThat(sustituciones()).isEqualTo(1);
    }

    private void insertarDirecto(UUID clave, UUID entra, UUID actor) {
        transaccion.execute(tx -> datos.conContexto(otra, d -> {
            d.execute(
                    """
                    INSERT INTO grupos.sustitucion_administrador
                        (id, grupo_id, saliente_participante_id, entrante_participante_id, clave_idempotencia, motivo,
                         actor_id, obligaciones_conservadas, ocurrida_en, correlacion_id)
                    VALUES (gen_random_uuid(), ?, ?, ?, ?, 'directo', ?, '', now(), gen_random_uuid())
                    """,
                    grupo,
                    saliente,
                    entra,
                    clave,
                    actor);
            return null;
        }));
    }

    @Test
    @DisplayName("rechaza por R-GRP-23: lo pedido no se modifica ni se borra")
    void loPedidoNoSeToca() {
        pedido();
        assertThat(rechazaLaBase("UPDATE grupos.solicitud_sustitucion SET motivo='otro'"))
                .isNotEmpty();
        assertThat(rechazaLaBase("DELETE FROM grupos.solicitud_sustitucion")).isNotEmpty();
    }
}
