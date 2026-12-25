import { signal, type WritableSignal } from '@angular/core'
import { PERMISOS_DE } from '../../../../pruebas/doble/permisos'
import { TestBed } from '@angular/core/testing'
import { FABRICA_DE_SOCKET } from '@aportaya/chat-socios/dominio/puertos'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar } from '../../../../pruebas/entorno'
import { SOCIO_A, SOCIO_B } from '../../../../pruebas/doble/comunes'
import { SocioActivo } from '../../nucleo/socio-activo'
import { permite } from '../../nucleo/roles'
import { VistaDeChats } from './vista-de-chats'

const enmudecido = () => ({ send: () => undefined, close: () => undefined, onopen: null, onmessage: null, onclose: null })

describe('Chats con clientes (CU-155 en el portal)', () => {
  it('pide la bandeja del negocio elegido y, al cambiar de negocio, la crea de nuevo para el otro', async () => {
    const elegidoId: WritableSignal<string | null> = signal(SOCIO_A)
    const ctrl = configurar({ providers: [{ provide: SocioActivo, useValue: { elegidoId } }, { provide: FABRICA_DE_SOCKET, useValue: enmudecido }] })
    const el = TestBed.createComponent(VistaDeChats).nativeElement as HTMLElement
    await estabilizar()
    const de = (id: string) => ctrl.match((r) => r.url.includes(id)).length
    expect(de(SOCIO_A)).toBeGreaterThan(0)
    const antes = el.querySelector('ap-chat-bandeja-del-socio')
    elegidoId.set(SOCIO_B)
    await estabilizar()
    expect(el.querySelector('ap-chat-bandeja-del-socio')).not.toBe(antes)
    expect(de(SOCIO_B)).toBeGreaterThan(0)
    expect(de(SOCIO_A)).toBe(0)
  })

  it('la entrada del menú es de ADMIN y ATENCIÓN; VENTAS no la ve (D14)', () => {
    expect((['ADMIN', 'ATENCION', 'VENTAS'] as const).map((r) => permite('chats', new Set(PERMISOS_DE[r])))).toEqual([true, true, false])
  })
})
