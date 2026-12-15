// Lanzador de Funshi Hub. Se compila una vez por herramienta (FunshiEngine,
// FunshiCLI, FunshiMCP): abre esa pieza de la version activa del Hub, o de la
// version que pida el proyecto, sin abrir el Hub.
#include <string>
#include <vector>

#include "Hub.h"
#include "Plataforma.h"

#if defined(_WIN32)
#include <windows.h>
#include <shellapi.h>
#endif

#ifndef FUNSHI_HERRAMIENTA
#error "Falta FUNSHI_HERRAMIENTA"
#endif

#ifndef FUNSHI_LANZADOR_VENTANA
#define FUNSHI_LANZADOR_VENTANA 0
#endif

namespace hub = funshi::hub;
namespace plat = funshi::plataforma;

static int correr(const std::vector<std::string>& args) {
    const auto herramienta = *hub::herramientaDesde(FUNSHI_HERRAMIENTA);
    const std::string titulo = hub::nombreVisible(herramienta);
    const bool ventana = FUNSHI_LANZADOR_VENTANA != 0;

    const auto raiz = hub::raizHub([](const std::string& n) { return plat::variable(n); }, plat::kWindows,
                                   plat::carpetaUsuario());
    const auto pedido = hub::interpretar(herramienta, args);
    const auto eleccion = hub::elegir(raiz, pedido);
    if (!eleccion.version) {
        plat::mostrarError(titulo, eleccion.error, ventana);
        return 2;
    }
    const auto& version = *eleccion.version;
    const auto exe = version.raiz / hub::rutaEjecutable(herramienta, plat::kWindows);
    std::error_code ec;
    if (!std::filesystem::is_regular_file(exe, ec)) {
        plat::mostrarError(titulo,
                           std::string(hub::nombreVisible(herramienta)) + " no esta instalado en la version '" +
                               version.id + "'. Agregalo desde Installs en Funshi Hub.",
                           ventana);
        return 2;
    }

    for (const auto& v : hub::variablesQuePisan()) plat::quitarVariable(v);
    plat::ponerVariable("FUNSHI_HOME", plat::utf8(version.home()));

    const bool esperar = herramienta != hub::Herramienta::Motor && herramienta != hub::Herramienta::Ai;
    int codigo = plat::lanzar(exe, pedido.args, esperar);
    if (codigo == -1) {
        plat::mostrarError(titulo, "No se pudo abrir " + plat::utf8(exe), ventana);
        return 2;
    }
    return codigo;
}

#if defined(_WIN32)
static std::vector<std::string> argumentosWindows() {
    int n = 0;
    LPWSTR* w = CommandLineToArgvW(GetCommandLineW(), &n);
    std::vector<std::string> r;
    for (int i = 1; i < n; ++i) r.push_back(plat::utf8(std::filesystem::path(w[i])));
    LocalFree(w);
    return r;
}

#if FUNSHI_LANZADOR_VENTANA
int WINAPI wWinMain(HINSTANCE, HINSTANCE, PWSTR, int) { return correr(argumentosWindows()); }
#else
int wmain() { return correr(argumentosWindows()); }
#endif

#else
int main(int argc, char** argv) { return correr(std::vector<std::string>(argv + 1, argv + argc)); }
#endif
