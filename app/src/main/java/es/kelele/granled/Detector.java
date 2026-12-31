package es.kelele.granled;
import java.util.*;
import java.util.regex.*;

/** Deterministic, conservative recognizer of the three calibrated dart slots. */
public final class Detector {
    public static final String[] EVENTS = {"T20", "BULL", "180", "TURN", "WIN", "BUST", "DOUBLE", "TRIPLE"};
    static final Pattern DART = Pattern.compile("^(?:([SDT])\\s*|(?:SINGLE|DOUBLE|TRIPLE|SENCILLO|DOBLE)\\s+)?([0-9]{1,2})$");
    static int value(String raw) {
        if(raw==null) return -1;
        String s=raw.toUpperCase(Locale.ROOT).trim().replaceAll("\\s+"," ").replace("×","X");
        s=s.replaceAll("(?:S|D)[- ]BULL", s.startsWith("S")?"SBULL":"DBULL");
        if(s.matches("(?:D|S)? ?BULL(?:SEYE)?|(?:D|S)? ?BULL ?(?:25|50)|DIANA(?: DOBLE)?|INNER BULL|OUTER BULL")) return s.startsWith("S")||s.startsWith("OUTER")||s.endsWith("25")?25:50;
        // GranDarts may display both the numeric score and the matching sector label (60 T20).
        Matcher pair=Pattern.compile("^([0-9]{1,2}) +((?:[SDT] ?[0-9]{1,2})|(?:[SD]?BULL))$").matcher(s);
        if(pair.matches()){int a=value(pair.group(1)),b=value(pair.group(2));return a==b?a:((a==50&&b==25&&s.contains("SBULL"))?50:-1);}
        pair=Pattern.compile("^((?:[SDT] ?[0-9]{1,2})|(?:[SD]?BULL)) +([0-9]{1,2})$").matcher(s);
        if(pair.matches()){int a=value(pair.group(1)),b=value(pair.group(2));return a==b?a:((a==25&&b==50&&s.contains("SBULL"))?50:-1);}
        if(s.matches("MISS(?:ED)?|OUT|FALLO|0")) return 0;
        Matcher m=DART.matcher(s); if(!m.matches()) return -1;
        int n=Integer.parseInt(m.group(2));
        if(s.startsWith("TRIPLE")||"T".equals(m.group(1))) return n>=1&&n<=20?n*3:-1;
        if(s.startsWith("DOUBLE")||s.startsWith("DOBLE")||"D".equals(m.group(1))) return n>=1&&n<=20?n*2:-1;
        if(s.startsWith("SINGLE")||s.startsWith("SENCILLO")||"S".equals(m.group(1))) return n>=1&&n<=20?n:-1;
        return n<=20||n==25||n==50||(n<=40&&n%2==0)||(n<=60&&n%3==0)?n:-1;
    }
    /** Do not infer a multiplier from ambiguous plain scores. Explicit labels
     * must match a valid sector; only unique scores above 40 identify triples. */
    static String shotEvent(String raw,int score){
        if(score==60)return "T20";
        if(score==25||score==50)return "BULL";
        if(raw==null||score<0)return null;
        String s=raw.toUpperCase(Locale.ROOT).trim().replaceAll("\\s+"," ");
        Matcher m=Pattern.compile("^(?:(?:[0-9]{1,2}) )?(D|T|DOUBLE|DOBLE|TRIPLE) ?([0-9]{1,2})(?: [0-9]{1,2})?$").matcher(s);
        if(m.matches()){
            int n=Integer.parseInt(m.group(2));boolean triple=m.group(1).startsWith("T");
            if(n>=1&&n<=20&&score==n*(triple?3:2))return triple?"TRIPLE":"DOUBLE";
        }
        if(score>40&&score<60&&score%3==0)return "TRIPLE";
        return null;
    }
    static String status(String raw) {
        if(raw==null) return "";
        String s=raw.toUpperCase(Locale.ROOT).replaceAll("[^A-ZÁÉÍÓÚ0-9 ]"," ").replaceAll(" +"," ").trim();
        if(s.matches(".*\\b(BUST|BUSTED|PASADO)\\b.*")) return "BUST";
        if(s.matches(".*\\b(WINNER|YOU WIN|YOU WON|VICTORY|VICTORIA|GANADOR)\\b.*")) return "WIN";
        if(s.matches(".*\\b(PLAYER CHANGE|CHANGE PLAYER|NEXT PLAYER|CAMBIO DE TURNO|SIGUIENTE JUGADOR)\\b.*")) return "TURN";
        return "";
    }
    private int[] previous={-1,-1,-1}, candidate={-1,-1,-1};
    private String previousStatus="",candidateStatus="";
    private int repeats=0,statusRepeats=0; private boolean initialized=false, award180=false, statusInitialized=false;
    private int previousRemaining=-1, candidateRemaining=-1, remainingRepeats=0;
    public void reset(){previous=new int[]{-1,-1,-1};candidate=previous.clone();previousStatus=candidateStatus="";repeats=statusRepeats=0;initialized=award180=statusInitialized=false;previousRemaining=candidateRemaining=-1;remainingRepeats=0;}
    public List<String> frame(String[] slots, String rawStatus, String rawRemaining, boolean slotsEnabled,boolean remainingEnabled) {
        List<String> events=new ArrayList<>();
        String st=status(rawStatus);
        if(st.equals(candidateStatus))statusRepeats++;else{candidateStatus=st;statusRepeats=1;}
        if(statusRepeats>=2 && (!statusInitialized||!previousStatus.equals(st))){if(statusInitialized&&!st.isEmpty())events.add(st);previousStatus=st;statusInitialized=true;}
        if(slotsEnabled){
            int[] current={-1,-1,-1};for(int i=0;i<3;i++)current[i]=value(slots[i]);
            if(Arrays.equals(current,candidate))repeats++;else{candidate=current;repeats=1;}
            if(repeats>=2 && (initialized? !Arrays.equals(current,previous):true)){
                if(!initialized){initialized=true;award180=sum(current)==180;}
                else{
                    boolean empty=empty(current), wasEmpty=empty(previous);
                    if(empty&&!wasEmpty){if(repeats<3)return events;award180=false;if(!events.contains("TURN"))events.add("TURN");}
                    else if(!empty){
                        boolean correction=false;for(int i=0;i<3;i++)if(previous[i]>=0&&previous[i]!=current[i])correction=true;
                        if(!correction){for(int i=0;i<3;i++)if(previous[i]<0&&current[i]>=0){String event=shotEvent(slots[i],current[i]);if(event!=null)events.add(event);}}
                        if(!correction && sum(current)==180&&!award180){events.add("180");award180=true;}
                    }
                }
                previous=current.clone();
            }
        } else if(remainingEnabled) {
            int v=remaining(rawRemaining);
            if(v==candidateRemaining)remainingRepeats++;else{candidateRemaining=v;remainingRepeats=1;}
            if(v>=0 && remainingRepeats>=2 && v!=previousRemaining){
                if(previousRemaining>=0&&v<previousRemaining){int d=previousRemaining-v;if(d==60)events.add("T20");else if(d==25||d==50)events.add("BULL");if(v==0)events.add("WIN");}
                previousRemaining=v;
            }
        }
        return events;
    }
    static int remaining(String raw){if(raw==null)return -1;String s=raw.trim();if(!s.matches("[0-9]{1,4}"))return -1;int n=Integer.parseInt(s);return n<=1701?n:-1;}
    static boolean empty(int[] a){for(int x:a)if(x>=0)return false;return true;}
    static int sum(int[] a){int sum=0;for(int x:a){if(x<0)return -1;sum+=x;}return sum;}
    public static String top(List<String> es){for(String p:new String[]{"WIN","180","BUST","BULL","T20","TRIPLE","DOUBLE","TURN"})if(es.contains(p))return p;return null;}
}
