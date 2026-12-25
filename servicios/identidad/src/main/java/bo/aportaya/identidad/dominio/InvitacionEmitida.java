package bo.aportaya.identidad.dominio;

import java.time.OffsetDateTime;

/** CU-197 · La ultima invitacion de un operador, tal como quedo escrita: sin el token, que no se guarda. */
public record InvitacionEmitida(
        String estado,
        String destinoEnmascarado,
        OffsetDateTime emitidaEn,
        OffsetDateTime enviadaEn,
        OffsetDateTime venceEn) {}
