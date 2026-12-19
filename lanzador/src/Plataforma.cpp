#include "Plataforma.h"

#include <cstdio>
#include <cstdlib>

#include "Hub.h"

#if defined(_WIN32)
#include <windows.h>
#else
#include <cerrno>
#include <cstring>
#include <unistd.h>
#endif

namespace funshi::plataforma {

#if defined(_WIN32)

static std::wstring ancho(const std::string& s) {
    if (s.empty()) return {};
    int n = MultiByteToWideChar(CP_UTF8, 0, s.data(), static_cast<int>(s.size()), nullptr, 0);
    std::wstring r(static_cast<size_t>(n), L'\0');
    MultiByteToWideChar(CP_UTF8, 0, s.data(), static_cast<int>(s.size()), r.data(), n);
    return r;
}

static std::string angosto(const std::wstring& s) {
    if (s.empty()) return {};
    int n = WideCharToMultiByte(CP_UTF8, 0, s.data(), static_cast<int>(s.size()), nullptr, 0, nullptr, nullptr);
    std::string r(static_cast<size_t>(n), '\0');
    WideCharToMultiByte(CP_UTF8, 0, s.data(), static_cast<int>(s.size()), r.data(), n, nullptr, nullptr);
    return r;
}

std::optional<std::string> variable(const std::string& nombre) {
    std::wstring n = ancho(nombre);
    DWORD largo = GetEnvironmentVariableW(n.c_str(), nullptr, 0);
    if (largo == 0) return std::nullopt;
    std::wstring v(largo, L'\0');
    DWORD leido = GetEnvironmentVariableW(n.c_str(), v.data(), largo);
    v.resize(leido);
    return angosto(v);
}

void ponerVariable(const std::string& nombre, const std::string& valor) {
    SetEnvironmentVariableW(ancho(nombre).c_str(), ancho(valor).c_str());
}

void quitarVariable(const std::string& nombre) { SetEnvironmentVariableW(ancho(nombre).c_str(), nullptr); }

fs::path carpetaUsuario() {
    if (auto p = variable("USERPROFILE")) return desdeUtf8(*p);
    return {};
}

std::string utf8(const fs::path& p) { return angosto(p.wstring()); }
fs::path desdeUtf8(const std::string& s) { return fs::path(ancho(s)); }

int lanzar(const fs::path& exe, const std::vector<std::string>& args, bool esperar) {
    std::string linea = hub::citarWindows(utf8(exe));
    for (const auto& a : args) linea += " " + hub::citarWindows(a);
    std::wstring w = ancho(linea);
    std::wstring dir = exe.parent_path().wstring();

    STARTUPINFOW si{};
    si.cb = sizeof(si);
    // Se pasan los handles estandar tal cual: el MCP habla por stdio con su cliente.
    HANDLE estandar[3] = {GetStdHandle(STD_INPUT_HANDLE), GetStdHandle(STD_OUTPUT_HANDLE), GetStdHandle(STD_ERROR_HANDLE)};
    bool hayEstandar = false;
    for (HANDLE h : estandar) {
        if (h && h != INVALID_HANDLE_VALUE) {
            SetHandleInformation(h, HANDLE_FLAG_INHERIT, HANDLE_FLAG_INHERIT);
            hayEstandar = true;
        }
    }
    if (hayEstandar) {
        si.dwFlags |= STARTF_USESTDHANDLES;
        si.hStdInput = estandar[0];
        si.hStdOutput = estandar[1];
        si.hStdError = estandar[2];
    }
    // Ctrl+C le llega al hijo, que comparte la consola; el lanzador solo espera.
    if (esperar) SetConsoleCtrlHandler(nullptr, TRUE);
    PROCESS_INFORMATION pi{};
    if (!CreateProcessW(exe.wstring().c_str(), w.data(), nullptr, nullptr, hayEstandar ? TRUE : FALSE, 0, nullptr, dir.c_str(), &si, &pi)) {
        return -1;
    }
    CloseHandle(pi.hThread);
    DWORD codigo = 0;
    if (esperar) {
        WaitForSingleObject(pi.hProcess, INFINITE);
        GetExitCodeProcess(pi.hProcess, &codigo);
    }
    CloseHandle(pi.hProcess);
    return static_cast<int>(codigo);
}

void mostrarError(const std::string& titulo, const std::string& mensaje, bool ventana) {
    if (ventana) {
        MessageBoxW(nullptr, ancho(mensaje).c_str(), ancho(titulo).c_str(), MB_OK | MB_ICONERROR);
    } else {
        std::fprintf(stderr, "%s: %s\n", titulo.c_str(), mensaje.c_str());
    }
}

#else

std::optional<std::string> variable(const std::string& nombre) {
    const char* v = std::getenv(nombre.c_str());
    if (!v) return std::nullopt;
    return std::string(v);
}

void ponerVariable(const std::string& nombre, const std::string& valor) { setenv(nombre.c_str(), valor.c_str(), 1); }
void quitarVariable(const std::string& nombre) { unsetenv(nombre.c_str()); }

fs::path carpetaUsuario() {
    if (auto h = variable("HOME")) return *h;
    return {};
}

std::string utf8(const fs::path& p) { return p.string(); }
fs::path desdeUtf8(const std::string& s) { return fs::path(s); }

int lanzar(const fs::path& exe, const std::vector<std::string>& args, bool /*esperar*/) {
    // Se reemplaza el proceso: el ejecutable real hereda stdio, el pid y el codigo de salida.
    std::string ruta = exe.string();
    std::vector<char*> argv;
    argv.push_back(ruta.data());
    std::vector<std::string> copia = args;
    for (auto& a : copia) argv.push_back(a.data());
    argv.push_back(nullptr);
    std::error_code ec;
    fs::current_path(exe.parent_path(), ec);
    execv(ruta.c_str(), argv.data());
    return -1;
}

void mostrarError(const std::string& titulo, const std::string& mensaje, bool /*ventana*/) {
    std::fprintf(stderr, "%s: %s\n", titulo.c_str(), mensaje.c_str());
}

#endif

}  // namespace funshi::plataforma
