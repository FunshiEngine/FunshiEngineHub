// Lo que depende del sistema: argumentos, entorno y arrancar el ejecutable real.
#pragma once

#include <filesystem>
#include <optional>
#include <string>
#include <vector>

namespace funshi::plataforma {

namespace fs = std::filesystem;

constexpr bool kWindows =
#if defined(_WIN32)
    true;
#else
    false;
#endif

std::optional<std::string> variable(const std::string& nombre);
void ponerVariable(const std::string& nombre, const std::string& valor);
void quitarVariable(const std::string& nombre);
fs::path carpetaUsuario();

// Ruta en UTF-8 (en Windows fs::path::string() usa la pagina de codigos local).
std::string utf8(const fs::path& p);
fs::path desdeUtf8(const std::string& s);

// Arranca `exe` con `args`, con el entorno ya preparado en este proceso.
// esperar: el lanzador espera y devuelve el codigo de salida (CLI y MCP, que
// usan la entrada y salida estandar). Si no, devuelve 0 apenas arranca.
// En Linux reemplaza al proceso actual y solo vuelve si fallo.
int lanzar(const fs::path& exe, const std::vector<std::string>& args, bool esperar);

// Muestra un error: en la consola, o en un cuadro si el lanzador no tiene consola.
void mostrarError(const std::string& titulo, const std::string& mensaje, bool ventana);

}  // namespace funshi::plataforma
