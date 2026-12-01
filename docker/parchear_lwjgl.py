"""
Marca como débil (VER_FLG_WEAK) el requisito de versión SUNWprivate_1.1 en una biblioteca ELF de 64 bits.

LWJGL 2.9.3 (2015) se enlazó contra un libjawt.so que publicaba la versión de símbolo
SUNWprivate_1.1. El libjawt.so de Java 21 para Linux ya no la publica y el cargador de glibc
rechaza la biblioteca ("version `SUNWprivate_1.1' not found"). Con el requisito marcado como
débil, glibc solo lo ignora; la función JAWT_GetAWT sigue existiendo.

Uso: python3 parchear_lwjgl.py liblwjgl64.so
"""
import struct
import sys

SHT_GNU_VERNEED = 0x6FFFFFFE
VER_FLG_WEAK = 0x2
VERSION = "SUNWprivate_1.1"


def parchear(ruta: str) -> int:
    with open(ruta, "rb") as f:
        datos = bytearray(f.read())
    if datos[:4] != b"\x7fELF" or datos[4] != 2 or datos[5] != 1:
        raise SystemExit(f"{ruta}: no es un ELF de 64 bits little-endian")

    e_shoff = struct.unpack_from("<Q", datos, 0x28)[0]
    e_shentsize, e_shnum = struct.unpack_from("<HH", datos, 0x3A)
    secciones = []
    for i in range(e_shnum):
        _, tipo, _, _, offset, _, link, info, _, _ = struct.unpack_from("<IIQQQQIIQQ", datos, e_shoff + i * e_shentsize)
        secciones.append((tipo, offset, link, info))

    cambios = 0
    for tipo, offset, link, info in secciones:
        if tipo != SHT_GNU_VERNEED:
            continue
        cadenas = secciones[link][1]

        def nombre(desplazamiento):
            inicio = cadenas + desplazamiento
            return datos[inicio:datos.index(b"\0", inicio)].decode()

        entrada = offset
        for _ in range(info):                       # Elf64_Verneed
            _, vn_cnt, _, vn_aux, vn_next = struct.unpack_from("<HHIII", datos, entrada)
            aux = entrada + vn_aux
            for _ in range(vn_cnt):                 # Elf64_Vernaux
                _, vna_flags, _, vna_name, vna_next = struct.unpack_from("<IHHII", datos, aux)
                if nombre(vna_name) == VERSION:
                    struct.pack_into("<H", datos, aux + 4, vna_flags | VER_FLG_WEAK)
                    cambios += 1
                if not vna_next:
                    break
                aux += vna_next
            if not vn_next:
                break
            entrada += vn_next

    if not cambios:
        raise SystemExit(f"{ruta}: no se encontró el requisito {VERSION}")
    with open(ruta, "wb") as f:
        f.write(datos)
    return cambios


if __name__ == "__main__":
    print(f"{sys.argv[1]}: {parchear(sys.argv[1])} requisito(s) {VERSION} marcados como débiles")
