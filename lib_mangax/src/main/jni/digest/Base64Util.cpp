#include <string.h>
#include "include/Base64Util.h"
#include <vector>

std::string Base64Util::base64_decodestring(const std::string &text) {
    std::string base64_chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    std::vector<int> index(256, -1);
    for (int i = 0; i < base64_chars.size(); i++) {
        index[base64_chars[i]] = i;
    }
    std::string ret;
    int val = 0;
    int valb = -8;
    for (char c : text) {
        if (index[c] == -1) break;
        val = (val << 6) + index[c];
        valb += 6;
        if (valb >= 0) {
            ret.push_back(char((val >> valb) & 0xFF));
            valb -= 8;
        }
    }
    return ret;
}


