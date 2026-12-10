package bo.aportaya.grupos;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;

/** Filas minimas para probar el sorteo, con las columnas del modelo. */
final class FixturaDeGrupos {

    /** Un telefono E.164 distinto por usuario: uq_usuario_telefono_e164 no perdona. */
    private static final java.util.concurrent.atomic.AtomicInteger SECUENCIA =
            new java.util.concurrent.atomic.AtomicInteger(10_000_000);

    private static String telefonoUnico() {
        return "+591" + SECUENCIA.incrementAndGet();
    }

    private final DSLContext dsl;

    FixturaDeGrupos(DSLContext dsl) {
        this.dsl = dsl;
    }

    /**
     * Un usuario real en {@code identidad}. La clave foranea de {@code ejecutado_por}
     * cruza esquemas y la verifica el motor: es una de las 325 que el modelo conserva
     * a proposito por estar todo en un solo cluster.
     */
    UUID usuario() {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                     estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Organiza', 'Prueba', ?, DATE '1990-01-01', 'ACTIVO', 'BASICO',
                        'es', 'America/La_Paz', now())
                """,
                id,
                "GRU-" + id.toString().substring(0, 8),
                telefonoUnico());
        return id;
    }

    UUID grupoConformado(int cupos) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO grupos.grupo
                    (id, codigo_publico, nombre, monto_aporte, moneda, periodicidad, dia_cobro,
                     num_periodos, cupos_totales, cupos_ocupados, fecha_inicio, fecha_fin_estimada,
                     estado, tipo_conformacion, modalidad_turnos, visibilidad, es_autogestionado,
                     requiere_kyc_minimo, reputacion_minima, dias_gracia, aplica_recargo_mora,
                     usa_fondo_garantia, porcentaje_fondo_garantia, quorum_decisiones)
                    -- quorum_decisiones es numeric(4,3): una FRACCION, no un porcentaje.
                    -- Poner 60 ahi desborda; el sesenta por ciento es 0.600.
                VALUES (?, ?, 'Grupo de prueba', 500.00, 'BOB', 'MENSUAL', 5, ?, ?, ?,
                        CURRENT_DATE, CURRENT_DATE + 180, 'CONFORMADO', 'MANUAL_POR_INVITACION', 'SORTEO_ALEATORIO',
                        'PRIVADO', true, 'BASICO', 0, 3, true, false, 0.00, 0.600)
                """,
                id,
                "GR-" + id.toString().substring(0, 8),
                cupos,
                cupos,
                cupos);
        return id;
    }

    /**
     * Un grupo que todavia recibe integrantes ({@code ABIERTO_A_INSCRIPCION}). Desde el 2026-10-30 es el UNICO estado en
     * el que se entra por cualquier camino: un CONFORMADO ya inicio y responde AP-CU69-17.
     */
    UUID grupoAbierto(int cupos) {
        UUID id = grupoConformado(cupos);
        dsl.execute("UPDATE grupos.grupo SET estado = 'ABIERTO_A_INSCRIPCION' WHERE id = ?", id);
        return id;
    }

    /**
     * Cupos OCUPADO, cada uno con su participante ACTIVO, como los deja produccion: todo camino que ocupa un cupo
     * (CU69Enlace, CU69FirmarReglamento) fija {@code participante_id}. Un OCUPADO sin titular es un estado que
     * produccion no produce, y {@code grupos.turnos_asignados} lo rechaza al revelar el sorteo. Cada titular firmo
     * el reglamento vigente (AP-CU60-05), como exige CU69FirmarReglamento antes de ocupar: sin titular, esa
     * comprobacion no tenia a quien mirar y pasaba sin probar nada. Devuelve los cupos.
     */
    List<UUID> cuposOcupados(UUID grupoId, int cuantos) {
        UUID reglamento = reglamentoVigente(grupoId);
        List<UUID> creados = new ArrayList<>();
        for (int numero = 1; numero <= cuantos; numero++) {
            UUID id = UUID.randomUUID();
            UUID participante = UUID.randomUUID();
            dsl.execute(
                    """
                    INSERT INTO grupos.participante
                        (id, grupo_id, usuario_id, estado, es_organizador, fecha_ingreso,
                         reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                    VALUES (?, ?, ?, 'ACTIVO', false, now(), 0, 0, 0)
                    """,
                    participante,
                    grupoId,
                    usuario());
            dsl.execute(
                    """
                    INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion, asignado_en)
                    VALUES (?, ?, ?, ?, 'OCUPADO', 1.00, now())
                    """,
                    id,
                    grupoId,
                    (short) numero,
                    participante);
            dsl.execute(
                    """
                    INSERT INTO grupos.aceptacion_reglamento
                        (reglamento_id, participante_id, aceptado_en, hash_firmado, ip_origen)
                    VALUES (?, ?, now(), repeat('b', 64), '127.0.0.1'::inet)
                    """,
                    reglamento,
                    participante);
            creados.add(id);
        }
        return creados;
    }

    /** La version vigente del reglamento del grupo; la crea (version 1) si el grupo todavia no tiene ninguna. */
    UUID reglamentoVigente(UUID grupoId) {
        var vigente = dsl.fetchOptional(
                "SELECT id FROM grupos.reglamento_grupo WHERE grupo_id = ? AND vigente_hasta IS NULL", grupoId);
        if (vigente.isPresent()) {
            return vigente.get().get(0, UUID.class);
        }
        UUID reglamento = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO grupos.reglamento_grupo
                    (id, grupo_id, version, contenido, hash_contenido, clausulas_mora, clausulas_abandono,
                     vigente_desde, redactado_por)
                VALUES (?, ?, 1, 'reglas de prueba', repeat('a', 64), 'mora', 'abandono', now(), ?)
                """,
                reglamento,
                grupoId,
                usuario());
        return reglamento;
    }

    /** Participantes activos, cada uno con su cupo ocupado: de ahi sale el peso del voto. */
    List<UUID> participantesConCupo(UUID grupoId, int cuantos) {
        List<UUID> creados = new ArrayList<>();
        for (int numero = 1; numero <= cuantos; numero++) {
            UUID participante = UUID.randomUUID();
            dsl.execute(
                    """
                    INSERT INTO grupos.participante
                        (id, grupo_id, usuario_id, estado, es_organizador, fecha_ingreso,
                         reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                    VALUES (?, ?, ?, 'ACTIVO', false, now(), 0, 0, 0)
                    """,
                    participante,
                    grupoId,
                    usuario());
            dsl.execute(
                    """
                    INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion, asignado_en)
                    VALUES (gen_random_uuid(), ?, ?, ?, 'OCUPADO', 1.00, now())
                    """,
                    grupoId,
                    (short) numero,
                    participante);
            creados.add(participante);
        }
        return creados;
    }

    /**
     * Un token de invitacion emitido por identidad.
     *
     * <p>`invitacion.token_id` apunta a `identidad.token_verificacion`: la clave
     * foranea cruza esquemas y la verifica el motor. Es de las 325 que el modelo
     * conserva a proposito por estar todo en un solo cluster.
     */
    UUID tokenDeInvitacion() {
        return tokenConProposito("INVITACION_GRUPO");
    }

    UUID tokenDeFirma(UUID titular) {
        UUID token = tokenConProposito("FIRMA_CONTRATO");
        dsl.execute(
                "UPDATE identidad.token_verificacion SET usuario_id=?, estado='CONSUMIDO', consumido_en=now() WHERE id=?",
                titular,
                token);
        return token;
    }

    private UUID tokenConProposito(String proposito) {
        UUID politica = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO identidad.politica_token
                    (id, proposito, ttl_segundos, longitud_codigo, max_intentos_validacion,
                     max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia,
                     canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde)
                VALUES (?, ?, 604800, 8, 3, 3, 60, 10,
                        ARRAY['IN_APP','CORREO'], false, true, now() - (? * interval '1 microsecond'))
                """,
                politica,
                proposito,
                // uq_politica_token_vigente_desde_proposito: dos pruebas concurrentes con el mismo now() chocaban.
                java.util.concurrent.ThreadLocalRandom.current().nextLong(1_000_000_000L));

        UUID token = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO identidad.token_verificacion
                    (id, politica_id, tipo_token, proposito, hash_token, algoritmo_hash,
                     canal_entrega, destino_enmascarado, estado, emitido_en, expira_en,
                     intentos_fallidos, max_intentos, reenvios, ip_origen, agente_usuario,
                     correlation_id, clave_idempotencia, uso_unico)
                VALUES (?, ?, 'ENLACE', ?, encode(sha256(?::bytea), 'hex'), 'SHA256',
                        'IN_APP', '+591*****01', 'EMITIDO', now(), now() + interval '7 days',
                        0, 3, 0, '127.0.0.1'::inet, 'prueba', gen_random_uuid(),
                        gen_random_uuid()::text, true)
                """,
                token,
                politica,
                proposito,
                // El hash es unico: dos tokens con el mismo hash serian el mismo token.
                token.toString());
        return token;
    }

    /** Alguien esperando entrar: participante sin cupo, todavia INVITADO. */
    UUID participanteSuelto(UUID grupoId) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO grupos.participante
                    (id, grupo_id, usuario_id, estado, es_organizador, fecha_ingreso,
                     reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                VALUES (?, ?, ?, 'INVITADO', false, now(), 0, 0, 0)
                """,
                id,
                grupoId,
                usuario());
        return id;
    }

    /** Turnos PROGRAMADOS, uno por periodo, en el orden en que llegan los cupos. */
    List<UUID> turnos(UUID grupoId, List<UUID> periodos, List<UUID> cupos) {
        List<UUID> creados = new ArrayList<>();
        for (int i = 0; i < periodos.size(); i++) {
            UUID id = UUID.randomUUID();
            dsl.execute(
                    """
                    INSERT INTO grupos.turno
                        (id, grupo_id, periodo_id, cupo_id, orden_asignado, estado,
                         criterio_asignacion, monto_estimado_cobro)
                    VALUES (?, ?, ?, ?, ?, 'PROGRAMADO', 'REPUTACION', 500.00)
                    """,
                    id,
                    grupoId,
                    periodos.get(i),
                    cupos.get(i),
                    (short) (i + 1));
            creados.add(id);
        }
        return creados;
    }

    /** Un periodo por turno: cada periodo tiene un solo beneficiario. */
    List<UUID> periodos(UUID grupoId, int cuantos, BigDecimal objetivo) {
        List<UUID> creados = new ArrayList<>();
        for (int numero = 1; numero <= cuantos; numero++) {
            creados.add(periodo(grupoId, numero, objetivo));
        }
        return creados;
    }

    UUID periodo(UUID grupoId, int numero, BigDecimal objetivo) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO grupos.periodo
                    (id, grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia,
                     fecha_entrega_prevista, estado, monto_objetivo, monto_recaudado, cupos_morosos)
                VALUES (?, ?, ?, CURRENT_DATE + (? * 30), CURRENT_DATE + (? * 30) + 5,
                        CURRENT_DATE + (? * 30) + 8, CURRENT_DATE + (? * 30) + 10,
                        'ABIERTO', ?, 0.00, 0)
                """,
                id,
                grupoId,
                (short) numero,
                numero,
                numero,
                numero,
                numero,
                objetivo);
        return id;
    }
}
