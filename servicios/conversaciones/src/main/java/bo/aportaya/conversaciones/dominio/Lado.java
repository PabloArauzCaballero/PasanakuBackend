package bo.aportaya.conversaciones.dominio;

/**
 * De que lado de la conversacion esta una persona (ADR-070). Del lado {@code SOCIO} no conversa una persona:
 * conversa el socio, y lo atienden sus miembros ADMIN o ATENCION.
 */
public enum Lado {
    CLIENTE,
    SOCIO;

    public Lado otro() {
        return this == CLIENTE ? SOCIO : CLIENTE;
    }
}
