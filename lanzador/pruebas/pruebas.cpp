// Pruebas del lanzador: la logica de Hub.h y, en Linux, el ejecutable real
// contra un Hub de mentira.
#include <cstdio>
#include <cstdlib>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <map>
#include <string>

#include "Hub.h"
#include "Json.h"

namespace fs = std::filesystem;
namespace hub = funshi::hub;

static int fallas = 0;

#define VERIFICAR(cond)                                                                \
    do {                                                                               \
        if (!(cond)) {                                                                 \
            std::cerr << __FILE__ << ":" << __LINE__ << ": fallo: " #cond << std::endl; \
            ++fallas;                                                                  \
        }                                                                              \
    } while (0)

static void escribir(const fs::path& p, const std::string& contenido) {
    fs::create_directories(p.parent_path());
    std::ofstream(p, std::ios::binary) << contenido;
}

static void version(const fs::path& raiz, const std::string& id, const std::string& motor) {
    escribir(raiz / "v" / id / "version.json",
             R"({"esquema":1,"id":")" + id + R"(","motor":{"version":")" + motor + R"(","sha256":""},"apps":{}})");
}

static void pruebaJson() {
    auto v = funshi::json::leer(R"({"a":"h\u00f3la","n":[1,2.5,true,null],"o":{"b":"x\"y"}})");
    VERIFICAR(v.has_value());
    VERIFICAR(v->textoDe("a") == "h\xC3\xB3la");
    VERIFICAR(v->campo("n")->lista.size() == 4);
    VERIFICAR(v->campo("o")->textoDe("b") == "x\"y");
    VERIFICAR(!funshi::json::leer("{\"a\":}").has_value());
    VERIFICAR(!funshi::json::leer("{} x").has_value());
}

static void pruebaRaiz() {
    std::map<std::string, std::string> env;
    auto f = [&](const std::string& n) -> std::optional<std::string> {
        auto it = env.find(n);
        if (it == env.end()) return std::nullopt;
        return it->second;
    };
    VERIFICAR(hub::raizHub(f, false, "/home/i") == fs::path("/home/i/.local/share/FunshiHub"));
    env["XDG_DATA_HOME"] = "/datos";
    VERIFICAR(hub::raizHub(f, false, "/home/i") == fs::path("/datos/FunshiHub"));
    env["LOCALAPPDATA"] = "C:/L";
    VERIFICAR(hub::raizHub(f, true, "C:/U") == fs::path("C:/L") / "FunshiHub");
    env["FUNSHI_HUB_HOME"] = "  /otro  ";
    VERIFICAR(hub::raizHub(f, false, "/home/i") == fs::path("/otro"));
}

static void pruebaVersiones() {
    VERIFICAR(hub::compararVersiones("0.6.31", "0.6.4") > 0);
    VERIFICAR(hub::compararVersiones("0.7.0-beta", "0.7.0") < 0);
    VERIFICAR(hub::compararVersiones("1.0.0", "1.0.0") == 0);
    VERIFICAR(hub::compararVersiones("local", "0.1.0") < 0);
}

static void pruebaInterpretar() {
    auto p = hub::interpretar(hub::Herramienta::Motor, {"--hub-version", "0.6.4", "--juego", "/p/Uno/Uno.fnep"});
    VERIFICAR(p.versionForzada == "0.6.4");
    VERIFICAR((p.args == std::vector<std::string>{"--juego", "/p/Uno/Uno.fnep"}));
    VERIFICAR(p.fnep && *p.fnep == fs::path("/p/Uno/Uno.fnep"));
    auto a = hub::interpretar(hub::Herramienta::Motor, {"--abrir", "/x/Dos.FNEP"});
    VERIFICAR(a.fnep && *a.fnep == fs::path("/x/Dos.FNEP"));
    auto c = hub::interpretar(hub::Herramienta::Cli, {"--hub-version=b", "--version", "x.fnep"});
    VERIFICAR(c.versionForzada == "b");
    VERIFICAR((c.args == std::vector<std::string>{"--version", "x.fnep"}));
    VERIFICAR(!c.fnep);
}

static void pruebaElegir(const fs::path& base) {
    fs::path raiz = base / "hub";
    fs::remove_all(raiz);
    auto sinNada = hub::elegir(raiz, {});
    VERIFICAR(!sinNada.version && !sinNada.error.empty());

    version(raiz, "0.6.4", "0.6.4");
    version(raiz, "0.6.31", "0.6.31");
    version(raiz, "0.6.31-2", "0.6.31");
    fs::create_directories(raiz / "v" / ".tmp-0.7.0");
    escribir(raiz / "hub.json", R"({"versionActiva":"0.6.31-2"})");

    auto vs = hub::versiones(raiz);
    VERIFICAR(vs.size() == 3);
    VERIFICAR(vs.front().motor == "0.6.31");

    VERIFICAR(hub::elegir(raiz, {}).version->id == "0.6.31-2");

    hub::Pedido forzado;
    forzado.versionForzada = "0.6.4";
    VERIFICAR(hub::elegir(raiz, forzado).version->id == "0.6.4");
    forzado.versionForzada = "9.9.9";
    VERIFICAR(!hub::elegir(raiz, forzado).version);

    // Proyecto dentro de una version: esa version.
    fs::path dentro = raiz / "v" / "0.6.4" / "home" / "FunshiEngine-DATA" / "Proyects" / "Uno" / "Uno.fnep";
    escribir(dentro, R"({"formato":"fnep","version":1,"nombre":"Uno","motor":"0.6.31"})");
    hub::Pedido p1;
    p1.fnep = dentro;
    VERIFICAR(hub::elegir(raiz, p1).version->id == "0.6.4");

    // Proyecto de afuera: la version de su campo "motor".
    fs::path afuera = base / "otros" / "Dos" / "Dos.fnep";
    escribir(afuera, R"({"formato":"fnep","version":1,"nombre":"Dos","motor":"0.6.4"})");
    hub::Pedido p2;
    p2.fnep = afuera;
    VERIFICAR(hub::elegir(raiz, p2).version->id == "0.6.4");

    // Motor no instalado: la activa.
    escribir(afuera, R"({"formato":"fnep","version":1,"nombre":"Dos","motor":"0.5.0"})");
    VERIFICAR(hub::elegir(raiz, p2).version->id == "0.6.31-2");
}

static void pruebaCitar() {
    VERIFICAR(hub::citarWindows("simple") == "simple");
    VERIFICAR(hub::citarWindows("") == "\"\"");
    VERIFICAR(hub::citarWindows("con espacio") == "\"con espacio\"");
    VERIFICAR(hub::citarWindows("C:\\Program Files\\") == "\"C:\\Program Files\\\\\"");
    VERIFICAR(hub::citarWindows("a\"b") == "\"a\\\"b\"");
}

#if !defined(_WIN32)
// El lanzador real abre un ejecutable de mentira y este muestra lo que recibio.
static std::string correr(const std::string& comando) {
    std::string r;
    FILE* f = popen(comando.c_str(), "r");
    if (!f) return r;
    char buf[512];
    while (fgets(buf, sizeof buf, f)) r += buf;
    pclose(f);
    return r;
}

static void pruebaEjecutable(const fs::path& base) {
    fs::path raiz = base / "hub-real";
    fs::remove_all(raiz);
    version(raiz, "0.6.31", "0.6.31");
    escribir(raiz / "hub.json", R"({"versionActiva":"0.6.31"})");
    fs::path cli = raiz / "v" / "0.6.31" / "apps" / "FunshiEngineCLI" / "FunshiCLI";
    escribir(cli, "#!/bin/sh\necho \"HOME=$FUNSHI_HOME\"\necho \"DATA=${FUNSHI_DATA_DIR:-nada}\"\necho \"PWD=$(pwd)\"\n"
                  "for a in \"$@\"; do echo \"ARG=$a\"; done\nexit 7\n");
    fs::permissions(cli, fs::perms::owner_all);

    std::string comando = "FUNSHI_HUB_HOME='" + raiz.string() + "' FUNSHI_DATA_DIR=/otra '" +
                          std::string(FUNSHI_LANZADOR_CLI) + "' build 'con espacio'; echo \"SALIDA=$?\"";
    std::string salida = correr(comando);
    VERIFICAR(salida.find("HOME=" + (raiz / "v" / "0.6.31" / "home").string() + "\n") != std::string::npos);
    VERIFICAR(salida.find("DATA=nada\n") != std::string::npos);
    VERIFICAR(salida.find("PWD=" + cli.parent_path().string() + "\n") != std::string::npos);
    VERIFICAR(salida.find("ARG=build\nARG=con espacio\n") != std::string::npos);
    VERIFICAR(salida.find("SALIDA=7") != std::string::npos);
    if (fallas) std::cerr << salida;

    // Sin el motor instalado: error claro y codigo 2.
    std::string sinMotor = correr("FUNSHI_HUB_HOME='" + raiz.string() + "' '" + std::string(FUNSHI_LANZADOR_MOTOR) +
                                  "' 2>&1; echo \"SALIDA=$?\"");
    VERIFICAR(sinMotor.find("no esta instalado") != std::string::npos);
    VERIFICAR(sinMotor.find("SALIDA=2") != std::string::npos);

    // FunshiEngineAI tambien abre con el FUNSHI_HOME de la version activa.
    fs::path ai = raiz / "v" / "0.6.31" / "apps" / "FunshiEngineAI" / "bin" / "FunshiEngineAI";
    escribir(ai, "#!/bin/sh\necho \"AI_HOME=$FUNSHI_HOME\"\nexit 0\n");
    fs::permissions(ai, fs::perms::owner_all);
    std::string salidaAi = correr("FUNSHI_HUB_HOME='" + raiz.string() + "' '" + std::string(FUNSHI_LANZADOR_AI) +
                                  "'; echo \"SALIDA=$?\"");
    VERIFICAR(salidaAi.find("AI_HOME=" + (raiz / "v" / "0.6.31" / "home").string() + "\n") != std::string::npos);
    VERIFICAR(salidaAi.find("SALIDA=0") != std::string::npos);
}
#endif

int main() {
    fs::path base = fs::temp_directory_path() / ("funshi-lanzador-" + std::to_string(std::rand()));
    fs::create_directories(base);
    pruebaJson();
    pruebaRaiz();
    pruebaVersiones();
    pruebaInterpretar();
    pruebaElegir(base);
    pruebaCitar();
#if !defined(_WIN32)
    pruebaEjecutable(base);
#endif
    fs::remove_all(base);
    if (fallas) {
        std::cerr << fallas << " pruebas fallaron" << std::endl;
        return 1;
    }
    std::cout << "Todo bien" << std::endl;
    return 0;
}
