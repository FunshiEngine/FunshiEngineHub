#include "Json.h"

#include <cctype>
#include <cstdlib>

namespace funshi::json {

const Valor* Valor::campo(const std::string& nombre) const {
    if (tipo != Tipo::Objeto) return nullptr;
    auto it = objeto.find(nombre);
    return it == objeto.end() ? nullptr : &it->second;
}

std::string Valor::textoDe(const std::string& nombre) const {
    const Valor* v = campo(nombre);
    return v && v->tipo == Tipo::Texto ? v->texto : std::string{};
}

namespace {

class Lector {
public:
    explicit Lector(const std::string& t) : t_(t) {}

    bool documento(Valor& v) {
        espacios();
        if (!valor(v, 0)) return false;
        espacios();
        return i_ == t_.size();
    }

private:
    const std::string& t_;
    size_t i_ = 0;

    void espacios() {
        while (i_ < t_.size() && (t_[i_] == ' ' || t_[i_] == '\n' || t_[i_] == '\r' || t_[i_] == '\t')) ++i_;
    }

    bool literal(const char* s) {
        size_t n = 0;
        while (s[n]) ++n;
        if (t_.compare(i_, n, s) != 0) return false;
        i_ += n;
        return true;
    }

    bool valor(Valor& v, int profundidad) {
        if (profundidad > 64 || i_ >= t_.size()) return false;
        char c = t_[i_];
        if (c == '{') return objeto(v, profundidad);
        if (c == '[') return lista(v, profundidad);
        if (c == '"') { v.tipo = Valor::Tipo::Texto; return texto(v.texto); }
        if (literal("true")) { v.tipo = Valor::Tipo::Booleano; v.booleano = true; return true; }
        if (literal("false")) { v.tipo = Valor::Tipo::Booleano; v.booleano = false; return true; }
        if (literal("null")) { v.tipo = Valor::Tipo::Nulo; return true; }
        return numero(v);
    }

    bool numero(Valor& v) {
        size_t inicio = i_;
        while (i_ < t_.size() && (std::isdigit(static_cast<unsigned char>(t_[i_])) || t_[i_] == '-' ||
                                  t_[i_] == '+' || t_[i_] == '.' || t_[i_] == 'e' || t_[i_] == 'E'))
            ++i_;
        if (i_ == inicio) return false;
        std::string s = t_.substr(inicio, i_ - inicio);
        char* fin = nullptr;
        v.numero = std::strtod(s.c_str(), &fin);
        v.tipo = Valor::Tipo::Numero;
        return fin && *fin == '\0';
    }

    static void utf8(std::string& out, unsigned cp) {
        if (cp < 0x80) out += static_cast<char>(cp);
        else if (cp < 0x800) {
            out += static_cast<char>(0xC0 | (cp >> 6));
            out += static_cast<char>(0x80 | (cp & 0x3F));
        } else if (cp < 0x10000) {
            out += static_cast<char>(0xE0 | (cp >> 12));
            out += static_cast<char>(0x80 | ((cp >> 6) & 0x3F));
            out += static_cast<char>(0x80 | (cp & 0x3F));
        } else {
            out += static_cast<char>(0xF0 | (cp >> 18));
            out += static_cast<char>(0x80 | ((cp >> 12) & 0x3F));
            out += static_cast<char>(0x80 | ((cp >> 6) & 0x3F));
            out += static_cast<char>(0x80 | (cp & 0x3F));
        }
    }

    bool hex4(unsigned& cp) {
        if (i_ + 4 > t_.size()) return false;
        cp = 0;
        for (int k = 0; k < 4; ++k) {
            char h = t_[i_++];
            cp <<= 4;
            if (h >= '0' && h <= '9') cp |= static_cast<unsigned>(h - '0');
            else if (h >= 'a' && h <= 'f') cp |= static_cast<unsigned>(h - 'a' + 10);
            else if (h >= 'A' && h <= 'F') cp |= static_cast<unsigned>(h - 'A' + 10);
            else return false;
        }
        return true;
    }

    bool texto(std::string& out) {
        ++i_;  // comilla
        while (i_ < t_.size()) {
            char c = t_[i_++];
            if (c == '"') return true;
            if (c != '\\') { out += c; continue; }
            if (i_ >= t_.size()) return false;
            char e = t_[i_++];
            switch (e) {
                case '"': out += '"'; break;
                case '\\': out += '\\'; break;
                case '/': out += '/'; break;
                case 'b': out += '\b'; break;
                case 'f': out += '\f'; break;
                case 'n': out += '\n'; break;
                case 'r': out += '\r'; break;
                case 't': out += '\t'; break;
                case 'u': {
                    unsigned cp = 0;
                    if (!hex4(cp)) return false;
                    if (cp >= 0xD800 && cp <= 0xDBFF && i_ + 6 <= t_.size() && t_[i_] == '\\' && t_[i_ + 1] == 'u') {
                        i_ += 2;
                        unsigned bajo = 0;
                        if (!hex4(bajo)) return false;
                        cp = 0x10000 + ((cp - 0xD800) << 10) + (bajo - 0xDC00);
                    }
                    utf8(out, cp);
                    break;
                }
                default: return false;
            }
        }
        return false;
    }

    bool lista(Valor& v, int profundidad) {
        v.tipo = Valor::Tipo::Lista;
        ++i_;
        espacios();
        if (i_ < t_.size() && t_[i_] == ']') { ++i_; return true; }
        while (true) {
            Valor elemento;
            espacios();
            if (!valor(elemento, profundidad + 1)) return false;
            v.lista.push_back(std::move(elemento));
            espacios();
            if (i_ >= t_.size()) return false;
            if (t_[i_] == ',') { ++i_; continue; }
            if (t_[i_] == ']') { ++i_; return true; }
            return false;
        }
    }

    bool objeto(Valor& v, int profundidad) {
        v.tipo = Valor::Tipo::Objeto;
        ++i_;
        espacios();
        if (i_ < t_.size() && t_[i_] == '}') { ++i_; return true; }
        while (true) {
            espacios();
            if (i_ >= t_.size() || t_[i_] != '"') return false;
            std::string clave;
            if (!texto(clave)) return false;
            espacios();
            if (i_ >= t_.size() || t_[i_] != ':') return false;
            ++i_;
            espacios();
            Valor miembro;
            if (!valor(miembro, profundidad + 1)) return false;
            v.objeto[clave] = std::move(miembro);
            espacios();
            if (i_ >= t_.size()) return false;
            if (t_[i_] == ',') { ++i_; continue; }
            if (t_[i_] == '}') { ++i_; return true; }
            return false;
        }
    }
};

}  // namespace

std::optional<Valor> leer(const std::string& texto) {
    Valor v;
    std::string sinBom = texto;
    if (sinBom.size() >= 3 && static_cast<unsigned char>(sinBom[0]) == 0xEF &&
        static_cast<unsigned char>(sinBom[1]) == 0xBB && static_cast<unsigned char>(sinBom[2]) == 0xBF)
        sinBom.erase(0, 3);
    Lector l(sinBom);
    if (!l.documento(v)) return std::nullopt;
    return v;
}

}  // namespace funshi::json
