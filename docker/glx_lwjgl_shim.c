/*
 * Intermediario de libGL para LWJGL 2 dentro de Docker (Mesa por software).
 *
 * LWJGL 2 crea un Pbuffer para el lienzo de JMonkeyEngine: elige una configuración GLX y
 * luego la vuelve a buscar con glXChooseFBConfig({GLX_FBCONFIG_ID, id, None}). La Mesa
 * actual no la devuelve en esa segunda búsqueda y el lienzo 3D falla con
 * "Could not find GLX 1.3 config from peer info".
 *
 * LWJGL abre "libGL.so.1" por nombre y obtiene las funciones GLX con glXGetProcAddressARB.
 * Este archivo se instala como libGL.so.1 en una carpeta que solo ve el proceso Java
 * (LD_LIBRARY_PATH); reenvía todo a la libGL real y solo resuelve la búsqueda por
 * identificador recorriendo glXGetFBConfigs.
 *
 * Compilar: gcc -shared -fPIC -O2 -o libGL.so.1 glx_lwjgl_shim.c -ldl
 */
#define _GNU_SOURCE
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define GLX_FBCONFIG_ID 0x8013

typedef struct _XDisplay Display;
typedef void *GLXFBConfig;
typedef void (*FuncPtr)(void);
typedef GLXFBConfig *(*ChooseFn)(Display *, int, const int *, int *);
typedef GLXFBConfig *(*GetConfigsFn)(Display *, int, int *);
typedef int (*GetAttribFn)(Display *, GLXFBConfig, int, int *);
typedef FuncPtr (*ProcAddressFn)(const unsigned char *);

static void *libgl_real(void) {
    static void *handle;
    if (!handle) {
        const char *candidatas[] = {
            getenv("LWJGL_LIBGL_REAL"),
            "/usr/lib/x86_64-linux-gnu/libGL.so.1",
            "/usr/lib/aarch64-linux-gnu/libGL.so.1",
            "/usr/lib64/libGL.so.1",
        };
        for (size_t i = 0; i < sizeof candidatas / sizeof *candidatas && !handle; i++) {
            if (candidatas[i]) handle = dlopen(candidatas[i], RTLD_NOW | RTLD_GLOBAL);
        }
        if (!handle) fprintf(stderr, "glx_lwjgl_shim: no se encontró la libGL.so.1 real\n");
    }
    return handle;
}

#define REAL(nombre, tipo) \
    static tipo f_##nombre; \
    if (!f_##nombre) f_##nombre = (tipo) dlsym(libgl_real(), #nombre)

GLXFBConfig *glXChooseFBConfig(Display *dpy, int screen, const int *attribs, int *n) {
    REAL(glXChooseFBConfig, ChooseFn);
    if (attribs && attribs[0] == GLX_FBCONFIG_ID && attribs[2] == 0) {
        REAL(glXGetFBConfigs, GetConfigsFn);
        REAL(glXGetFBConfigAttrib, GetAttribFn);
        int total = 0;
        GLXFBConfig *todas = f_glXGetFBConfigs(dpy, screen, &total);
        for (int i = 0; todas && i < total; i++) {
            int id = 0;
            if (f_glXGetFBConfigAttrib(dpy, todas[i], GLX_FBCONFIG_ID, &id) == 0 && id == attribs[1]) {
                GLXFBConfig *resultado = malloc(sizeof *resultado);   /* el llamador lo libera con XFree */
                resultado[0] = todas[i];
                free(todas);
                *n = 1;
                return resultado;
            }
        }
        free(todas);
    }
    return f_glXChooseFBConfig(dpy, screen, attribs, n);
}

FuncPtr glXGetProcAddressARB(const unsigned char *nombre) {
    REAL(glXGetProcAddressARB, ProcAddressFn);
    if (strcmp((const char *) nombre, "glXChooseFBConfig") == 0) return (FuncPtr) glXChooseFBConfig;
    return f_glXGetProcAddressARB(nombre);
}

FuncPtr glXGetProcAddress(const unsigned char *nombre) {
    return glXGetProcAddressARB(nombre);
}
