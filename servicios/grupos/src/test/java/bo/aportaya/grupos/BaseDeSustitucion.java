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
import org.junit.jupiter.api.BeforeEach;

/** R-GRP-23 · un grupo con administrador, quien pide cambiarlo y otra persona. Todo corre como {@code svc_grupos}. */
abstract class BaseDeSustitucion extends BaseDeCU68 {

    protected final Datos datos = new Datos(dsl);
    protected PedirSustitucion pedidos;
    protected SustituirAdministrador sustitucion;
    protected UUID grupo;
    protected UUID saliente;
    protected UUID entrante;
    protected UUID entranteUsuario;
    protected UUID tercero;
    protected ContextoSesion quien;
    protected ContextoSesion otra;

    @BeforeEach
    void preparar() {
        var solicitudes = new SolicitudDeSustitucionRepositorio();
        pedidos = new PedirSustitucion(
                datos, new SustitucionRepositorio(), solicitudes, Reloj.delSistema(), java.time.Duration.ofDays(7));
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

    protected static UUID usuarioDe(UUID participante) {
        return dslFixtura
                .fetchOne("SELECT usuario_id FROM grupos.participante WHERE id=?", participante)
                .get(0, UUID.class);
    }

    protected static ContextoSesion delPersonal(UUID id) {
        return ContextoSesion.de(id, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    protected PedidoDeSustitucion pedir(UUID clave, UUID nuevo, ContextoSesion ctx) {
        return transaccion.execute(tx -> pedidos.dejar(new Entrada(grupo, nuevo, clave, "No responde al grupo"), ctx));
    }

    protected PedidoDeSustitucion pedido() {
        return pedir(UUID.randomUUID(), entranteUsuario, quien);
    }

    protected SustitucionDeAdministrador aprobar(UUID pedido, ContextoSesion ctx) {
        return transaccion.execute(tx -> sustitucion.aprobar(grupo, pedido, ctx));
    }

    protected void rechazaCon(String codigo, Runnable intento) {
        assertThatThrownBy(intento::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    protected UUID administrador() {
        return dslFixtura
                .fetchOne("SELECT id FROM grupos.participante WHERE grupo_id=? AND es_organizador", grupo)
                .get(0, UUID.class);
    }

    protected int sustituciones() {
        return contar("SELECT count(*)::int FROM grupos.sustitucion_administrador WHERE grupo_id=?", grupo);
    }

    /** Los de este grupo: la lista es de todos, y otras pruebas dejan los suyos. */
    protected List<UUID> pendientes() {
        return transaccion.execute(tx -> pedidos.pendientes(null, null, 1000, otra)).stream()
                .map(p -> p.pedido())
                .filter(p -> p.grupoId().equals(grupo))
                .map(PedidoDeSustitucion::id)
                .toList();
    }

    /** El grupo cambia de administrador y despues vuelve el de antes, cada vez con su pedido. */
    protected void idaYVuelta() {
        aprobar(pedir(UUID.randomUUID(), usuarioDe(tercero), quien).id(), otra);
        aprobar(pedir(UUID.randomUUID(), usuarioDe(saliente), quien).id(), otra);
    }

    protected void insertarDirecto(UUID clave, UUID entra, UUID actor) {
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
}
