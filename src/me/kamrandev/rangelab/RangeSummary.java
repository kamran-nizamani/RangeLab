package me.kamrandev.rangelab;

import java.util.*;

/** Only user-marked audio observations count. Never infer distance from RSSI. */
final class RangeSummary {
    private final Map<List<String>,SortedMap<Double,int[]>> groups=new LinkedHashMap<>();
    static boolean audioHint(String name, boolean audioClass) {
        String n=name==null?"":name.toLowerCase(Locale.ROOT).replace(" ","");
        return audioClass || n.contains("airpods") || n.contains("earbuds") ||
            n.contains("headphones") || n.contains("headset") || n.contains("speaker");
    }
    void add(List<String> row) {
        if(row.size()!=13 || !"audio".equals(row.get(0)))return;
        String outcome=row.get(12);
        boolean ok="Clear to farthest marker".equals(outcome);
        if(!ok && !"First audible skip".equals(outcome) && !"Audio cut out".equals(outcome))return;
        double d;
        try{d=Double.parseDouble(row.get(5));}catch(NumberFormatException e){return;}
        if(!Core.validDistance(d))return;
        List<String> key=Arrays.asList(row.get(3),row.get(4));
        SortedMap<Double,int[]> trials=groups.computeIfAbsent(key,k->new TreeMap<>());
        int[] counts=trials.computeIfAbsent(d,k->new int[2]);
        counts[ok?0:1]++;
    }
    private static String mark(Double m) {
        if(m==null)return "none yet";
        return java.math.BigDecimal.valueOf(m).stripTrailingZeros().toPlainString()+" m";
    }
    List<String> results() {
        ArrayList<String> lines=new ArrayList<>();
        for(Map.Entry<List<String>,SortedMap<Double,int[]>> entry:groups.entrySet()){
            Double clear=null, firstLoss=null, repeated=null;
            int total=0;
            for(Map.Entry<Double,int[]> trial:entry.getValue().entrySet()){
                double d=trial.getKey();
                int[] n=trial.getValue();
                total+=n[0]+n[1];
                if(n[0]>0)clear=d;
                if(n[1]>0 && firstLoss==null)firstLoss=d;
                if(n[0]>=3 && firstLoss==null)repeated=d;
            }
            boolean mixed=firstLoss!=null && clear!=null && firstLoss<=clear;
            lines.add(entry.getKey().get(0)+" / "+entry.getKey().get(1)+" ("+total+")"+
                "\nFarthest clear: "+mark(clear)+"\nNearest skip or cut: "+mark(firstLoss)+
                "\nClear in 3+ tests below any skip: "+mark(repeated)+
                (mixed?"\nMixed results. Retest near "+mark(firstLoss)+".":""));
        }
        return lines;
    }
}
