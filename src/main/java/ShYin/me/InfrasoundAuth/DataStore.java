package ShYin.me.InfrasoundAuth;

import java.util.Map;

interface DataStore {
    void load(Map<String, PlayerRecord> out);
    void save(Map<String, PlayerRecord> in);
}