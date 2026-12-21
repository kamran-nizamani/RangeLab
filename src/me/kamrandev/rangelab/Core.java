package me.kamrandev.rangelab;

final class Core {
    static final int RATE = 24000;
    static short[] chime() {
        short[] pcm = new short[4 * RATE];
        double[] notes = {440,554.365,659.255,493.883};
        for(int i=0;i<pcm.length;i++){
            int beat=i/RATE;
            double t=(i%RATE)/(double)RATE, u=beat==0&&t>=.5?t-.5:t, len=beat==0?.43:.92;
            double envelope=Math.max(0,Math.min(1,Math.min(u/.023,(len-u)/.09)));
            double phase=2*Math.PI*notes[beat]*u;
            pcm[i]=(short)Math.round(2800*envelope*Math.exp(-1.6*u)*(Math.sin(phase)+.12*Math.sin(2*phase)));
        }
        return pcm;
    }
    static boolean validDistance(double x) { return Double.isFinite(x)&&x>=0&&x<=10000; }
    static boolean validRssi(int x) {return x>=-127&&x<=20;}
    static String phy(int p){return p==1?"1M":p==2?"2M":p==3?"Coded":"Unknown";}
    static boolean confirmed(int requested,int tx,int rx){return requested>0&&tx==requested&&rx==requested;}
    static String clock(int s){return String.format(java.util.Locale.ROOT,"%02d:%02d",s/60,s%60);}
    static String csv(String... fields){
        StringBuilder row=new StringBuilder();
        for(String field:fields){
            if(row.length()>0)row.append(',');
            String v=field==null?"":field.replace('\r',' ').replace('\n',' ').replace('\t',' ');
            if(v.matches("^\\s*[=+@].*") || (v.trim().startsWith("-")&&!v.matches("-[0-9]+(?:\\.[0-9]+)?"))) v="'"+v;
            row.append('"').append(v.replace("\"","\"\"")).append('"');
        }
        return row.append('\n').toString();
    }
}
