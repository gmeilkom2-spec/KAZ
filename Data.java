package ussr;

import java.util.*;

public class Data {
    public String dictator;          // UUID
    public String dictatorName;
    public String leader = "Вождь";
    public boolean built;
    public int ox, oy, oz;
    public List<String> laws = new ArrayList<>();
    public Map<String, Prisoner> prisoners = new HashMap<>();
    public Map<Integer, String> houses = new HashMap<>();
    public int graves;
    public int tombs;

    public static class Prisoner {
        public boolean gulag;
        public long until;
        public String mode;
    }
}
