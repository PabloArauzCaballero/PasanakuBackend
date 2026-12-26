package bo.aportaya.notificaciones.infraestructura;

import static bo.aportaya.notificaciones.generado.Tables.AVISO_INTERNO;

import bo.aportaya.notificaciones.generado.tables.records.AvisoInternoRecord;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Persistencia de {@code notificaciones.aviso_interno}.
 *
 * <p>Avisos dirigidos a un operador o a todos los que traen un codigo en su token: el de un rol o el de un permiso
 * ({@code rol_destinatario} guarda cualquiera de los dos; el catalogo no repite un codigo entre ambos). Un aviso compartido
 * es una sola fila: el primero que lo marca lo da por leido para todos, y queda en {@code leido_por}.
 */
@Component
public class AvisoInternoRepositorio {

    private Condition condicionDestinatario(UUID usuarioId, Collection<String> roles) {
        Condition condUsuario = (usuarioId != null) ? AVISO_INTERNO.USUARIO_ID.eq(usuarioId) : DSL.falseCondition();
        Condition condRoles =
                (roles != null && !roles.isEmpty()) ? AVISO_INTERNO.ROL_DESTINATARIO.in(roles) : DSL.falseCondition();
        return condUsuario.or(condRoles);
    }

    public List<AvisoInternoRecord> listarPara(
            DSLContext dsl, UUID usuarioId, Collection<String> roles, boolean soloNoLeidos, int limite) {
        Condition filtro = condicionDestinatario(usuarioId, roles);
        if (soloNoLeidos) {
            filtro = filtro.and(AVISO_INTERNO.LEIDO_EN.isNull());
        }
        return dsl.selectFrom(AVISO_INTERNO)
                .where(filtro)
                .orderBy(AVISO_INTERNO.CREADO_EN.desc())
                .limit(limite)
                .fetch();
    }

    public int contarNoLeidos(DSLContext dsl, UUID usuarioId, Collection<String> roles) {
        Condition filtro = condicionDestinatario(usuarioId, roles).and(AVISO_INTERNO.LEIDO_EN.isNull());
        return dsl.fetchCount(dsl.selectFrom(AVISO_INTERNO).where(filtro));
    }

    public Optional<AvisoInternoRecord> buscarPorId(DSLContext dsl, UUID id) {
        return Optional.ofNullable(
                dsl.selectFrom(AVISO_INTERNO).where(AVISO_INTERNO.ID.eq(id)).fetchOne());
    }

    /**
     * Marca leido un aviso SOLO si es de quien llama (por usuario o por uno de sus roles). F1.L5.M26: antes se buscaba
     * por id sin mirar el destinatario y un operador marcaba —y leia— el aviso de otro (BOLA). La condicion va en la
     * escritura y en la lectura: un aviso ajeno es indistinguible de uno que no existe (404).
     */
    public Optional<AvisoInternoRecord> marcarLeido(
            DSLContext dsl, UUID id, UUID usuarioId, Collection<String> roles, OffsetDateTime ahora) {
        Condition suyo = AVISO_INTERNO.ID.eq(id).and(condicionDestinatario(usuarioId, roles));
        dsl.update(AVISO_INTERNO)
                .set(AVISO_INTERNO.LEIDO_EN, ahora)
                .set(AVISO_INTERNO.LEIDO_POR, usuarioId)
                .where(suyo)
                .and(AVISO_INTERNO.LEIDO_EN.isNull())
                .execute();
        return Optional.ofNullable(dsl.selectFrom(AVISO_INTERNO).where(suyo).fetchOne());
    }

    public int marcarTodosLeidos(DSLContext dsl, UUID usuarioId, Collection<String> roles, OffsetDateTime ahora) {
        Condition filtro = condicionDestinatario(usuarioId, roles).and(AVISO_INTERNO.LEIDO_EN.isNull());
        return dsl.update(AVISO_INTERNO)
                .set(AVISO_INTERNO.LEIDO_EN, ahora)
                .set(AVISO_INTERNO.LEIDO_POR, usuarioId)
                .where(filtro)
                .execute();
    }

    public AvisoInternoRecord crear(
            DSLContext dsl,
            UUID usuarioId,
            String rolDestinatario,
            String titulo,
            String mensaje,
            String tipo,
            String enlace,
            OffsetDateTime ahora) {
        AvisoInternoRecord record = dsl.newRecord(AVISO_INTERNO);
        record.setId(UUID.randomUUID());
        record.setUsuarioId(usuarioId);
        record.setRolDestinatario(rolDestinatario);
        record.setTitulo(titulo);
        record.setMensaje(mensaje);
        record.setTipo(tipo);
        record.setEnlace(enlace);
        record.setCreadoEn(ahora != null ? ahora : OffsetDateTime.now());
        record.store();
        return record;
    }

    /**
     * Crea el aviso UNA sola vez por {@code clave} (regla 91.1.4). Lo decide el indice unico parcial
     * {@code uq_aviso_interno_clave}, no un SELECT previo: entre el SELECT y el INSERT entra el duplicado.
     * Con la clave ya usada devuelve el aviso original y no escribe nada.
     */
    public AvisoInternoRecord crearUnaVez(
            DSLContext dsl,
            String clave,
            UUID usuarioId,
            String rolDestinatario,
            String titulo,
            String mensaje,
            String tipo,
            String enlace,
            OffsetDateTime ahora) {
        AvisoInternoRecord record = dsl.newRecord(AVISO_INTERNO);
        record.setId(UUID.randomUUID());
        record.setUsuarioId(usuarioId);
        record.setRolDestinatario(rolDestinatario);
        record.setTitulo(titulo);
        record.setMensaje(mensaje);
        record.setTipo(tipo);
        record.setEnlace(enlace);
        record.setCreadoEn(ahora != null ? ahora : OffsetDateTime.now());
        record.setClaveIdempotencia(clave);
        int filas = dsl.insertInto(AVISO_INTERNO)
                .set(record)
                .onConflict(AVISO_INTERNO.CLAVE_IDEMPOTENCIA)
                .where(AVISO_INTERNO.CLAVE_IDEMPOTENCIA.isNotNull())
                .doNothing()
                .execute();
        if (filas == 1) {
            return record;
        }
        return dsl.selectFrom(AVISO_INTERNO)
                .where(AVISO_INTERNO.CLAVE_IDEMPOTENCIA.eq(clave))
                .fetchOne();
    }

    public boolean existe(DSLContext dsl, String clave) {
        return dsl.fetchExists(AVISO_INTERNO, AVISO_INTERNO.CLAVE_IDEMPOTENCIA.eq(clave));
    }
}
