/** Lo que decide una segunda persona: cambiar al administrador (CU-68), activar un proveedor (CU-99) y correr a mano (CU-123). */
export const ERRORES_DE_DOS_PERSONAS: Readonly<Record<string, string>> = {
  'AP-CU68-12': 'Esa persona ya es la administradora del grupo: no hay nada que sustituir.',
  'AP-CU68-13': 'Quien decide la sustitución no puede ser quien queda como administrador. Lo tiene que resolver otra persona.',
  'AP-CU68-18': 'Lo pediste vos: lo decide otra persona.',
  'AP-CU68-19': 'Ese pedido ya se resolvió, o el grupo ya tiene otro administrador. Actualizá la lista.',
  'AP-CU99-08': 'Lo diste de alta vos: lo decide otra persona.',
  'AP-CU99-09': 'Ese proveedor ya no espera una decisión. Actualizá la lista.',
  'AP-CU123-05': 'Lo pediste vos: lo decide otra persona.',
  'AP-CU123-06': 'Ese trabajo ya no espera una decisión. Actualizá la lista.',
  // CU-28 · volver a enviar una entrega que el banco rechazó (R-DES-11).
  'AP-CU28-30': 'Volver a enviar está apagado en este ambiente. No se guardó nada.',
  'AP-CU28-31': 'Falta la constancia del banco de alguna orden, o su referencia o fecha no sirven. No se guardó nada.',
  'AP-CU28-32': 'Esta orden ya no se puede volver a enviar. Cerrá y volvé a abrir para ver por qué.',
  'AP-CU28-33': 'Lo pediste vos: lo tiene que aprobar otra persona.',
  'AP-CU28-34': 'El pedido o la cuenta cambiaron mientras lo mirabas. Cerrá, volvé a abrirlo y revisalos.',
}
