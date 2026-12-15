// Logica del lanzador sin llamadas al sistema: se prueba igual en Linux y Windows.
#pragma once

#include <filesystem>
#include <functional>
#include <optional>
#include <string>
#include <vector>

namespace funshi::hub {

namespace fs = std::filesystem;

enum class Herramienta { Motor, Ai, Cli, Mcp };

std::optional<Herramienta> herramientaDesde(const std::string& clave);
const char* nombreVisible(Herramienta h);

// Ruta del ejecutable real dentro de <HUB>/v/<id>/. La misma que usa el Hub.
fs::path rutaEjecutable(Herramienta h, bool windows);

using Entorno = std::function<std::optional<std::string>(const std::string&)>;

// Raiz del Hub, con la misma regla que la app:
//   FUNSHI_HUB_HOME > Windows %LOCALAPPDATA% (o %APPDATA%) > $XDG_DATA_HOME > ~/.local/share
fs::path raizHub(const Entorno& env, bool windows, const fs::path& home);

struct VersionHub {
    std::string id;
    std::string motor;  // version del motor segun version.json
    fs::path raiz;      // <HUB>/v/<id>
    fs::path home() const { return raiz / "home"; }
};

std::vector<VersionHub> versiones(const fs::path& raiz);
std::string versionActiva(const fs::path& raiz);

// Compara versiones X.Y.Z[-sufijo] como el Hub. <0, 0 o >0.
int compararVersiones(const std::string& a, const std::string& b);

// Lo que pidio quien llamo al lanzador.
struct Pedido {
    std::string versionForzada;     // --hub-version <id>
    std::vector<std::string> args;  // lo que se pasa tal cual al ejecutable real
    std::optional<fs::path> fnep;   // proyecto a abrir (solo el motor)
};

inline constexpr const char* kOpcionVersion = "--hub-version";

Pedido interpretar(Herramienta h, const std::vector<std::string>& args);

struct Eleccion {
    std::optional<VersionHub> version;
    std::string error;  // si no hay version
};

// Que version abre: la forzada, la del .fnep (por ruta o por su campo "motor")
// o la activa del Hub.
Eleccion elegir(const fs::path& raiz, const Pedido& p);

// Variables que el lanzador quita antes de arrancar: fuerzan otra carpeta de datos.
const std::vector<std::string>& variablesQuePisan();

// Un argumento citado para la linea de comandos de Windows (reglas de CommandLineToArgvW).
std::string citarWindows(const std::string& arg);

std::string leerArchivo(const fs::path& p);

}  // namespace funshi::hub
