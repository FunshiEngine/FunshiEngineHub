// Lector de JSON minimo: lo justo para hub.json, version.json y los .fnep.
#pragma once

#include <map>
#include <memory>
#include <optional>
#include <string>
#include <vector>

namespace funshi::json {

struct Valor {
    enum class Tipo { Nulo, Booleano, Numero, Texto, Lista, Objeto };
    Tipo tipo = Tipo::Nulo;
    bool booleano = false;
    double numero = 0;
    std::string texto;
    std::vector<Valor> lista;
    std::map<std::string, Valor> objeto;

    // Miembro de un objeto, o nullptr si no es objeto o no esta.
    const Valor* campo(const std::string& nombre) const;
    // Texto de un miembro, o "" si no esta o no es texto.
    std::string textoDe(const std::string& nombre) const;
};

// nullopt si el texto no es JSON valido.
std::optional<Valor> leer(const std::string& texto);

}  // namespace funshi::json
