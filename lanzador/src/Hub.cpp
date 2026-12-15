#include "Hub.h"

#include <algorithm>
#include <cctype>
#include <fstream>
#include <regex>
#include <sstream>

#include "Json.h"

namespace funshi::hub {

std::optional<Herramienta> herramientaDesde(const std::string& clave) {
    if (clave == "engine") return Herramienta::Motor;
    if (clave == "ai") return Herramienta::Ai;
    if (clave == "cli") return Herramienta::Cli;
    if (clave == "mcp") return Herramienta::Mcp;
    return std::nullopt;
}

const char* nombreVisible(Herramienta h) {
    switch (h) {
        case Herramienta::Motor: return "FunshiEngine";
        case Herramienta::Ai: return "FunshiEngineAI";
        case Herramienta::Cli: return "FunshiEngineCLI";
        case Herramienta::Mcp: return "FunshiEngineMCP";
    }
    return "";
}

fs::path rutaEjecutable(Herramienta h, bool windows) {
    const char* ext = windows ? ".exe" : "";
    switch (h) {
        case Herramienta::Motor: return fs::path("motor") / (std::string("FunshiEngineGL") + ext);
        case Herramienta::Ai:
            return windows ? (fs::path("apps") / "FunshiEngineAI" / "FunshiEngineAI.exe")
                           : (fs::path("apps") / "FunshiEngineAI" / "bin" / "FunshiEngineAI");
        case Herramienta::Cli: return fs::path("apps") / "FunshiEngineCLI" / (std::string("FunshiCLI") + ext);
        case Herramienta::Mcp: return fs::path("apps") / "FunshiEngineMCP" / (std::string("FunshiMCP") + ext);
    }
    return {};
}

static std::optional<std::string> noVacia(const Entorno& env, const char* nombre) {
    auto v = env(nombre);
    if (!v) return std::nullopt;
    auto inicio = v->find_first_not_of(" \t");
    if (inicio == std::string::npos) return std::nullopt;
    auto fin = v->find_last_not_of(" \t");
    return v->substr(inicio, fin - inicio + 1);
}

fs::path raizHub(const Entorno& env, bool windows, const fs::path& home) {
    if (auto forzada = noVacia(env, "FUNSHI_HUB_HOME")) return fs::path(*forzada).lexically_normal();
    if (windows) {
        if (auto v = noVacia(env, "LOCALAPPDATA")) return fs::path(*v) / "FunshiHub";
        if (auto v = noVacia(env, "APPDATA")) return fs::path(*v) / "FunshiHub";
        return home / "FunshiHub";
    }
    if (auto v = noVacia(env, "XDG_DATA_HOME")) return fs::path(*v) / "FunshiHub";
    return home / ".local" / "share" / "FunshiHub";
}

std::string leerArchivo(const fs::path& p) {
    std::ifstream f(p, std::ios::binary);
    if (!f) return {};
    std::ostringstream s;
    s << f.rdbuf();
    return s.str();
}

std::vector<VersionHub> versiones(const fs::path& raiz) {
    std::vector<VersionHub> r;
    std::error_code ec;
    fs::directory_iterator it(raiz / "v", ec), fin;
    if (ec) return r;
    for (; it != fin; it.increment(ec)) {
        if (ec) break;
        if (!it->is_directory(ec)) continue;
        std::string id = it->path().filename().string();
        if (id.empty() || id[0] == '.') continue;
        auto json = json::leer(leerArchivo(it->path() / "version.json"));
        if (!json || json->textoDe("id") != id) continue;
        std::string motor;
        if (const auto* m = json->campo("motor")) motor = m->textoDe("version");
        r.push_back({id, motor, it->path()});
    }
    std::sort(r.begin(), r.end(), [](const VersionHub& a, const VersionHub& b) {
        return compararVersiones(a.motor, b.motor) > 0;
    });
    return r;
}

std::string versionActiva(const fs::path& raiz) {
    auto json = json::leer(leerArchivo(raiz / "hub.json"));
    return json ? json->textoDe("versionActiva") : std::string{};
}

int compararVersiones(const std::string& a, const std::string& b) {
    static const std::regex semver(R"(^(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.]+))?$)");
    std::smatch ma, mb;
    bool va = std::regex_match(a, ma, semver);
    bool vb = std::regex_match(b, mb, semver);
    if (!va || !vb) {
        if (!va && !vb) return a.compare(b);
        return va ? 1 : -1;
    }
    for (int i = 1; i <= 3; ++i) {
        unsigned long long x = std::stoull(ma[i].str()), y = std::stoull(mb[i].str());
        if (x != y) return x < y ? -1 : 1;
    }
    std::string sa = ma[4].str(), sb = mb[4].str();
    if (sa == sb) return 0;
    if (sa.empty()) return 1;
    if (sb.empty()) return -1;
    return sa.compare(sb);
}

static bool terminaEnFnep(const std::string& s) {
    if (s.size() < 5) return false;
    std::string fin = s.substr(s.size() - 5);
    std::transform(fin.begin(), fin.end(), fin.begin(), [](unsigned char c) { return static_cast<char>(std::tolower(c)); });
    return fin == ".fnep";
}

Pedido interpretar(Herramienta h, const std::vector<std::string>& args) {
    Pedido p;
    const std::string opcion = kOpcionVersion;
    for (size_t i = 0; i < args.size(); ++i) {
        const std::string& a = args[i];
        if (a == opcion && i + 1 < args.size()) {
            p.versionForzada = args[++i];
            continue;
        }
        if (a.rfind(opcion + "=", 0) == 0) {
            p.versionForzada = a.substr(opcion.size() + 1);
            continue;
        }
        if (h == Herramienta::Motor && !p.fnep) {
            if (a == "--abrir" && i + 1 < args.size()) p.fnep = fs::path(args[i + 1]);
            else if (a.empty() || a[0] != '-') {
                if (terminaEnFnep(a)) p.fnep = fs::path(a);
            }
        }
        p.args.push_back(a);
    }
    return p;
}

static std::optional<VersionHub> buscar(const std::vector<VersionHub>& vs, const std::string& id) {
    for (const auto& v : vs)
        if (v.id == id) return v;
    return std::nullopt;
}

// Primer componente bajo <HUB>/v/ si `ruta` esta dentro de una version.
static std::string versionQueContiene(const fs::path& raiz, const fs::path& ruta) {
    std::error_code ec;
    fs::path base = fs::weakly_canonical(raiz / "v", ec);
    if (ec) return {};
    fs::path r = fs::weakly_canonical(fs::absolute(ruta, ec), ec);
    if (ec) return {};
    auto rel = r.lexically_relative(base);
    if (rel.empty() || rel.native()[0] == '.') return {};
    return rel.begin()->string();
}

Eleccion elegir(const fs::path& raiz, const Pedido& p) {
    const auto vs = versiones(raiz);
    if (vs.empty()) return {std::nullopt, "No hay versiones de FunshiEngine instaladas en Funshi Hub."};

    if (!p.versionForzada.empty()) {
        if (auto v = buscar(vs, p.versionForzada)) return {v, {}};
        return {std::nullopt, "La version '" + p.versionForzada + "' no esta instalada en Funshi Hub."};
    }

    const std::string activa = versionActiva(raiz);

    if (p.fnep) {
        // 1. Proyecto guardado dentro de una version: se abre con esa version.
        std::string id = versionQueContiene(raiz, *p.fnep);
        if (!id.empty())
            if (auto v = buscar(vs, id)) return {v, {}};
        // 2. Proyecto de afuera: la version del motor que lo guardo, si esta instalada.
        auto json = json::leer(leerArchivo(*p.fnep));
        std::string motor = json ? json->textoDe("motor") : std::string{};
        if (!motor.empty()) {
            if (auto v = buscar(vs, activa); v && v->motor == motor) return {v, {}};
            for (const auto& v : vs)  // ya vienen de la mas nueva a la mas vieja
                if (v.motor == motor) return {v, {}};
        }
    }

    if (auto v = buscar(vs, activa)) return {v, {}};
    return {std::nullopt, "No hay una version activa en Funshi Hub. Elegi una en Installs."};
}

const std::vector<std::string>& variablesQuePisan() {
    static const std::vector<std::string> v = {"FUNSHI_DATA_DIR", "FUNSHI_PROJECTS_DATA_DIR"};
    return v;
}

std::string citarWindows(const std::string& arg) {
    if (!arg.empty() && arg.find_first_of(" \t\n\v\"") == std::string::npos) return arg;
    std::string r = "\"";
    size_t barras = 0;
    for (char c : arg) {
        if (c == '\\') {
            ++barras;
        } else if (c == '"') {
            r.append(barras * 2 + 1, '\\');
            r += '"';
            barras = 0;
        } else {
            r.append(barras, '\\');
            r += c;
            barras = 0;
        }
    }
    r.append(barras * 2, '\\');
    r += '"';
    return r;
}

}  // namespace funshi::hub
